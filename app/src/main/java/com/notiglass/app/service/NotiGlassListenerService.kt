package com.notiglass.app.service

import android.app.Notification
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import androidx.core.os.BundleCompat
import com.notiglass.app.NotiGlassApp
import com.notiglass.app.ai.RuleEvaluator
import com.notiglass.app.ai.TextNormalizer
import com.notiglass.app.data.NotificationDecision
import com.notiglass.app.data.NotificationRecord
import com.notiglass.app.data.UpsertOutcome
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.lang.ref.WeakReference
import java.util.concurrent.ConcurrentHashMap

/**
 * System-bound NotificationListenerService.
 * - Uses native OS binding (no abusive always-on Foreground Service).
 * - Guards instanceRef identity on disconnect/destroy so overlapping service recreations never
 *   falsely mark the active listener as disconnected.
 * - Offloads AI/Rule evaluation, deduplication, and SQLite persistence onto the single-threaded
 *   repository queue so Android's binder thread never blocks.
 */
class NotiGlassListenerService : NotificationListenerService() {

    private data class SeenEntry(
        val contentHash: String,
        val timestamp: Long,
        val wasJunk: Boolean
    )

    private data class PostedSnapshot(
        val sbnKey: String,
        val pkg: String,
        val appName: String,
        val channelId: String,
        val category: String,
        val groupKey: String?,
        val isGroup: Boolean,
        val title: String,
        val bodyText: String,
        val postTime: Long
    )

    private val ignoredPackages = setOf(
        "android",
        "com.android.systemui",
        "com.android.phone",
        "com.android.dialer",
        "com.google.android.dialer",
        "com.android.deskclock",
        "com.google.android.deskclock"
    )

    private val criticalCategories = setOf(
        Notification.CATEGORY_CALL,
        Notification.CATEGORY_ALARM,
        "navigation",
        Notification.CATEGORY_TRANSPORT,
        Notification.CATEGORY_PROGRESS,
        "stopwatch",
        Notification.CATEGORY_SYSTEM
    )

    private val recentByKey = ConcurrentHashMap<String, SeenEntry>()
    private val recentByContent = ConcurrentHashMap<String, SeenEntry>()
    private val appNameCache = ConcurrentHashMap<String, String>()

    override fun onListenerConnected() {
        super.onListenerConnected()
        instanceRef = WeakReference(this)
        _isServiceConnected.value = true

        val appCtx = applicationContext
        val repo = (application as NotiGlassApp).repository
        repo.markListenerConnected()
        ListenerHealthJobService.schedulePeriodicIfNeeded(appCtx)

        repo.refreshAllAsync { loadedStats ->
            val snapshot = ListenerRecovery.buildHealthSnapshot(appCtx)
            repo.updateHealthSnapshot(snapshot)
            SummaryNotificationManager.updateCompactLog(
                context = appCtx,
                stats = loadedStats,
                healthState = snapshot.state,
                showCompactLog = repo.showCompactLog.value
            )
        }
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        if (instanceRef?.get() === this) {
            instanceRef = null
            _isServiceConnected.value = false
        }

        val appCtx = applicationContext
        val repo = (application as? NotiGlassApp)?.repository
        repo?.markListenerDisconnected()

        if (repo == null || (repo.hasAcceptedDisclosure.value && ListenerRecovery.isNotificationAccessGranted(appCtx))) {
            ListenerRecovery.requestSimpleRebind(appCtx)
            ListenerHealthJobService.scheduleDelayedRebind(appCtx, 3_000L)
        }

        if (repo != null) {
            val snapshot = ListenerRecovery.buildHealthSnapshot(appCtx)
            repo.updateHealthSnapshot(snapshot)
            SummaryNotificationManager.updateCompactLog(
                context = appCtx,
                stats = repo.stats.value,
                healthState = snapshot.state,
                showCompactLog = repo.showCompactLog.value
            )
        }
    }

    override fun onDestroy() {
        if (instanceRef?.get() === this) {
            instanceRef = null
            _isServiceConnected.value = false
        }
        super.onDestroy()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        try {
            handlePosted(sbn)
        } catch (t: Throwable) {
            Log.e(TAG, "onNotificationPosted failed safely", t)
        }
    }

    private fun handlePosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        val pkg = sbn.packageName ?: return
        if (pkg == packageName || pkg in ignoredPackages) return

        val notification = sbn.notification ?: return
        val flags = notification.flags

        if (!sbn.isClearable ||
            sbn.isOngoing ||
            (flags and Notification.FLAG_ONGOING_EVENT) != 0 ||
            (flags and Notification.FLAG_FOREGROUND_SERVICE) != 0 ||
            (flags and Notification.FLAG_GROUP_SUMMARY) != 0 ||
            (flags and Notification.FLAG_NO_CLEAR) != 0
        ) {
            return
        }

        val category = notification.category ?: ""
        if (category in criticalCategories) return

        val extras = notification.extras ?: return
        if (extras.containsKey(Notification.EXTRA_MEDIA_SESSION)) return

        val titleBig = extras.getCharSequence(Notification.EXTRA_TITLE_BIG)?.toString().orEmpty().trim()
        val titleNormal = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty().trim()
        val title = titleBig.ifBlank { titleNormal }

        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString().orEmpty().trim()
        val normalText = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty().trim()
        val subText = extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString().orEmpty().trim()
        val summaryText = extras.getCharSequence(Notification.EXTRA_SUMMARY_TEXT)?.toString().orEmpty().trim()
        val textLines = extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)
            ?.mapNotNull { it?.toString()?.trim()?.takeIf { s -> s.isNotEmpty() } }
            ?.takeLast(3)
            ?.joinToString(" • ")
            .orEmpty()

        val bodyText = when {
            bigText.isNotBlank() -> bigText
            normalText.isNotBlank() -> normalText
            textLines.isNotBlank() -> textLines
            subText.isNotBlank() -> subText
            else -> summaryText
        }

        if (title.isBlank() && bodyText.isBlank()) return

        val repo = (application as NotiGlassApp).repository
        if (!repo.hasAcceptedDisclosure.value || !repo.isFilterEnabled.value) return

        val channelId = notification.channelId.orEmpty()
        val appInfoExtra = BundleCompat.getParcelable(extras, "android.appInfo", ApplicationInfo::class.java)
        val snapshot = PostedSnapshot(
            sbnKey = sbn.key,
            pkg = pkg,
            appName = resolveAppName(pkg, appInfoExtra),
            channelId = channelId,
            category = category,
            groupKey = sbn.groupKey,
            isGroup = sbn.isGroup,
            title = title,
            bodyText = bodyText,
            postTime = sbn.postTime.takeIf { it > 0 } ?: System.currentTimeMillis()
        )

        repo.runOnDbThread {
            processOnWorker(repo, snapshot)
        }
    }

    private fun processOnWorker(
        repo: com.notiglass.app.data.NotiGlassRepository,
        snap: PostedSnapshot
    ) {
        if (!repo.hasAcceptedDisclosure.value || !repo.isFilterEnabled.value) return

        repo.aiEngine.preloadCache()

        val now = System.currentTimeMillis()
        val contentHash = TextNormalizer.contentFingerprint(snap.pkg, snap.title, snap.bodyText)
        val contentKey = "${snap.pkg}|$contentHash"

        val prevByKey = recentByKey[snap.sbnKey]
        if (prevByKey != null && prevByKey.contentHash == contentHash && (now - prevByKey.timestamp) < FAST_DEDUP_WINDOW_MS) {
            if (prevByKey.wasJunk) dismissActiveIfPresent(snap.sbnKey, snap.pkg, snap.groupKey, snap.isGroup)
            return
        }

        val prevByContent = recentByContent[contentKey]
        if (prevByContent != null && (now - prevByContent.timestamp) < FAST_DEDUP_WINDOW_MS) {
            if (prevByContent.wasJunk) dismissActiveIfPresent(snap.sbnKey, snap.pkg, snap.groupKey, snap.isGroup)
            return
        }

        val usePersian = repo.shouldUsePersianLabels()
        val ruleMatch = RuleEvaluator.evaluate(
            packageName = snap.pkg,
            title = snap.title,
            text = snap.bodyText,
            appPolicies = repo.appPolicies.value,
            rules = repo.filterRules.value
        )

        val decision: NotificationDecision
        val junkScore: Float
        val reason: String

        if (ruleMatch != null) {
            decision = ruleMatch.decision
            junkScore = if (decision == NotificationDecision.CLEANED) 1.0f else 0.0f
            reason = repo.formatRuleMatchReason(ruleMatch, usePersian)
        } else {
            val aiResult = repo.aiEngine.classify(
                packageName = snap.pkg,
                channelId = snap.channelId,
                category = snap.category,
                title = snap.title,
                text = snap.bodyText,
                sensitivityThreshold = repo.sensitivity.value,
                usePersianLabels = usePersian
            )
            decision = if (aiResult.isJunk) NotificationDecision.CLEANED else NotificationDecision.KEPT
            junkScore = aiResult.junkProbability
            reason = aiResult.reason
        }

        val wasJunk = decision == NotificationDecision.CLEANED
        if (wasJunk) {
            dismissActiveIfPresent(snap.sbnKey, snap.pkg, snap.groupKey, snap.isGroup)
        }

        val entry = SeenEntry(
            contentHash = contentHash,
            timestamp = now,
            wasJunk = wasJunk
        )
        recentByKey[snap.sbnKey] = entry
        recentByContent[contentKey] = entry
        if (recentByKey.size > 100) {
            val cutoff = now - FAST_DEDUP_WINDOW_MS
            recentByKey.entries.removeIf { it.value.timestamp < cutoff }
            recentByContent.entries.removeIf { it.value.timestamp < cutoff }
            if (recentByKey.size > 250) {
                recentByKey.clear()
                recentByContent.clear()
            }
        }

        val emptyFallback = if (usePersian) "بدون متن" else "No body text"
        val record = NotificationRecord(
            sbnKey = snap.sbnKey,
            packageName = snap.pkg,
            appName = snap.appName,
            channelId = snap.channelId,
            category = snap.category,
            title = snap.title.ifBlank { snap.appName },
            text = snap.bodyText.ifBlank { emptyFallback },
            timestamp = snap.postTime,
            decision = decision,
            junkScore = junkScore,
            reason = reason
        )

        val appContext = applicationContext
        val (updatedStats, outcome) = repo.recordNotificationOnDbThread(record, contentHash)
        if (outcome != UpsertOutcome.DUPLICATE_IGNORED) {
            val healthSnapshot = ListenerRecovery.buildHealthSnapshot(appContext)
            repo.updateHealthSnapshot(healthSnapshot)
            SummaryNotificationManager.updateCompactLogThrottled(
                context = appContext,
                stats = updatedStats,
                lastCleanedApp = if (wasJunk) snap.appName else null,
                healthState = healthSnapshot.state,
                showCompactLog = repo.showCompactLog.value
            )
        }
    }

    fun dismissActiveIfPresent(
        sbnKey: String,
        pkg: String? = null,
        groupKey: String? = null,
        isGroup: Boolean = false
    ) {
        try {
            cancelNotification(sbnKey)
            if (isGroup && pkg != null && groupKey != null) {
                val active = try {
                    activeNotifications
                } catch (_: Throwable) {
                    null
                }
                if (active != null) {
                    val remaining = active.filter { it.packageName == pkg && it.groupKey == groupKey }
                    if (remaining.size == 1) {
                        val sole = remaining[0]
                        val flags = sole.notification?.flags ?: 0
                        if ((flags and Notification.FLAG_GROUP_SUMMARY) != 0 &&
                            sole.key != sbnKey &&
                            sole.isClearable &&
                            !sole.isOngoing
                        ) {
                            cancelNotification(sole.key)
                        }
                    }
                }
            }
        } catch (_: Throwable) {
        }
    }

    private fun resolveAppName(packageName: String, appInfoExtra: ApplicationInfo?): String {
        appNameCache[packageName]?.let { return it }
        val resolved = try {
            val info = packageManager.getApplicationInfo(packageName, 0)
            packageManager.getApplicationLabel(info).toString()
        } catch (_: PackageManager.NameNotFoundException) {
            if (appInfoExtra != null) {
                try {
                    packageManager.getApplicationLabel(appInfoExtra).toString()
                } catch (_: Throwable) {
                    packageName.substringAfterLast('.')
                }
            } else {
                packageName.substringAfterLast('.')
            }
        }
        if (appNameCache.size > 150) {
            appNameCache.clear()
        }
        appNameCache[packageName] = resolved
        return resolved
    }

    companion object {
        private const val TAG = "NotiGlassService"
        private const val FAST_DEDUP_WINDOW_MS = 60_000L

        @Volatile
        private var instanceRef: WeakReference<NotiGlassListenerService>? = null

        private val _isServiceConnected = MutableStateFlow(false)
        val isServiceConnected: StateFlow<Boolean> = _isServiceConnected.asStateFlow()

        fun getActiveInstance(): NotiGlassListenerService? = instanceRef?.get()

        fun ensureBound(context: Context) {
            if (getActiveInstance() != null && _isServiceConnected.value) return
            if (ListenerRecovery.isNotificationAccessGranted(context)) {
                ListenerRecovery.requestSimpleRebind(context)
            }
        }
    }
}
