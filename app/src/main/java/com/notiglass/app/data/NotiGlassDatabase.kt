package com.notiglass.app.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.notiglass.app.ai.FeatureWeightStore
import java.util.Calendar
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.abs

/**
 * SQLite database in WAL mode compatible with Android 8 through Android 16 (no SQLite >= 3.24 UPSERT syntax).
 * Tables:
 * 1. notifications: bounded ring buffer (max 50 items per bucket, 7-day auto-expiry)
 * 2. ai_weights: persistent on-device learned feature weights
 * 3. daily_app_stats: lightweight daily per-app counts (retained 30 days)
 * 4. filter_rules: deterministic user keyword/app Keep or Clean rules
 * 5. app_policies: per-app mode overrides (Smart AI / Always Keep / Always Clean)
 * 6. diagnostics_log: privacy-safe service lifecycle & recovery events (max 40 rows, zero notification text)
 */
class NotiGlassDatabase(context: Context) : SQLiteOpenHelper(
    context.applicationContext,
    DB_NAME,
    null,
    DB_VERSION
), FeatureWeightStore {

    private val writeCounter = AtomicInteger(0)

    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        db.enableWriteAheadLogging()
    }

    override fun onCreate(db: SQLiteDatabase) {
        createNotificationsTable(db)
        createAiWeightsTable(db)
        createDailyAppStatsTable(db)
        createFilterRulesTable(db)
        createAppPoliciesTable(db)
        createDiagnosticsTable(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS idx_noti_pkg_decision ON $TABLE_NOTIFICATIONS(package_name, decision)"
            )
        }
        if (oldVersion < 3) {
            createDailyAppStatsTable(db)
            migrateExistingStats(db)
            pruneDecisionToLimit(db, NotificationDecision.CLEANED)
            pruneDecisionToLimit(db, NotificationDecision.KEPT)
        }
        if (oldVersion < 4) {
            try {
                db.execSQL("ALTER TABLE $TABLE_NOTIFICATIONS ADD COLUMN content_hash TEXT NOT NULL DEFAULT ''")
            } catch (_: Exception) {
            }
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_noti_sbn_key ON $TABLE_NOTIFICATIONS(sbn_key, timestamp DESC)")
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_noti_pkg_hash ON $TABLE_NOTIFICATIONS(package_name, content_hash, timestamp DESC)")
            db.execSQL(
                """
                DELETE FROM $TABLE_NOTIFICATIONS
                WHERE id NOT IN (
                    SELECT MAX(id) FROM $TABLE_NOTIFICATIONS
                    GROUP BY package_name, title, text
                )
                """.trimIndent()
            )
            pruneDecisionToLimit(db, NotificationDecision.CLEANED)
            pruneDecisionToLimit(db, NotificationDecision.KEPT)
        }
        if (oldVersion < 5) {
            createFilterRulesTable(db)
            createAppPoliciesTable(db)
            createDiagnosticsTable(db)
            pruneExpiredNotifications(db)
        }
    }

    private fun createNotificationsTable(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $TABLE_NOTIFICATIONS (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                sbn_key TEXT NOT NULL,
                package_name TEXT NOT NULL,
                app_name TEXT NOT NULL,
                channel_id TEXT NOT NULL,
                category TEXT NOT NULL,
                title TEXT NOT NULL,
                text TEXT NOT NULL,
                content_hash TEXT NOT NULL DEFAULT '',
                timestamp INTEGER NOT NULL,
                decision INTEGER NOT NULL,
                junk_score REAL NOT NULL,
                reason TEXT NOT NULL,
                user_feedback INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_noti_timestamp ON $TABLE_NOTIFICATIONS(timestamp DESC)")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_noti_decision ON $TABLE_NOTIFICATIONS(decision, timestamp DESC, id DESC)")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_noti_pkg_decision ON $TABLE_NOTIFICATIONS(package_name, decision)")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_noti_sbn_key ON $TABLE_NOTIFICATIONS(sbn_key, timestamp DESC)")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_noti_pkg_hash ON $TABLE_NOTIFICATIONS(package_name, content_hash, timestamp DESC)")
    }

    private fun createAiWeightsTable(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $TABLE_AI_WEIGHTS (
                feature_key TEXT PRIMARY KEY,
                weight REAL NOT NULL,
                hits INTEGER NOT NULL DEFAULT 1,
                updated_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_ai_updated ON $TABLE_AI_WEIGHTS(hits ASC, updated_at ASC)")
    }

    private fun createDailyAppStatsTable(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $TABLE_DAILY_STATS (
                day_key INTEGER NOT NULL,
                package_name TEXT NOT NULL,
                app_name TEXT NOT NULL,
                cleaned_count INTEGER NOT NULL DEFAULT 0,
                kept_count INTEGER NOT NULL DEFAULT 0,
                feedback_count INTEGER NOT NULL DEFAULT 0,
                PRIMARY KEY (day_key, package_name)
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_daily_stats_day ON $TABLE_DAILY_STATS(day_key DESC)")
    }

    private fun createFilterRulesTable(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $TABLE_FILTER_RULES (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                name TEXT NOT NULL,
                package_name TEXT NOT NULL,
                app_name TEXT NOT NULL,
                keyword TEXT NOT NULL,
                action INTEGER NOT NULL,
                enabled INTEGER NOT NULL DEFAULT 1,
                created_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_rules_enabled_action ON $TABLE_FILTER_RULES(enabled, action, id DESC)")
    }

    private fun createAppPoliciesTable(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $TABLE_APP_POLICIES (
                package_name TEXT PRIMARY KEY,
                app_name TEXT NOT NULL,
                mode INTEGER NOT NULL,
                updated_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
    }

    private fun createDiagnosticsTable(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $TABLE_DIAGNOSTICS (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                timestamp INTEGER NOT NULL,
                event_type TEXT NOT NULL,
                detail_code TEXT NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_diag_ts ON $TABLE_DIAGNOSTICS(timestamp DESC, id DESC)")
    }

    private fun migrateExistingStats(db: SQLiteDatabase) {
        val todayKey = getDayKey(System.currentTimeMillis())
        val startOfDay = getStartOfDayMillis(System.currentTimeMillis())
        db.execSQL(
            """
            INSERT OR REPLACE INTO $TABLE_DAILY_STATS(day_key, package_name, app_name, cleaned_count, kept_count, feedback_count)
            SELECT ?, package_name, MAX(app_name),
                   SUM(CASE WHEN decision = 1 THEN 1 ELSE 0 END),
                   SUM(CASE WHEN decision = 0 THEN 1 ELSE 0 END),
                   SUM(CASE WHEN user_feedback != 0 THEN 1 ELSE 0 END)
            FROM $TABLE_NOTIFICATIONS
            WHERE timestamp >= ?
            GROUP BY package_name
            """.trimIndent(),
            arrayOf<Any>(todayKey, startOfDay)
        )
    }

    fun upsertNotification(record: NotificationRecord, contentHash: String): UpsertOutcome {
        val db = writableDatabase
        var outcome = UpsertOutcome.INSERTED
        db.beginTransactionNonExclusive()
        try {
            var matchedKeyId = -1L
            var matchedKeyDecision = -1
            var matchedKeyHash = ""
            var matchedKeyTime = 0L
            var matchedKeyFeedback = 0

            db.rawQuery(
                """
                SELECT id, decision, content_hash, timestamp, user_feedback
                FROM $TABLE_NOTIFICATIONS
                WHERE sbn_key = ?
                ORDER BY timestamp DESC, id DESC
                LIMIT 1
                """.trimIndent(),
                arrayOf(record.sbnKey)
            ).use { c ->
                if (c.moveToFirst()) {
                    matchedKeyId = c.getLong(0)
                    matchedKeyDecision = c.getInt(1)
                    matchedKeyHash = c.getString(2)
                    matchedKeyTime = c.getLong(3)
                    matchedKeyFeedback = c.getInt(4)
                }
            }

            if (matchedKeyId != -1L) {
                if (matchedKeyHash == contentHash || matchedKeyTime == record.timestamp) {
                    db.setTransactionSuccessful()
                    return UpsertOutcome.DUPLICATE_IGNORED
                }
                if (abs(record.timestamp - matchedKeyTime) <= RAPID_KEY_UPDATE_WINDOW_MS) {
                    val finalDecision = if (matchedKeyFeedback != 0) {
                        NotificationDecision.fromCode(matchedKeyDecision)
                    } else {
                        record.decision
                    }
                    val updateValues = ContentValues().apply {
                        put("app_name", record.appName)
                        put("title", record.title)
                        put("text", record.text)
                        put("content_hash", contentHash)
                        put("timestamp", record.timestamp)
                        put("decision", finalDecision.code)
                        put("junk_score", record.junkScore)
                        if (matchedKeyFeedback == 0) {
                            put("reason", record.reason)
                        }
                    }
                    db.update(TABLE_NOTIFICATIONS, updateValues, "id = ?", arrayOf(matchedKeyId.toString()))

                    if (matchedKeyDecision != finalDecision.code) {
                        val oldDayKey = getDayKey(matchedKeyTime)
                        val newDayKey = getDayKey(record.timestamp)
                        val cleanedDelta = if (finalDecision == NotificationDecision.CLEANED) 1 else -1
                        if (oldDayKey == newDayKey) {
                            addDailyAppStats(
                                db = db,
                                dayKey = newDayKey,
                                packageName = record.packageName,
                                appName = record.appName,
                                cleanedDelta = cleanedDelta,
                                keptDelta = -cleanedDelta,
                                feedbackDelta = 0
                            )
                        } else {
                            addDailyAppStats(
                                db = db,
                                dayKey = oldDayKey,
                                packageName = record.packageName,
                                appName = record.appName,
                                cleanedDelta = if (matchedKeyDecision == NotificationDecision.CLEANED.code) -1 else 0,
                                keptDelta = if (matchedKeyDecision == NotificationDecision.KEPT.code) -1 else 0,
                                feedbackDelta = 0
                            )
                            addDailyAppStats(
                                db = db,
                                dayKey = newDayKey,
                                packageName = record.packageName,
                                appName = record.appName,
                                cleanedDelta = if (finalDecision == NotificationDecision.CLEANED) 1 else 0,
                                keptDelta = if (finalDecision == NotificationDecision.KEPT) 1 else 0,
                                feedbackDelta = 0
                            )
                        }
                        pruneDecisionToLimit(db, NotificationDecision.CLEANED)
                        pruneDecisionToLimit(db, NotificationDecision.KEPT)
                    }
                    db.setTransactionSuccessful()
                    return UpsertOutcome.UPDATED_IN_PLACE
                }
            }

            val dedupCutoff = record.timestamp - CONTENT_DEDUP_WINDOW_MS
            var matchedContentId = -1L
            db.rawQuery(
                """
                SELECT id FROM $TABLE_NOTIFICATIONS
                WHERE package_name = ? AND content_hash = ? AND timestamp >= ?
                ORDER BY timestamp DESC, id DESC
                LIMIT 1
                """.trimIndent(),
                arrayOf(record.packageName, contentHash, dedupCutoff.toString())
            ).use { c ->
                if (c.moveToFirst()) {
                    matchedContentId = c.getLong(0)
                }
            }

            if (matchedContentId != -1L) {
                val refreshKey = ContentValues().apply {
                    put("sbn_key", record.sbnKey)
                }
                db.update(TABLE_NOTIFICATIONS, refreshKey, "id = ?", arrayOf(matchedContentId.toString()))
                db.setTransactionSuccessful()
                return UpsertOutcome.DUPLICATE_IGNORED
            }

            val values = ContentValues().apply {
                put("sbn_key", record.sbnKey)
                put("package_name", record.packageName)
                put("app_name", record.appName)
                put("channel_id", record.channelId)
                put("category", record.category)
                put("title", record.title)
                put("text", record.text)
                put("content_hash", contentHash)
                put("timestamp", record.timestamp)
                put("decision", record.decision.code)
                put("junk_score", record.junkScore)
                put("reason", record.reason)
                put("user_feedback", record.userFeedback.code)
            }
            db.insert(TABLE_NOTIFICATIONS, null, values)

            pruneDecisionToLimit(db, record.decision)

            val cleanedInc = if (record.decision == NotificationDecision.CLEANED) 1 else 0
            val keptInc = if (record.decision == NotificationDecision.KEPT) 1 else 0
            addDailyAppStats(
                db = db,
                dayKey = getDayKey(record.timestamp),
                packageName = record.packageName,
                appName = record.appName,
                cleanedDelta = cleanedInc,
                keptDelta = keptInc,
                feedbackDelta = 0
            )

            if (writeCounter.incrementAndGet() % STATS_PRUNE_INTERVAL == 0) {
                pruneOldStats(db)
                pruneExpiredNotifications(db)
            }

            db.setTransactionSuccessful()
            outcome = UpsertOutcome.INSERTED
        } finally {
            db.endTransaction()
        }
        return outcome
    }

    /**
     * Atomically reads current DB row inside the transaction before applying feedback so
     * concurrent or repeated UI taps never double-count stats or feedback totals.
     */
    fun updateNotificationFeedback(
        recordId: Long,
        newDecision: NotificationDecision,
        feedback: UserFeedback,
        updatedReason: String
    ): Boolean {
        val db = writableDatabase
        db.beginTransactionNonExclusive()
        try {
            var currentDecisionCode = -1
            var currentFeedbackCode = -1
            var currentTimestamp = 0L
            var packageName = ""
            var appName = ""

            db.rawQuery(
                """
                SELECT decision, user_feedback, timestamp, package_name, app_name
                FROM $TABLE_NOTIFICATIONS
                WHERE id = ?
                LIMIT 1
                """.trimIndent(),
                arrayOf(recordId.toString())
            ).use { c ->
                if (c.moveToFirst()) {
                    currentDecisionCode = c.getInt(0)
                    currentFeedbackCode = c.getInt(1)
                    currentTimestamp = c.getLong(2)
                    packageName = c.getString(3)
                    appName = c.getString(4)
                }
            }

            if (currentDecisionCode == -1 || currentFeedbackCode == feedback.code) {
                return false
            }

            val values = ContentValues().apply {
                put("decision", newDecision.code)
                put("user_feedback", feedback.code)
                put("reason", updatedReason)
            }
            db.update(TABLE_NOTIFICATIONS, values, "id = ?", arrayOf(recordId.toString()))

            pruneDecisionToLimit(db, NotificationDecision.CLEANED)
            pruneDecisionToLimit(db, NotificationDecision.KEPT)

            val firstTimeFeedback = if (currentFeedbackCode == UserFeedback.NONE.code) 1 else 0
            val currentDecision = NotificationDecision.fromCode(currentDecisionCode)
            val cleanedDelta = when {
                currentDecision == NotificationDecision.KEPT && newDecision == NotificationDecision.CLEANED -> 1
                currentDecision == NotificationDecision.CLEANED && newDecision == NotificationDecision.KEPT -> -1
                else -> 0
            }

            addDailyAppStats(
                db = db,
                dayKey = getDayKey(currentTimestamp),
                packageName = packageName,
                appName = appName,
                cleanedDelta = cleanedDelta,
                keptDelta = -cleanedDelta,
                feedbackDelta = firstTimeFeedback
            )

            db.setTransactionSuccessful()
            return true
        } finally {
            db.endTransaction()
        }
    }

    private fun addDailyAppStats(
        db: SQLiteDatabase,
        dayKey: Long,
        packageName: String,
        appName: String,
        cleanedDelta: Int,
        keptDelta: Int,
        feedbackDelta: Int
    ) {
        db.execSQL(
            """
            INSERT OR IGNORE INTO $TABLE_DAILY_STATS(day_key, package_name, app_name, cleaned_count, kept_count, feedback_count)
            VALUES (?, ?, ?, 0, 0, 0)
            """.trimIndent(),
            arrayOf<Any>(dayKey, packageName, appName)
        )
        db.execSQL(
            """
            UPDATE $TABLE_DAILY_STATS
            SET app_name = ?,
                cleaned_count = MAX(0, cleaned_count + ?),
                kept_count = MAX(0, kept_count + ?),
                feedback_count = MAX(0, feedback_count + ?)
            WHERE day_key = ? AND package_name = ?
            """.trimIndent(),
            arrayOf<Any>(appName, cleanedDelta, keptDelta, feedbackDelta, dayKey, packageName)
        )
    }

    fun getNotifications(
        decision: NotificationDecision? = null,
        limit: Int = MAX_ITEMS_PER_BUCKET
    ): List<NotificationRecord> {
        val selection = if (decision != null) "decision = ?" else null
        val selectionArgs = if (decision != null) arrayOf(decision.code.toString()) else null
        val list = mutableListOf<NotificationRecord>()
        readableDatabase.query(
            TABLE_NOTIFICATIONS,
            null,
            selection,
            selectionArgs,
            null,
            null,
            "timestamp DESC, id DESC",
            limit.toString()
        ).use { cursor ->
            val idxId = cursor.getColumnIndexOrThrow("id")
            val idxKey = cursor.getColumnIndexOrThrow("sbn_key")
            val idxPkg = cursor.getColumnIndexOrThrow("package_name")
            val idxApp = cursor.getColumnIndexOrThrow("app_name")
            val idxCh = cursor.getColumnIndexOrThrow("channel_id")
            val idxCat = cursor.getColumnIndexOrThrow("category")
            val idxTitle = cursor.getColumnIndexOrThrow("title")
            val idxText = cursor.getColumnIndexOrThrow("text")
            val idxTime = cursor.getColumnIndexOrThrow("timestamp")
            val idxDec = cursor.getColumnIndexOrThrow("decision")
            val idxScore = cursor.getColumnIndexOrThrow("junk_score")
            val idxReason = cursor.getColumnIndexOrThrow("reason")
            val idxFb = cursor.getColumnIndexOrThrow("user_feedback")

            while (cursor.moveToNext()) {
                list.add(
                    NotificationRecord(
                        id = cursor.getLong(idxId),
                        sbnKey = cursor.getString(idxKey),
                        packageName = cursor.getString(idxPkg),
                        appName = cursor.getString(idxApp),
                        channelId = cursor.getString(idxCh),
                        category = cursor.getString(idxCat),
                        title = cursor.getString(idxTitle),
                        text = cursor.getString(idxText),
                        timestamp = cursor.getLong(idxTime),
                        decision = NotificationDecision.fromCode(cursor.getInt(idxDec)),
                        junkScore = cursor.getFloat(idxScore),
                        reason = cursor.getString(idxReason),
                        userFeedback = UserFeedback.fromCode(cursor.getInt(idxFb))
                    )
                )
            }
        }
        return list
    }

    fun getKnownAppsFromStats(): List<InstalledAppInfo> {
        val result = ArrayList<InstalledAppInfo>()
        readableDatabase.rawQuery(
            """
            SELECT package_name, MAX(app_name)
            FROM $TABLE_DAILY_STATS
            GROUP BY package_name
            ORDER BY MAX(app_name) ASC
            """.trimIndent(),
            null
        ).use { c ->
            while (c.moveToNext()) {
                val pkg = c.getString(0)
                val name = c.getString(1)
                if (pkg.isNotBlank()) {
                    result.add(InstalledAppInfo(packageName = pkg, appName = name.ifBlank { pkg }))
                }
            }
        }
        return result
    }

    fun getDailySummaryStats(): DailySummaryStats {
        val db = readableDatabase
        val todayKey = getDayKey(System.currentTimeMillis())

        var cleanedToday = 0
        var cleanedTodayApps = 0
        var keptToday = 0
        var totalCleaned = 0
        var totalKept = 0
        var feedbackCount = 0
        var learnedFeatures = 0

        db.rawQuery(
            """
            SELECT COALESCE(SUM(cleaned_count), 0),
                   SUM(CASE WHEN cleaned_count > 0 THEN 1 ELSE 0 END),
                   COALESCE(SUM(kept_count), 0)
            FROM $TABLE_DAILY_STATS
            WHERE day_key = ?
            """.trimIndent(),
            arrayOf(todayKey.toString())
        ).use { c ->
            if (c.moveToFirst()) {
                cleanedToday = c.getInt(0)
                cleanedTodayApps = if (c.isNull(1)) 0 else c.getInt(1)
                keptToday = c.getInt(2)
            }
        }

        db.rawQuery(
            """
            SELECT COALESCE(SUM(cleaned_count), 0),
                   COALESCE(SUM(kept_count), 0),
                   COALESCE(SUM(feedback_count), 0)
            FROM $TABLE_DAILY_STATS
            """.trimIndent(),
            null
        ).use { c ->
            if (c.moveToFirst()) {
                totalCleaned = c.getInt(0)
                totalKept = c.getInt(1)
                feedbackCount = c.getInt(2)
            }
        }

        db.rawQuery("SELECT COUNT(*) FROM $TABLE_AI_WEIGHTS", null).use { c ->
            if (c.moveToFirst()) learnedFeatures = c.getInt(0)
        }

        val topApps = mutableListOf<AppCleanStat>()
        db.rawQuery(
            """
            SELECT package_name, MAX(app_name),
                   SUM(cleaned_count) AS cleaned_cnt,
                   SUM(kept_count) AS kept_cnt
            FROM $TABLE_DAILY_STATS
            GROUP BY package_name
            HAVING cleaned_cnt > 0 OR kept_cnt > 0
            ORDER BY cleaned_cnt DESC, kept_cnt DESC
            LIMIT 10
            """.trimIndent(),
            null
        ).use { c ->
            while (c.moveToNext()) {
                topApps.add(
                    AppCleanStat(
                        packageName = c.getString(0),
                        appName = c.getString(1),
                        cleanedCount = c.getInt(2),
                        keptCount = c.getInt(3)
                    )
                )
            }
        }

        return DailySummaryStats(
            cleanedTodayCount = cleanedToday,
            cleanedTodayAppCount = cleanedTodayApps,
            keptTodayCount = keptToday,
            totalCleanedCount = totalCleaned,
            totalKeptCount = totalKept,
            feedbackCount = feedbackCount,
            learnedFeatureCount = learnedFeatures,
            topCleanedApps = topApps
        )
    }

    override fun getAllFeatureWeights(): Map<String, Float> {
        val result = HashMap<String, Float>()
        readableDatabase.rawQuery(
            "SELECT feature_key, weight FROM $TABLE_AI_WEIGHTS",
            null
        ).use { cursor ->
            while (cursor.moveToNext()) {
                result[cursor.getString(0)] = cursor.getFloat(1)
            }
        }
        return result
    }

    override fun upsertFeatureWeights(updates: Map<String, Float>) {
        if (updates.isEmpty()) return
        val db = writableDatabase
        val now = System.currentTimeMillis()
        db.beginTransactionNonExclusive()
        try {
            for ((key, newWeight) in updates) {
                val clamped = newWeight.coerceIn(-MAX_STORED_WEIGHT, MAX_STORED_WEIGHT)
                db.execSQL(
                    "INSERT OR IGNORE INTO $TABLE_AI_WEIGHTS(feature_key, weight, hits, updated_at) VALUES (?, ?, 0, ?)",
                    arrayOf<Any>(key, clamped, now)
                )
                db.execSQL(
                    "UPDATE $TABLE_AI_WEIGHTS SET weight = ?, hits = hits + 1, updated_at = ? WHERE feature_key = ?",
                    arrayOf<Any>(clamped, now, key)
                )
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    override fun deleteFeatureWeights(keys: Collection<String>) {
        if (keys.isEmpty()) return
        val db = writableDatabase
        db.beginTransactionNonExclusive()
        try {
            for (key in keys) {
                db.delete(TABLE_AI_WEIGHTS, "feature_key = ?", arrayOf(key))
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    override fun pruneFeatureWeights(maxFeatures: Int): Boolean {
        val db = writableDatabase
        var count = 0
        db.rawQuery("SELECT COUNT(*) FROM $TABLE_AI_WEIGHTS", null).use { c ->
            if (c.moveToFirst()) count = c.getInt(0)
        }
        if (count <= maxFeatures) return false
        val overflow = count - (maxFeatures * 9 / 10)
        db.execSQL(
            """
            DELETE FROM $TABLE_AI_WEIGHTS
            WHERE feature_key IN (
                SELECT feature_key FROM $TABLE_AI_WEIGHTS
                ORDER BY ABS(weight) ASC, hits ASC, updated_at ASC
                LIMIT ?
            )
            """.trimIndent(),
            arrayOf<Any>(overflow)
        )
        return true
    }

    // --- Filter Rules CRUD ---

    fun getFilterRules(): List<FilterRule> {
        val list = ArrayList<FilterRule>()
        readableDatabase.query(
            TABLE_FILTER_RULES,
            null,
            null,
            null,
            null,
            null,
            "id DESC"
        ).use { c ->
            val idxId = c.getColumnIndexOrThrow("id")
            val idxName = c.getColumnIndexOrThrow("name")
            val idxPkg = c.getColumnIndexOrThrow("package_name")
            val idxApp = c.getColumnIndexOrThrow("app_name")
            val idxKw = c.getColumnIndexOrThrow("keyword")
            val idxAction = c.getColumnIndexOrThrow("action")
            val idxEnabled = c.getColumnIndexOrThrow("enabled")
            val idxCreated = c.getColumnIndexOrThrow("created_at")

            while (c.moveToNext()) {
                list.add(
                    FilterRule(
                        id = c.getLong(idxId),
                        name = c.getString(idxName),
                        packageName = c.getString(idxPkg),
                        appName = c.getString(idxApp),
                        keyword = c.getString(idxKw),
                        action = RuleAction.fromCode(c.getInt(idxAction)),
                        enabled = c.getInt(idxEnabled) != 0,
                        createdAt = c.getLong(idxCreated)
                    )
                )
            }
        }
        return list
    }

    fun upsertFilterRule(rule: FilterRule): Long {
        val db = writableDatabase
        val now = if (rule.createdAt > 0L) rule.createdAt else System.currentTimeMillis()
        val values = ContentValues().apply {
            put("name", rule.name.trim())
            put("package_name", rule.packageName.trim())
            put("app_name", rule.appName.trim())
            put("keyword", rule.keyword.trim())
            put("action", rule.action.code)
            put("enabled", if (rule.enabled) 1 else 0)
            put("created_at", now)
        }
        return if (rule.id > 0L) {
            db.update(TABLE_FILTER_RULES, values, "id = ?", arrayOf(rule.id.toString()))
            rule.id
        } else {
            db.insert(TABLE_FILTER_RULES, null, values)
        }
    }

    fun setFilterRuleEnabled(ruleId: Long, enabled: Boolean) {
        val values = ContentValues().apply {
            put("enabled", if (enabled) 1 else 0)
        }
        writableDatabase.update(TABLE_FILTER_RULES, values, "id = ?", arrayOf(ruleId.toString()))
    }

    fun deleteFilterRule(ruleId: Long) {
        writableDatabase.delete(TABLE_FILTER_RULES, "id = ?", arrayOf(ruleId.toString()))
    }

    // --- Per-App Policies CRUD ---

    fun getAppPolicies(): Map<String, AppPolicy> {
        val map = LinkedHashMap<String, AppPolicy>()
        readableDatabase.query(
            TABLE_APP_POLICIES,
            null,
            null,
            null,
            null,
            null,
            "app_name ASC"
        ).use { c ->
            val idxPkg = c.getColumnIndexOrThrow("package_name")
            val idxApp = c.getColumnIndexOrThrow("app_name")
            val idxMode = c.getColumnIndexOrThrow("mode")
            val idxUpdated = c.getColumnIndexOrThrow("updated_at")
            while (c.moveToNext()) {
                val pkg = c.getString(idxPkg)
                map[pkg] = AppPolicy(
                    packageName = pkg,
                    appName = c.getString(idxApp),
                    mode = AppFilterMode.fromCode(c.getInt(idxMode)),
                    updatedAt = c.getLong(idxUpdated)
                )
            }
        }
        return map
    }

    fun setAppPolicy(packageName: String, appName: String, mode: AppFilterMode) {
        val db = writableDatabase
        if (mode == AppFilterMode.SMART_AI) {
            db.delete(TABLE_APP_POLICIES, "package_name = ?", arrayOf(packageName))
            return
        }
        val now = System.currentTimeMillis()
        db.beginTransactionNonExclusive()
        try {
            db.execSQL(
                "INSERT OR IGNORE INTO $TABLE_APP_POLICIES(package_name, app_name, mode, updated_at) VALUES (?, ?, ?, ?)",
                arrayOf<Any>(packageName, appName, mode.code, now)
            )
            db.execSQL(
                "UPDATE $TABLE_APP_POLICIES SET app_name = ?, mode = ?, updated_at = ? WHERE package_name = ?",
                arrayOf<Any>(appName, mode.code, now, packageName)
            )
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    // --- Privacy-Safe Diagnostics Log (never stores notification content or third-party app info) ---

    fun recordDiagnostic(eventType: String, detailCode: String, timestamp: Long = System.currentTimeMillis()) {
        val db = writableDatabase
        db.beginTransactionNonExclusive()
        try {
            val values = ContentValues().apply {
                put("timestamp", timestamp)
                put("event_type", eventType.take(48))
                put("detail_code", detailCode.take(64))
            }
            db.insert(TABLE_DIAGNOSTICS, null, values)
            db.execSQL(
                """
                DELETE FROM $TABLE_DIAGNOSTICS
                WHERE id NOT IN (
                    SELECT id FROM $TABLE_DIAGNOSTICS
                    ORDER BY timestamp DESC, id DESC
                    LIMIT $MAX_DIAGNOSTICS
                )
                """.trimIndent()
            )
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun getRecentDiagnostics(limit: Int = MAX_DIAGNOSTICS): List<DiagnosticEvent> {
        val list = ArrayList<DiagnosticEvent>()
        readableDatabase.query(
            TABLE_DIAGNOSTICS,
            null,
            null,
            null,
            null,
            null,
            "timestamp DESC, id DESC",
            limit.toString()
        ).use { c ->
            val idxId = c.getColumnIndexOrThrow("id")
            val idxTs = c.getColumnIndexOrThrow("timestamp")
            val idxType = c.getColumnIndexOrThrow("event_type")
            val idxDetail = c.getColumnIndexOrThrow("detail_code")
            while (c.moveToNext()) {
                list.add(
                    DiagnosticEvent(
                        id = c.getLong(idxId),
                        timestamp = c.getLong(idxTs),
                        eventType = c.getString(idxType),
                        detailCode = c.getString(idxDetail)
                    )
                )
            }
        }
        return list
    }

    fun clearHistory() {
        val db = writableDatabase
        db.beginTransactionNonExclusive()
        try {
            db.delete(TABLE_NOTIFICATIONS, null, null)
            db.delete(TABLE_DAILY_STATS, null, null)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun resetAiMemory() {
        writableDatabase.delete(TABLE_AI_WEIGHTS, null, null)
    }

    fun pruneExpiredNotificationsOnStartup() {
        pruneExpiredNotifications(writableDatabase)
    }

    private fun pruneDecisionToLimit(db: SQLiteDatabase, decision: NotificationDecision) {
        db.execSQL(
            """
            DELETE FROM $TABLE_NOTIFICATIONS
            WHERE decision = ? AND id NOT IN (
                SELECT id FROM $TABLE_NOTIFICATIONS
                WHERE decision = ?
                ORDER BY timestamp DESC, id DESC
                LIMIT $MAX_ITEMS_PER_BUCKET
            )
            """.trimIndent(),
            arrayOf<Any>(decision.code, decision.code)
        )
    }

    private fun pruneExpiredNotifications(db: SQLiteDatabase) {
        val cutoffMillis = System.currentTimeMillis() - (NOTIFICATION_RETENTION_DAYS * 24L * 60L * 60L * 1000L)
        db.delete(TABLE_NOTIFICATIONS, "timestamp < ?", arrayOf(cutoffMillis.toString()))
    }

    private fun pruneOldStats(db: SQLiteDatabase) {
        val cutoffMillis = System.currentTimeMillis() - (STATS_RETENTION_DAYS * 24L * 60L * 60L * 1000L)
        val cutoffDayKey = getDayKey(cutoffMillis)
        db.delete(TABLE_DAILY_STATS, "day_key < ?", arrayOf(cutoffDayKey.toString()))
    }

    private fun getDayKey(timeMillis: Long): Long {
        val cal = Calendar.getInstance()
        cal.timeInMillis = timeMillis
        val year = cal.get(Calendar.YEAR)
        val month = cal.get(Calendar.MONTH) + 1
        val day = cal.get(Calendar.DAY_OF_MONTH)
        return (year * 10000L) + (month * 100L) + day
    }

    private fun getStartOfDayMillis(timeMillis: Long): Long {
        val cal = Calendar.getInstance()
        cal.timeInMillis = timeMillis
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }

    companion object {
        private const val DB_NAME = "notiglass.db"
        private const val DB_VERSION = 5
        private const val TABLE_NOTIFICATIONS = "notifications"
        private const val TABLE_AI_WEIGHTS = "ai_weights"
        private const val TABLE_DAILY_STATS = "daily_app_stats"
        private const val TABLE_FILTER_RULES = "filter_rules"
        private const val TABLE_APP_POLICIES = "app_policies"
        private const val TABLE_DIAGNOSTICS = "diagnostics_log"

        const val MAX_ITEMS_PER_BUCKET = 50
        private const val MAX_DIAGNOSTICS = 40
        private const val MAX_STORED_WEIGHT = 3.0f
        private const val NOTIFICATION_RETENTION_DAYS = 7L
        private const val STATS_RETENTION_DAYS = 30L
        private const val STATS_PRUNE_INTERVAL = 50
        private const val RAPID_KEY_UPDATE_WINDOW_MS = 8_000L
        private const val CONTENT_DEDUP_WINDOW_MS = 30L * 60L * 1000L
    }
}
