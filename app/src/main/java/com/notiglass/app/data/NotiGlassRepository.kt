package com.notiglass.app.data

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import com.notiglass.app.ai.OnDeviceNotiAi
import com.notiglass.app.ai.RuleEvaluator
import com.notiglass.app.service.ListenerRecovery
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

/**
 * Central application repository backed by a single-threaded DB/AI dispatcher to eliminate
 * SQLite locking and concurrent state races, plus synchronous preference persistence for
 * listener health and recovery telemetry.
 */
class NotiGlassRepository(context: Context) {

    private val appContext = context.applicationContext
    private val prefs: SharedPreferences =
        appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    @OptIn(ExperimentalCoroutinesApi::class)
    private val dbDispatcher = Dispatchers.IO.limitedParallelism(1)
    private val ioScope = CoroutineScope(SupervisorJob() + dbDispatcher)

    private fun launchSafe(block: () -> Unit) {
        ioScope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                Log.e(TAG, "Background repository operation failed safely", t)
            }
        }
    }

    val database = NotiGlassDatabase(appContext)
    val aiEngine = OnDeviceNotiAi(database)

    private val _cleanedNotifications = MutableStateFlow<List<NotificationRecord>>(emptyList())
    val cleanedNotifications: StateFlow<List<NotificationRecord>> = _cleanedNotifications.asStateFlow()

    private val _keptNotifications = MutableStateFlow<List<NotificationRecord>>(emptyList())
    val keptNotifications: StateFlow<List<NotificationRecord>> = _keptNotifications.asStateFlow()

    private val _stats = MutableStateFlow(DailySummaryStats())
    val stats: StateFlow<DailySummaryStats> = _stats.asStateFlow()

    private val _filterRules = MutableStateFlow<List<FilterRule>>(emptyList())
    val filterRules: StateFlow<List<FilterRule>> = _filterRules.asStateFlow()

    private val _appPolicies = MutableStateFlow<Map<String, AppPolicy>>(emptyMap())
    val appPolicies: StateFlow<Map<String, AppPolicy>> = _appPolicies.asStateFlow()

    private val _diagnostics = MutableStateFlow<List<DiagnosticEvent>>(emptyList())
    val diagnostics: StateFlow<List<DiagnosticEvent>> = _diagnostics.asStateFlow()

    private val _knownApps = MutableStateFlow<List<InstalledAppInfo>>(emptyList())
    val knownApps: StateFlow<List<InstalledAppInfo>> = _knownApps.asStateFlow()

    private val _hasAcceptedDisclosure = MutableStateFlow(prefs.getBoolean(KEY_DISCLOSURE_ACCEPTED, false))
    val hasAcceptedDisclosure: StateFlow<Boolean> = _hasAcceptedDisclosure.asStateFlow()

    private val _isFilterEnabled = MutableStateFlow(prefs.getBoolean(KEY_FILTER_ENABLED, true))
    val isFilterEnabled: StateFlow<Boolean> = _isFilterEnabled.asStateFlow()

    private val _sensitivity = MutableStateFlow(prefs.getFloat(KEY_SENSITIVITY, 0.58f).coerceIn(0.35f, 0.80f))
    val sensitivity: StateFlow<Float> = _sensitivity.asStateFlow()

    private val _showCompactLog = MutableStateFlow(prefs.getBoolean(KEY_SHOW_COMPACT_LOG, true))
    val showCompactLog: StateFlow<Boolean> = _showCompactLog.asStateFlow()

    private val _themeMode = MutableStateFlow(
        ThemeMode.fromCode(prefs.getInt(KEY_THEME_MODE, ThemeMode.SYSTEM.code))
    )
    val themeMode: StateFlow<ThemeMode> = _themeMode.asStateFlow()

    private val _useDynamicColor = MutableStateFlow(prefs.getBoolean(KEY_DYNAMIC_COLOR, true))
    val useDynamicColor: StateFlow<Boolean> = _useDynamicColor.asStateFlow()

    private val _appLanguage = MutableStateFlow(
        AppLanguage.fromCode(prefs.getString(KEY_APP_LANGUAGE, AppLanguage.SYSTEM.code))
    )
    val appLanguage: StateFlow<AppLanguage> = _appLanguage.asStateFlow()

    private val _healthSnapshot = MutableStateFlow(
        SystemHealthSnapshot(
            hasConsent = _hasAcceptedDisclosure.value,
            isFilterEnabled = _isFilterEnabled.value,
            lastConnectedAt = prefs.getLong(KEY_LAST_CONNECTED_AT, 0L),
            lastDisconnectedAt = prefs.getLong(KEY_LAST_DISCONNECTED_AT, 0L),
            lastProcessedAt = prefs.getLong(KEY_LAST_PROCESSED_AT, 0L),
            consecutiveFailedRebinds = prefs.getInt(KEY_FAILED_REBINDS, 0)
        )
    )
    val healthSnapshot: StateFlow<SystemHealthSnapshot> = _healthSnapshot.asStateFlow()

    init {
        launchSafe {
            database.pruneExpiredNotificationsOnStartup()
            aiEngine.preloadCache()
            refreshAllSync()
        }
    }

    fun runOnDbThread(block: () -> Unit) {
        launchSafe(block)
    }

    fun shouldUsePersianLabels(): Boolean {
        return when (_appLanguage.value) {
            AppLanguage.FA -> true
            AppLanguage.EN -> false
            AppLanguage.SYSTEM -> Locale.getDefault().language.equals("fa", ignoreCase = true)
        }
    }

    fun formatRuleMatchReason(match: RuleMatchResult, usePersian: Boolean): String {
        return if (usePersian) {
            when (match.reasonCode) {
                RuleEvaluator.REASON_APP_ALWAYS_KEEP -> "سیاست اپلیکیشن: همیشه مهم (${match.ruleLabel})"
                RuleEvaluator.REASON_RULE_KEEP -> "قانون نگهداری: ${match.ruleLabel}"
                RuleEvaluator.REASON_RULE_CLEAN -> "قانون پاک‌سازی: ${match.ruleLabel}"
                RuleEvaluator.REASON_APP_ALWAYS_CLEAN -> "سیاست اپلیکیشن: همیشه پاک (${match.ruleLabel})"
                else -> match.ruleLabel
            }
        } else {
            when (match.reasonCode) {
                RuleEvaluator.REASON_APP_ALWAYS_KEEP -> "App policy: Always keep (${match.ruleLabel})"
                RuleEvaluator.REASON_RULE_KEEP -> "Keep rule: ${match.ruleLabel}"
                RuleEvaluator.REASON_RULE_CLEAN -> "Clean rule: ${match.ruleLabel}"
                RuleEvaluator.REASON_APP_ALWAYS_CLEAN -> "App policy: Always clean (${match.ruleLabel})"
                else -> match.ruleLabel
            }
        }
    }

    fun refreshAllAsync(onComplete: ((DailySummaryStats) -> Unit)? = null) {
        launchSafe {
            refreshAllSync()
            onComplete?.invoke(_stats.value)
        }
    }

    private fun refreshAllSync() {
        _cleanedNotifications.value = database.getNotifications(
            decision = NotificationDecision.CLEANED,
            limit = NotiGlassDatabase.MAX_ITEMS_PER_BUCKET
        )
        _keptNotifications.value = database.getNotifications(
            decision = NotificationDecision.KEPT,
            limit = NotiGlassDatabase.MAX_ITEMS_PER_BUCKET
        )
        _stats.value = database.getDailySummaryStats()
        _filterRules.value = database.getFilterRules()
        _appPolicies.value = database.getAppPolicies()
        _diagnostics.value = database.getRecentDiagnostics()
        _knownApps.value = database.getKnownAppsFromStats()
    }

    fun recordNotificationAsync(
        record: NotificationRecord,
        contentHash: String,
        onComplete: ((DailySummaryStats, UpsertOutcome) -> Unit)? = null
    ) {
        launchSafe {
            val outcome = database.upsertNotification(record, contentHash)
            markNotificationProcessed(record.timestamp)
            if (outcome != UpsertOutcome.DUPLICATE_IGNORED) {
                refreshAllSync()
            }
            onComplete?.invoke(_stats.value, outcome)
        }
    }

    /**
     * Synchronous DB/AI pipeline executed inside an already-queued dbDispatcher task.
     */
    fun recordNotificationOnDbThread(
        record: NotificationRecord,
        contentHash: String
    ): Pair<DailySummaryStats, UpsertOutcome> {
        val outcome = database.upsertNotification(record, contentHash)
        markNotificationProcessed(record.timestamp)
        if (outcome != UpsertOutcome.DUPLICATE_IGNORED) {
            refreshAllSync()
        }
        return _stats.value to outcome
    }

    fun applyUserFeedbackAsync(
        record: NotificationRecord,
        markAsJunk: Boolean,
        onResult: ((applied: Boolean, stats: DailySummaryStats) -> Unit)? = null
    ): Boolean {
        val targetFeedback = if (markAsJunk) UserFeedback.MARKED_JUNK else UserFeedback.MARKED_IMPORTANT
        if (record.userFeedback == targetFeedback) {
            return false
        }
        val useFa = shouldUsePersianLabels()

        launchSafe {
            val reason = if (markAsJunk) {
                if (useFa) "تایید شما: تبلیغ/اضافی (الگوهای مشابه پاک می‌شوند)"
                else "Confirmed spam (similar patterns will be cleaned)"
            } else {
                if (useFa) "تایید شما: مهم (الگوهای مشابه حفظ می‌شوند)"
                else "Confirmed important (similar patterns will be kept)"
            }

            val updated = database.updateNotificationFeedback(
                recordId = record.id,
                newDecision = if (markAsJunk) NotificationDecision.CLEANED else NotificationDecision.KEPT,
                feedback = targetFeedback,
                updatedReason = reason
            )
            if (updated) {
                aiEngine.learnFromFeedback(
                    packageName = record.packageName,
                    channelId = record.channelId,
                    category = record.category,
                    title = record.title,
                    text = record.text,
                    shouldBeJunk = markAsJunk,
                    sensitivityThreshold = _sensitivity.value
                )
                refreshAllSync()
            }
            onResult?.invoke(updated, _stats.value)
        }
        return true
    }

    suspend fun evaluateSampleOffMain(
        packageName: String,
        title: String,
        text: String
    ): AiClassificationResult = withContext(dbDispatcher) {
        aiEngine.preloadCache()
        val pkg = packageName.ifBlank { "com.sample.app" }
        val useFa = shouldUsePersianLabels()
        val ruleMatch = RuleEvaluator.evaluate(
            packageName = pkg,
            title = title,
            text = text,
            appPolicies = _appPolicies.value,
            rules = _filterRules.value
        )
        if (ruleMatch != null) {
            val isJunk = ruleMatch.decision == NotificationDecision.CLEANED
            return@withContext AiClassificationResult(
                isJunk = isJunk,
                junkProbability = if (isJunk) 1.0f else 0.0f,
                reason = formatRuleMatchReason(ruleMatch, useFa),
                matchedSignals = listOf(ruleMatch.ruleLabel)
            )
        }
        aiEngine.classify(
            packageName = pkg,
            channelId = "",
            category = "",
            title = title,
            text = text,
            sensitivityThreshold = _sensitivity.value,
            usePersianLabels = useFa
        )
    }

    // --- Rules & Per-App Policies ---

    fun saveFilterRuleAsync(rule: FilterRule, onComplete: (() -> Unit)? = null) {
        launchSafe {
            database.upsertFilterRule(rule)
            refreshAllSync()
            onComplete?.invoke()
        }
    }

    fun toggleFilterRuleAsync(ruleId: Long, enabled: Boolean) {
        launchSafe {
            database.setFilterRuleEnabled(ruleId, enabled)
            refreshAllSync()
        }
    }

    fun deleteFilterRuleAsync(ruleId: Long) {
        launchSafe {
            database.deleteFilterRule(ruleId)
            refreshAllSync()
        }
    }

    fun setAppPolicyAsync(packageName: String, appName: String, mode: AppFilterMode) {
        launchSafe {
            database.setAppPolicy(packageName, appName, mode)
            refreshAllSync()
        }
    }

    // --- Preferences & Consent ---

    fun setDisclosureAccepted(accepted: Boolean) {
        prefs.edit().putBoolean(KEY_DISCLOSURE_ACCEPTED, accepted).commit()
        _hasAcceptedDisclosure.value = accepted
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

    fun setThemeMode(mode: ThemeMode) {
        prefs.edit().putInt(KEY_THEME_MODE, mode.code).apply()
        _themeMode.value = mode
    }

    fun setUseDynamicColor(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_DYNAMIC_COLOR, enabled).apply()
        _useDynamicColor.value = enabled
    }

    fun setAppLanguage(language: AppLanguage) {
        prefs.edit().putString(KEY_APP_LANGUAGE, language.code).apply()
        _appLanguage.value = language
    }

    // --- Resilience & Diagnostics Telemetry (Privacy-Safe, Zero Notification Content) ---

    fun markListenerConnected(now: Long = System.currentTimeMillis()) {
        prefs.edit()
            .putLong(KEY_LAST_CONNECTED_AT, now)
            .putInt(KEY_FAILED_REBINDS, 0)
            .commit()
        launchSafe {
            database.recordDiagnostic("LISTENER_CONNECTED", "BOUND", now)
            _diagnostics.value = database.getRecentDiagnostics()
        }
    }

    fun markListenerDisconnected(now: Long = System.currentTimeMillis()) {
        prefs.edit()
            .putLong(KEY_LAST_DISCONNECTED_AT, now)
            .commit()
        launchSafe {
            database.recordDiagnostic("LISTENER_DISCONNECTED", "UNBOUND", now)
            _diagnostics.value = database.getRecentDiagnostics()
        }
    }

    fun markNotificationProcessed(timestamp: Long = System.currentTimeMillis()) {
        prefs.edit().putLong(KEY_LAST_PROCESSED_AT, timestamp).apply()
    }

    fun getLastConnectedAt(): Long = prefs.getLong(KEY_LAST_CONNECTED_AT, 0L)
    fun getLastDisconnectedAt(): Long = prefs.getLong(KEY_LAST_DISCONNECTED_AT, 0L)
    fun getLastProcessedAt(): Long = prefs.getLong(KEY_LAST_PROCESSED_AT, 0L)
    fun getConsecutiveFailedRebinds(): Int = prefs.getInt(KEY_FAILED_REBINDS, 0)
    fun getLastComponentToggleAt(): Long = prefs.getLong(KEY_LAST_COMPONENT_TOGGLE_AT, 0L)

    fun recordRebindAttempt(toggledComponent: Boolean, now: Long = System.currentTimeMillis()) {
        val nextCount = getConsecutiveFailedRebinds() + 1
        val editor = prefs.edit().putInt(KEY_FAILED_REBINDS, nextCount)
        if (toggledComponent) {
            editor.putLong(KEY_LAST_COMPONENT_TOGGLE_AT, now)
        }
        editor.commit()
    }

    fun recordDiagnosticAsync(eventType: String, detailCode: String, timestamp: Long = System.currentTimeMillis()) {
        launchSafe {
            database.recordDiagnostic(eventType, detailCode, timestamp)
            _diagnostics.value = database.getRecentDiagnostics()
        }
    }

    fun recordDiagnosticSync(eventType: String, detailCode: String, timestamp: Long = System.currentTimeMillis()) {
        try {
            database.recordDiagnostic(eventType, detailCode, timestamp)
            _diagnostics.value = database.getRecentDiagnostics()
        } catch (t: Throwable) {
            Log.w(TAG, "Failed to write diagnostic event", t)
        }
    }

    fun updateHealthSnapshot(snapshot: SystemHealthSnapshot) {
        _healthSnapshot.value = snapshot
    }

    fun refreshHealthSnapshotAsync(triggerSource: String, onComplete: ((SystemHealthSnapshot) -> Unit)? = null) {
        launchSafe {
            val snapshot = ListenerRecovery.executeHealthCheckAndRecover(appContext, triggerSource)
            onComplete?.invoke(snapshot)
        }
    }

    fun clearHistoryAsync(onComplete: ((DailySummaryStats) -> Unit)? = null) {
        launchSafe {
            database.clearHistory()
            database.recordDiagnostic("HISTORY_CLEARED", "USER_ACTION")
            refreshAllSync()
            onComplete?.invoke(_stats.value)
        }
    }

    fun resetAiMemoryAsync(onComplete: ((DailySummaryStats) -> Unit)? = null) {
        launchSafe {
            database.resetAiMemory()
            aiEngine.clearCache()
            database.recordDiagnostic("AI_MEMORY_RESET", "USER_ACTION")
            refreshAllSync()
            onComplete?.invoke(_stats.value)
        }
    }

    companion object {
        private const val TAG = "NotiGlassRepo"
        const val PREFS_NAME = "notiglass_prefs"
        private const val KEY_DISCLOSURE_ACCEPTED = "disclosure_accepted"
        private const val KEY_FILTER_ENABLED = "filter_enabled"
        private const val KEY_SENSITIVITY = "ai_sensitivity"
        private const val KEY_SHOW_COMPACT_LOG = "show_compact_log"
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_DYNAMIC_COLOR = "dynamic_color"
        private const val KEY_APP_LANGUAGE = "app_language"
        private const val KEY_LAST_CONNECTED_AT = "last_connected_at"
        private const val KEY_LAST_DISCONNECTED_AT = "last_disconnected_at"
        private const val KEY_LAST_PROCESSED_AT = "last_processed_at"
        private const val KEY_FAILED_REBINDS = "consecutive_failed_rebinds"
        private const val KEY_LAST_COMPONENT_TOGGLE_AT = "last_component_toggle_at"
    }
}
