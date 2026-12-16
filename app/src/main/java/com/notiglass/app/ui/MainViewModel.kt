package com.notiglass.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.notiglass.app.NotiGlassApp
import com.notiglass.app.R
import com.notiglass.app.data.AiClassificationResult
import com.notiglass.app.data.AppFilterMode
import com.notiglass.app.data.AppLanguage
import com.notiglass.app.data.AppPolicy
import com.notiglass.app.data.DailySummaryStats
import com.notiglass.app.data.DiagnosticEvent
import com.notiglass.app.data.FilterRule
import com.notiglass.app.data.InstalledAppInfo
import com.notiglass.app.data.NotificationRecord
import com.notiglass.app.data.SystemHealthSnapshot
import com.notiglass.app.data.ThemeMode
import com.notiglass.app.service.ListenerRecovery
import com.notiglass.app.service.SummaryNotificationManager
import com.notiglass.app.ui.components.AppIconCache
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val repo = (application as NotiGlassApp).repository

    val cleanedNotifications: StateFlow<List<NotificationRecord>> = repo.cleanedNotifications
    val keptNotifications: StateFlow<List<NotificationRecord>> = repo.keptNotifications
    val stats: StateFlow<DailySummaryStats> = repo.stats
    val filterRules: StateFlow<List<FilterRule>> = repo.filterRules
    val appPolicies: StateFlow<Map<String, AppPolicy>> = repo.appPolicies
    val diagnostics: StateFlow<List<DiagnosticEvent>> = repo.diagnostics
    val healthSnapshot: StateFlow<SystemHealthSnapshot> = repo.healthSnapshot

    val hasAcceptedDisclosure: StateFlow<Boolean> = repo.hasAcceptedDisclosure
    val isFilterEnabled: StateFlow<Boolean> = repo.isFilterEnabled
    val sensitivity: StateFlow<Float> = repo.sensitivity
    val showCompactLog: StateFlow<Boolean> = repo.showCompactLog
    val themeMode: StateFlow<ThemeMode> = repo.themeMode
    val useDynamicColor: StateFlow<Boolean> = repo.useDynamicColor
    val appLanguage: StateFlow<AppLanguage> = repo.appLanguage

    private val launchableApps = MutableStateFlow<List<InstalledAppInfo>>(emptyList())
    val availableApps: StateFlow<List<InstalledAppInfo>> = combine(
        launchableApps,
        repo.knownApps,
        repo.appPolicies
    ) { installed, known, policies ->
        val merged = LinkedHashMap<String, InstalledAppInfo>()
        for (app in installed) {
            merged[app.packageName] = app
        }
        for (app in known) {
            merged.putIfAbsent(app.packageName, app)
        }
        for ((pkg, policy) in policies) {
            merged.putIfAbsent(pkg, InstalledAppInfo(pkg, policy.appName.ifBlank { pkg }))
        }
        merged.values.sortedBy { it.appName.lowercase() }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    private val _showDisclosureDialog = MutableStateFlow(false)
    val showDisclosureDialog: StateFlow<Boolean> = _showDisclosureDialog.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    init {
        refreshSystemStatus("INIT")
    }

    fun refreshSystemStatus(triggerSource: String = "RESUME") {
        val ctx = getApplication<Application>()
        repo.refreshHealthSnapshotAsync(triggerSource)
        repo.refreshAllAsync()
        viewModelScope.launch {
            launchableApps.value = AppIconCache.queryLaunchableApps(ctx)
        }
    }

    fun acceptDisclosure() {
        repo.setDisclosureAccepted(true)
        repo.recordDiagnosticAsync("DISCLOSURE_ACCEPTED", "USER_CONSENT")
        _showDisclosureDialog.value = false
        refreshSystemStatus("CONSENT")
    }

    fun openDisclosureDialog() {
        _showDisclosureDialog.value = true
    }

    fun dismissDisclosureDialog() {
        _showDisclosureDialog.value = false
    }

    fun reconnectService() {
        val ctx = getApplication<Application>()
        ListenerRecovery.requestSimpleRebind(ctx)
        repo.recordDiagnosticAsync("MANUAL_REBIND", "USER_TAPPED")
        _toastMessage.value = ctx.getString(R.string.toast_rebind_requested)
        viewModelScope.launch {
            kotlinx.coroutines.delay(900L)
            refreshSystemStatus("MANUAL")
        }
    }

    fun toggleFilter(enabled: Boolean) {
        repo.setFilterEnabled(enabled)
        refreshSystemStatus("TOGGLE_FILTER")
    }

    fun updateSensitivity(threshold: Float) {
        repo.setSensitivity(threshold)
    }

    fun toggleCompactLog(show: Boolean) {
        repo.setShowCompactLog(show)
        val snapshot = ListenerRecovery.buildHealthSnapshot(getApplication())
        repo.updateHealthSnapshot(snapshot)
        SummaryNotificationManager.updateCompactLog(
            context = getApplication(),
            stats = repo.stats.value,
            healthState = snapshot.state,
            showCompactLog = show
        )
    }

    fun updateThemeMode(mode: ThemeMode) {
        repo.setThemeMode(mode)
    }

    fun updateDynamicColor(enabled: Boolean) {
        repo.setUseDynamicColor(enabled)
    }

    fun updateAppLanguage(language: AppLanguage) {
        repo.setAppLanguage(language)
        SummaryNotificationManager.ensureChannel(getApplication())
        val snapshot = ListenerRecovery.buildHealthSnapshot(getApplication())
        SummaryNotificationManager.updateCompactLog(
            context = getApplication(),
            stats = repo.stats.value,
            healthState = snapshot.state,
            showCompactLog = repo.showCompactLog.value
        )
    }

    fun markAsImportant(record: NotificationRecord) {
        val ctx = getApplication<Application>()
        val scheduled = repo.applyUserFeedbackAsync(record, markAsJunk = false) { applied, updatedStats ->
            syncCompactNotification(updatedStats)
            if (!applied) {
                _toastMessage.value = ctx.getString(R.string.toast_feedback_already)
            }
        }
        _toastMessage.value = if (scheduled) {
            ctx.getString(R.string.toast_feedback_important, record.appName)
        } else {
            ctx.getString(R.string.toast_feedback_already)
        }
    }

    fun markAsJunk(record: NotificationRecord) {
        val ctx = getApplication<Application>()
        com.notiglass.app.service.NotiGlassListenerService.getActiveInstance()
            ?.dismissActiveIfPresent(record.sbnKey)
        val scheduled = repo.applyUserFeedbackAsync(record, markAsJunk = true) { applied, updatedStats ->
            syncCompactNotification(updatedStats)
            if (!applied) {
                _toastMessage.value = ctx.getString(R.string.toast_feedback_already)
            }
        }
        _toastMessage.value = if (scheduled) {
            ctx.getString(R.string.toast_feedback_spam, record.appName)
        } else {
            ctx.getString(R.string.toast_feedback_already)
        }
    }

    fun saveFilterRule(rule: FilterRule) {
        val ctx = getApplication<Application>()
        repo.saveFilterRuleAsync(rule) {
            _toastMessage.value = ctx.getString(R.string.toast_rule_saved)
        }
    }

    fun toggleFilterRule(ruleId: Long, enabled: Boolean) {
        repo.toggleFilterRuleAsync(ruleId, enabled)
    }

    fun deleteFilterRule(ruleId: Long) {
        val ctx = getApplication<Application>()
        repo.deleteFilterRuleAsync(ruleId)
        _toastMessage.value = ctx.getString(R.string.toast_rule_deleted)
    }

    fun setAppPolicy(packageName: String, appName: String, mode: AppFilterMode) {
        val ctx = getApplication<Application>()
        repo.setAppPolicyAsync(packageName, appName, mode)
        _toastMessage.value = ctx.getString(R.string.toast_policy_updated, appName)
    }

    fun clearHistory() {
        val ctx = getApplication<Application>()
        repo.clearHistoryAsync { updatedStats ->
            syncCompactNotification(updatedStats)
        }
        _toastMessage.value = ctx.getString(R.string.toast_history_cleared)
    }

    fun resetAiMemory() {
        val ctx = getApplication<Application>()
        repo.resetAiMemoryAsync { updatedStats ->
            syncCompactNotification(updatedStats)
        }
        _toastMessage.value = ctx.getString(R.string.toast_ai_reset)
    }

    fun testSampleAsync(
        packageName: String,
        title: String,
        text: String,
        onResult: (AiClassificationResult) -> Unit
    ) {
        viewModelScope.launch {
            val result = repo.evaluateSampleOffMain(packageName, title, text)
            onResult(result)
        }
    }

    fun consumeToast() {
        _toastMessage.value = null
    }

    private fun syncCompactNotification(currentStats: DailySummaryStats) {
        val snapshot = ListenerRecovery.buildHealthSnapshot(getApplication())
        repo.updateHealthSnapshot(snapshot)
        SummaryNotificationManager.updateCompactLog(
            context = getApplication(),
            stats = currentStats,
            healthState = snapshot.state,
            showCompactLog = repo.showCompactLog.value
        )
    }
}
