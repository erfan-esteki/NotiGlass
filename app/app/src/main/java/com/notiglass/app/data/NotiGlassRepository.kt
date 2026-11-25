package com.notiglass.app.data

import android.content.Context
import android.content.SharedPreferences
import com.notiglass.app.ai.OnDeviceNotiAi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * مخزن مرکزی داده‌ها با اجرای کاملاً غیرمسدودکننده (Off-Main-Thread) روی Dispatchers.IO
 * برای جلوگیری از هرگونه لگ یا ANR در رابط کاربری و سرویس پس‌زمینه.
 */
class NotiGlassRepository(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val database = NotiGlassDatabase(context)
    val aiEngine = OnDeviceNotiAi(database)

    private val _cleanedNotifications = MutableStateFlow<List<NotificationRecord>>(emptyList())
    val cleanedNotifications: StateFlow<List<NotificationRecord>> = _cleanedNotifications.asStateFlow()

    private val _keptNotifications = MutableStateFlow<List<NotificationRecord>>(emptyList())
    val keptNotifications: StateFlow<List<NotificationRecord>> = _keptNotifications.asStateFlow()

    private val _stats = MutableStateFlow(DailySummaryStats())
    val stats: StateFlow<DailySummaryStats> = _stats.asStateFlow()

    private val _isFilterEnabled = MutableStateFlow(prefs.getBoolean(KEY_FILTER_ENABLED, true))
    val isFilterEnabled: StateFlow<Boolean> = _isFilterEnabled.asStateFlow()

    private val _sensitivity = MutableStateFlow(prefs.getFloat(KEY_SENSITIVITY, 0.58f))
    val sensitivity: StateFlow<Float> = _sensitivity.asStateFlow()

    private val _showCompactLog = MutableStateFlow(prefs.getBoolean(KEY_SHOW_COMPACT_LOG, true))
    val showCompactLog: StateFlow<Boolean> = _showCompactLog.asStateFlow()

    init {
        ioScope.launch {
            aiEngine.preloadCache()
            refreshAllSync()
        }
    }

    fun refreshAllAsync() {
        ioScope.launch { refreshAllSync() }
    }

    @Synchronized
    private fun refreshAllSync() {
        _cleanedNotifications.value = database.getNotifications(NotificationDecision.CLEANED)
        _keptNotifications.value = database.getNotifications(NotificationDecision.KEPT)
        _stats.value = database.getDailySummaryStats()
    }

    fun recordNotificationAsync(record: NotificationRecord, onComplete: ((DailySummaryStats) -> Unit)? = null) {
        ioScope.launch {
            database.insertNotification(record)
            refreshAllSync()
            onComplete?.invoke(_stats.value)
        }
    }

    fun applyUserFeedbackAsync(
        record: NotificationRecord,
        markAsJunk: Boolean,
        onComplete: ((DailySummaryStats) -> Unit)? = null
    ) {
        ioScope.launch {
            aiEngine.learnFromFeedback(
                packageName = record.packageName,
                channelId = record.channelId,
                category = record.category,
                title = record.title,
                text = record.text,
                shouldBeJunk = markAsJunk
            )

            val newDecision = if (markAsJunk) NotificationDecision.CLEANED else NotificationDecision.KEPT
            val feedback = if (markAsJunk) UserFeedback.MARKED_JUNK else UserFeedback.MARKED_IMPORTANT
            val reason = if (markAsJunk) {
                "تایید شما: آشغال (الگوهای مشابه پاک می‌شوند)"
            } else {
                "تایید شما: مهم (الگوهای مشابه حفظ می‌شوند)"
            }

            database.updateNotificationFeedback(
                id = record.id,
                newDecision = newDecision,
                feedback = feedback,
                updatedReason = reason
            )
            refreshAllSync()
            onComplete?.invoke(_stats.value)
        }
    }

    fun setFilterEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_FILTER_ENABLED, enabled).apply()
        _isFilterEnabled.value = enabled
    }

    fun setSensitivity(threshold: Float) {
        val clamped = threshold.coerceIn(0.35f, 0.80f)
        prefs.edit().putFloat(KEY_SENSITIVITY, clamped).apply()
        _sensitivity.value = clamped
    }

    fun setShowCompactLog(show: Boolean) {
        prefs.edit().putBoolean(KEY_SHOW_COMPACT_LOG, show).apply()
        _showCompactLog.value = show
    }

    fun clearHistoryAsync(onComplete: ((DailySummaryStats) -> Unit)? = null) {
        ioScope.launch {
            database.clearHistory()
            refreshAllSync()
            onComplete?.invoke(_stats.value)
        }
    }

    fun resetAiMemoryAsync(onComplete: ((DailySummaryStats) -> Unit)? = null) {
        ioScope.launch {
            database.resetAiMemory()
            aiEngine.clearCache()
            refreshAllSync()
            onComplete?.invoke(_stats.value)
        }
    }

    companion object {
        private const val PREFS_NAME = "notiglass_prefs"
        private const val KEY_FILTER_ENABLED = "filter_enabled"
        private const val KEY_SENSITIVITY = "ai_sensitivity"
        private const val KEY_SHOW_COMPACT_LOG = "show_compact_log"
    }
}
