package com.notiglass.app.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.util.Calendar
import java.util.concurrent.atomic.AtomicInteger

/**
 * دیتابیس SQLite سبک و سریع با ایندکس‌گذاری بهینه و پاک‌سازی دوره‌ای (به جای پاک‌سازی در هر درج).
 */
class NotiGlassDatabase(context: Context) : SQLiteOpenHelper(
    context.applicationContext,
    DB_NAME,
    null,
    DB_VERSION
) {

    private val insertCounter = AtomicInteger(0)

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE $TABLE_NOTIFICATIONS (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                sbn_key TEXT NOT NULL,
                package_name TEXT NOT NULL,
                app_name TEXT NOT NULL,
                channel_id TEXT NOT NULL,
                category TEXT NOT NULL,
                title TEXT NOT NULL,
                text TEXT NOT NULL,
                timestamp INTEGER NOT NULL,
                decision INTEGER NOT NULL,
                junk_score REAL NOT NULL,
                reason TEXT NOT NULL,
                user_feedback INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX idx_noti_timestamp ON $TABLE_NOTIFICATIONS(timestamp DESC)")
        db.execSQL("CREATE INDEX idx_noti_decision ON $TABLE_NOTIFICATIONS(decision, timestamp DESC)")
        db.execSQL("CREATE INDEX idx_noti_pkg_decision ON $TABLE_NOTIFICATIONS(package_name, decision)")

        db.execSQL(
            """
            CREATE TABLE $TABLE_AI_WEIGHTS (
                feature_key TEXT PRIMARY KEY,
                weight REAL NOT NULL,
                hits INTEGER NOT NULL DEFAULT 1,
                updated_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_noti_pkg_decision ON $TABLE_NOTIFICATIONS(package_name, decision)")
        }
    }

    fun insertNotification(record: NotificationRecord): Long {
        val values = ContentValues().apply {
            put("sbn_key", record.sbnKey)
            put("package_name", record.packageName)
            put("app_name", record.appName)
            put("channel_id", record.channelId)
            put("category", record.category)
            put("title", record.title)
            put("text", record.text)
            put("timestamp", record.timestamp)
            put("decision", record.decision.code)
            put("junk_score", record.junkScore)
            put("reason", record.reason)
            put("user_feedback", record.userFeedback.code)
        }
        val id = writableDatabase.insert(TABLE_NOTIFICATIONS, null, values)
        if (insertCounter.incrementAndGet() % PRUNE_INTERVAL == 0) {
            pruneOldRecords()
        }
        return id
    }

    fun updateNotificationFeedback(
        id: Long,
        newDecision: NotificationDecision,
        feedback: UserFeedback,
        updatedReason: String
    ) {
        val values = ContentValues().apply {
            put("decision", newDecision.code)
            put("user_feedback", feedback.code)
            put("reason", updatedReason)
        }
        writableDatabase.update(TABLE_NOTIFICATIONS, values, "id = ?", arrayOf(id.toString()))
    }

    fun getNotifications(decision: NotificationDecision? = null, limit: Int = 150): List<NotificationRecord> {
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
            "timestamp DESC",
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
        val startOfDay = getStartOfDayMillis()

        var cleanedToday = 0
        var cleanedTodayApps = 0
        var keptToday = 0
        var totalCleaned = 0
        var totalKept = 0
        var feedbackCount = 0
        var learnedFeatures = 0

        db.rawQuery(
            "SELECT COUNT(*), COUNT(DISTINCT package_name) FROM $TABLE_NOTIFICATIONS WHERE decision = 1 AND timestamp >= ?",
            arrayOf(startOfDay.toString())
        ).use { c ->
            if (c.moveToFirst()) {
                cleanedToday = c.getInt(0)
                cleanedTodayApps = c.getInt(1)
            }
        }

        db.rawQuery(
            "SELECT COUNT(*) FROM $TABLE_NOTIFICATIONS WHERE decision = 0 AND timestamp >= ?",
            arrayOf(startOfDay.toString())
        ).use { c ->
            if (c.moveToFirst()) keptToday = c.getInt(0)
        }

        db.rawQuery(
            "SELECT COALESCE(SUM(CASE WHEN decision = 1 THEN 1 ELSE 0 END), 0), COALESCE(SUM(CASE WHEN decision = 0 THEN 1 ELSE 0 END), 0), COALESCE(SUM(CASE WHEN user_feedback != 0 THEN 1 ELSE 0 END), 0) FROM $TABLE_NOTIFICATIONS",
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
            SELECT package_name, app_name,
                   SUM(CASE WHEN decision = 1 THEN 1 ELSE 0 END) AS cleaned_cnt,
                   SUM(CASE WHEN decision = 0 THEN 1 ELSE 0 END) AS kept_cnt
            FROM $TABLE_NOTIFICATIONS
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

    fun upsertFeatureWeights(updates: Map<String, Float>) {
        if (updates.isEmpty()) return
        val db = writableDatabase
        val now = System.currentTimeMillis()
        db.beginTransaction()
        try {
            for ((key, newWeight) in updates) {
                val clamped = newWeight.coerceIn(-6.0f, 6.0f)
                db.execSQL(
                    """
                    INSERT INTO $TABLE_AI_WEIGHTS(feature_key, weight, hits, updated_at)
                    VALUES (?, ?, 1, ?)
                    ON CONFLICT(feature_key) DO UPDATE SET
                        weight = excluded.weight,
                        hits = hits + 1,
                        updated_at = excluded.updated_at
                    """.trimIndent(),
                    arrayOf(key, clamped, now)
                )
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun clearHistory() {
        writableDatabase.delete(TABLE_NOTIFICATIONS, null, null)
    }

    fun resetAiMemory() {
        writableDatabase.delete(TABLE_AI_WEIGHTS, null, null)
    }

    private fun pruneOldRecords() {
        writableDatabase.execSQL(
            """
            DELETE FROM $TABLE_NOTIFICATIONS
            WHERE id NOT IN (
                SELECT id FROM $TABLE_NOTIFICATIONS ORDER BY timestamp DESC LIMIT $MAX_HISTORY_ROWS
            )
            """.trimIndent()
        )
    }

    private fun getStartOfDayMillis(): Long {
        val cal = Calendar.getInstance()
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }

    companion object {
        private const val DB_NAME = "notiglass.db"
        private const val DB_VERSION = 2
        private const val TABLE_NOTIFICATIONS = "notifications"
        private const val TABLE_AI_WEIGHTS = "ai_weights"
        private const val MAX_HISTORY_ROWS = 500
        private const val PRUNE_INTERVAL = 25
    }
}
