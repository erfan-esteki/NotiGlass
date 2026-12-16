package com.notiglass.app.data

enum class NotificationDecision(val code: Int) {
    KEPT(0),
    CLEANED(1);

    companion object {
        fun fromCode(code: Int): NotificationDecision =
            if (code == 1) CLEANED else KEPT
    }
}

enum class UserFeedback(val code: Int) {
    NONE(0),
    MARKED_IMPORTANT(1),
    MARKED_JUNK(2);

    companion object {
        fun fromCode(code: Int): UserFeedback = when (code) {
            1 -> MARKED_IMPORTANT
            2 -> MARKED_JUNK
            else -> NONE
        }
    }
}

enum class UpsertOutcome {
    INSERTED,
    UPDATED_IN_PLACE,
    DUPLICATE_IGNORED
}

enum class ListenerHealthState {
    ACTIVE,
    PAUSED_BY_USER,
    PERMISSION_MISSING,
    DISCONNECTED,
    BATTERY_RESTRICTED
}

enum class AppFilterMode(val code: Int) {
    SMART_AI(0),
    ALWAYS_KEEP(1),
    ALWAYS_CLEAN(2);

    companion object {
        fun fromCode(code: Int): AppFilterMode = when (code) {
            1 -> ALWAYS_KEEP
            2 -> ALWAYS_CLEAN
            else -> SMART_AI
        }
    }
}

enum class RuleAction(val code: Int) {
    KEEP(0),
    CLEAN(1);

    companion object {
        fun fromCode(code: Int): RuleAction =
            if (code == 1) CLEAN else KEEP
    }
}

enum class ThemeMode(val code: Int) {
    SYSTEM(0),
    DARK(1),
    LIGHT(2);

    companion object {
        fun fromCode(code: Int): ThemeMode = when (code) {
            1 -> DARK
            2 -> LIGHT
            else -> SYSTEM
        }
    }
}

enum class AppLanguage(val code: String) {
    SYSTEM("system"),
    EN("en"),
    FA("fa");

    companion object {
        fun fromCode(code: String?): AppLanguage = when (code) {
            "en" -> EN
            "fa" -> FA
            else -> SYSTEM
        }
    }
}

data class SystemHealthSnapshot(
    val state: ListenerHealthState = ListenerHealthState.PERMISSION_MISSING,
    val hasConsent: Boolean = false,
    val hasNotificationAccess: Boolean = false,
    val isServiceConnected: Boolean = false,
    val isFilterEnabled: Boolean = true,
    val isBackgroundRestricted: Boolean = false,
    val isIgnoringBatteryOptimizations: Boolean = false,
    val isPostNotificationsGranted: Boolean = true,
    val lastConnectedAt: Long = 0L,
    val lastDisconnectedAt: Long = 0L,
    val lastProcessedAt: Long = 0L,
    val consecutiveFailedRebinds: Int = 0,
    val lastExitReasonSummary: String = "NONE",
    val checkedAt: Long = 0L
)

data class NotificationRecord(
    val id: Long = 0L,
    val sbnKey: String,
    val packageName: String,
    val appName: String,
    val channelId: String,
    val category: String,
    val title: String,
    val text: String,
    val timestamp: Long,
    val decision: NotificationDecision,
    val junkScore: Float,
    val reason: String,
    val userFeedback: UserFeedback = UserFeedback.NONE
)

data class AiClassificationResult(
    val isJunk: Boolean,
    val junkProbability: Float,
    val reason: String,
    val matchedSignals: List<String>
)

data class DailySummaryStats(
    val cleanedTodayCount: Int = 0,
    val cleanedTodayAppCount: Int = 0,
    val keptTodayCount: Int = 0,
    val totalCleanedCount: Int = 0,
    val totalKeptCount: Int = 0,
    val feedbackCount: Int = 0,
    val learnedFeatureCount: Int = 0,
    val topCleanedApps: List<AppCleanStat> = emptyList()
)

data class AppCleanStat(
    val packageName: String,
    val appName: String,
    val cleanedCount: Int,
    val keptCount: Int
)

data class FilterRule(
    val id: Long = 0L,
    val name: String,
    val packageName: String = "",
    val appName: String = "",
    val keyword: String = "",
    val action: RuleAction = RuleAction.KEEP,
    val enabled: Boolean = true,
    val createdAt: Long = 0L
)

data class AppPolicy(
    val packageName: String,
    val appName: String,
    val mode: AppFilterMode = AppFilterMode.SMART_AI,
    val updatedAt: Long = 0L
)

data class RuleMatchResult(
    val decision: NotificationDecision,
    val reasonCode: String,
    val ruleLabel: String
)

data class InstalledAppInfo(
    val packageName: String,
    val appName: String
)

data class DiagnosticEvent(
    val id: Long = 0L,
    val timestamp: Long,
    val eventType: String,
    val detailCode: String
)
