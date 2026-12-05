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

