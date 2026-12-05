package com.notiglass.app.ui

import android.app.Application
import android.content.Context
import android.os.Build
import android.os.PowerManager
import androidx.lifecycle.AndroidViewModel
import com.notiglass.app.NotiGlassApp
import com.notiglass.app.data.AiClassificationResult
import com.notiglass.app.data.DailySummaryStats
import com.notiglass.app.data.NotificationRecord
import com.notiglass.app.service.NotiGlassListenerService
import com.notiglass.app.service.SummaryNotificationManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val repo = (application as NotiGlassApp).repository

    val cleanedNotifications: StateFlow<List<NotificationRecord>> = repo.cleanedNotifications
    val keptNotifications: StateFlow<List<NotificationRecord>> = repo.keptNotifications
    val stats: StateFlow<DailySummaryStats> = repo.stats
    val isFilterEnabled: StateFlow<Boolean> = repo.isFilterEnabled
    val sensitivity: StateFlow<Float> = repo.sensitivity
    val showCompactLog: StateFlow<Boolean> = repo.showCompactLog
    val isServiceConnected: StateFlow<Boolean> = NotiGlassListenerService.isServiceConnected

    private val _hasNotificationAccess = MutableStateFlow(false)
    val hasNotificationAccess: StateFlow<Boolean> = _hasNotificationAccess.asStateFlow()

    private val _isBatteryOptimized = MutableStateFlow(true)
    val isBatteryOptimized: StateFlow<Boolean> = _isBatteryOptimized.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    init {
        refreshSystemStatus()
    }

    fun refreshSystemStatus() {
        val ctx = getApplication<Application>()
        val granted = NotiGlassListenerService.isNotificationAccessGranted(ctx)
        _hasNotificationAccess.value = granted
        _isBatteryOptimized.value = isIgnoringBatteryOptimizations(ctx).not()

        if (granted && !NotiGlassListenerService.isServiceConnected.value) {
            NotiGlassListenerService.ensureBound(ctx)
        }
        repo.refreshAllAsync()
    }

    fun reconnectService() {
        val ctx = getApplication<Application>()
        NotiGlassListenerService.requestServiceRebind(ctx)
        _toastMessage.value = "درخواست اتصال مجدد به سرویس سیستم ارسال شد."
    }

    fun toggleFilter(enabled: Boolean) {
        repo.setFilterEnabled(enabled)
        syncCompactNotification(repo.stats.value)
    }

    fun updateSensitivity(threshold: Float) {
        repo.setSensitivity(threshold)
    }

    fun toggleCompactLog(show: Boolean) {
        repo.setShowCompactLog(show)
        syncCompactNotification(repo.stats.value)
    }

    fun markAsImportant(record: NotificationRecord) {
        val applied = repo.applyUserFeedbackAsync(record, markAsJunk = false) { updatedStats ->
            syncCompactNotification(updatedStats)
        }
        _toastMessage.value = if (applied) {
            "یاد گرفتم! نوتیفیکیشن‌های مشابه از ${record.appName} دیگه پاک نمی‌شن."
        } else {
            "این مورد قبلاً به عنوان مهم ثبت شده بود."
        }
    }

    fun markAsJunk(record: NotificationRecord) {
        NotiGlassListenerService.getActiveInstance()?.dismissActiveIfPresent(record.sbnKey)
        val applied = repo.applyUserFeedbackAsync(record, markAsJunk = true) { updatedStats ->
            syncCompactNotification(updatedStats)
        }
        _toastMessage.value = if (applied) {
            "یاد گرفتم! الگوهای مشابه در ${record.appName} از این به بعد پاک می‌شن."
        } else {
            "این مورد قبلاً به عنوان آشغال ثبت شده بود."
        }
    }

    fun clearHistory() {
        repo.clearHistoryAsync { updatedStats ->
            syncCompactNotification(updatedStats)
        }
        _toastMessage.value = "تاریخچه گزارش‌ها پاک شد (حافظه یادگیری AI حفظ شد)."
    }

    fun resetAiMemory() {
        repo.resetAiMemoryAsync { updatedStats ->
            syncCompactNotification(updatedStats)
        }
        _toastMessage.value = "حافظه یادگیری هوش مصنوعی به حالت اولیه برگشت."
    }

    fun testAiOnSample(
        packageName: String,
        title: String,
        text: String
    ): AiClassificationResult {
        return repo.aiEngine.classify(
            packageName = packageName.ifBlank { "com.sample.app" },
            channelId = "",
            category = "",
            title = title,
            text = text,
            sensitivityThreshold = repo.sensitivity.value
        )
    }

    fun consumeToast() {
        _toastMessage.value = null
    }

    private fun syncCompactNotification(currentStats: DailySummaryStats) {
        SummaryNotificationManager.updateCompactLog(
            context = getApplication(),
            stats = currentStats,
            isFilterActive = repo.isFilterEnabled.value,
            showCompactLog = repo.showCompactLog.value
        )
    }

    private fun isIgnoringBatteryOptimizations(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return true
        val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        return pm.isIgnoringBatteryOptimizations(context.packageName)
    }
}

