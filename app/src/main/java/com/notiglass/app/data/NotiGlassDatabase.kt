package com.notiglass.app.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.util.Calendar
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.abs

/**
 * دیتابیس SQLite با حالت WAL و سازگاری کامل با اندروید ۸ تا ۱۵ (بدون UPSERT syntax).
 * 1. notifications: بافر چرخشی حداکثر ۱۰ نوتیفیکیشن در هر بخش (پاک‌شده و مهم‌ها)
 * 2. ai_weights: حافظه ماندگار یادگیری AI (مستقل از تاریخچه نوتیفیکیشن‌ها)
 * 3. daily_app_stats: آمار سبک روزانه و تفکیک اپ‌ها
 */
class NotiGlassDatabase(context: Context) : SQLiteOpenHelper(
    context.applicationContext,
    DB_NAME,
    null,
    DB_VERSION
) {

    private val writeCounter = AtomicInteger(0)

    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        db.enableWriteAheadLogging()
    }

    override fun onCreate(db: SQLiteDatabase) {
        createNotificationsTable(db)
        createAiWeightsTable(db)
        createDailyAppStatsTable(db)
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
            // ۱. بررسی وجود همان sbn_key (بازارسال هنگام reconnect یا آپدیت سریع همان نوتیفیکیشن)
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
                        val cleanedDelta = if (finalDecision == NotificationDecision.CLEANED) 1 else -1
                        addDailyAppStats(
                            db = db,
                            dayKey = getDayKey(record.timestamp),
                            packageName = record.packageName,
                            appName = record.appName,
                            cleanedDelta = cleanedDelta,
                            keptDelta = -cleanedDelta,
                            feedbackDelta = 0
                        )
                        pruneDecisionToLimit(db, NotificationDecision.CLEANED)
                        pruneDecisionToLimit(db, NotificationDecision.KEPT)
                    }
                    db.setTransactionSuccessful()
                    return UpsertOutcome.UPDATED_IN_PLACE
                }
            }

            // ۲. بررسی تکرار همان محتوا از همان اپ ظرف ۳۰ دقیقه گذشته (حتی با sbn_key متفاوت)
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

            // ۳. نوتیفیکیشن واقعاً جدید است: درج + هرس فوری به سقف ۱۰ عدد + ثبت آمار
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
            }

            db.setTransactionSuccessful()
            outcome = UpsertOutcome.INSERTED
        } finally {
            db.endTransaction()
        }
        return outcome
    }

    fun updateNotificationFeedback(
        record: NotificationRecord,
        newDecision: NotificationDecision,
        feedback: UserFeedback,
        updatedReason: String
    ) {
        val db = writableDatabase
        db.beginTransactionNonExclusive()
        try {
            val values = ContentValues().apply {
                put("decision", newDecision.code)
                put("user_feedback", feedback.code)
                put("reason", updatedReason)
            }
            db.update(TABLE_NOTIFICATIONS, values, "id = ?", arrayOf(record.id.toString()))

            pruneDecisionToLimit(db, NotificationDecision.CLEANED)
            pruneDecisionToLimit(db, NotificationDecision.KEPT)

            val firstTimeFeedback = if (record.userFeedback == UserFeedback.NONE) 1 else 0
            val cleanedDelta = when {
                record.decision == NotificationDecision.KEPT && newDecision == NotificationDecision.CLEANED -> 1
                record.decision == NotificationDecision.CLEANED && newDecision == NotificationDecision.KEPT -> -1
                else -> 0
            }

            addDailyAppStats(
                db = db,
                dayKey = getDayKey(record.timestamp),
                packageName = record.packageName,
                appName = record.appName,
                cleanedDelta = cleanedDelta,
                keptDelta = -cleanedDelta,
                feedbackDelta = firstTimeFeedback
            )

            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    /** بدون ON CONFLICT DO UPDATE تا روی اندروید ۸ و ۹ (SQLite < 3.24) کاملاً پایدار باشد. */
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
            HAVING cleaned_cnt > 0
            ORDER BY cleaned_cnt DESC
            LIMIT 6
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

    fun getAllFeatureWeights(): Map<String, Float> {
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

    /** بدون ON CONFLICT DO UPDATE تا روی اندروید ۸ و ۹ هم بدون خطا کار کند. */
    fun upsertFeatureWeights(updates: Map<String, Float>) {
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

    fun deleteFeatureWeights(keys: Collection<String>) {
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

    fun pruneFeatureWeights(maxFeatures: Int): Boolean {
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
        private const val DB_VERSION = 4
        private const val TABLE_NOTIFICATIONS = "notifications"
        private const val TABLE_AI_WEIGHTS = "ai_weights"
        private const val TABLE_DAILY_STATS = "daily_app_stats"

        const val MAX_ITEMS_PER_BUCKET = 10
        private const val MAX_STORED_WEIGHT = 3.0f
        private const val STATS_RETENTION_DAYS = 30
        private const val STATS_PRUNE_INTERVAL = 100
        private const val RAPID_KEY_UPDATE_WINDOW_MS = 8_000L
        private const val CONTENT_DEDUP_WINDOW_MS = 30L * 60L * 1000L
    }
}

