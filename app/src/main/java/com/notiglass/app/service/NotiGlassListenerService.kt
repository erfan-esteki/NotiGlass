package com.notiglass.app.service

import android.app.Notification
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import com.notiglass.app.NotiGlassApp
import com.notiglass.app.ai.TextNormalizer
import com.notiglass.app.data.DailySummaryStats
import com.notiglass.app.data.NotiGlassRepository
import com.notiglass.app.data.NotificationDecision
import com.notiglass.app.data.NotificationRecord
import com.notiglass.app.data.UpsertOutcome
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.lang.ref.WeakReference
import java.util.concurrent.ConcurrentHashMap

/**
 * سرویس پس‌زمینه پایدار اندروید با Foreground Service واقعی، حذف تکرار دوشاخصی در RAM،
 * محافظت سراسری در برابر خطا، استخراج کامل متن نوتیفیکیشن و کش نام اپلیکیشن‌ها.
 */
class NotiGlassListenerService : NotificationListenerService() {

    private data class SeenEntry(
        val contentHash: String,
        val timestamp: Long,
        val wasJunk: Boolean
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
        Notification.CATEGORY_NAVIGATION,
        Notification.CATEGORY_TRANSPORT,
        Notification.CATEGORY_PROGRESS,
        "stopwatch",
        Notification.CATEGORY_SYSTEM
    )

    private val recentByKey = ConcurrentHashMap<String, SeenEntry>()
    private val recentByContent = ConcurrentHashMap<String, SeenEntry>()
    private val appNameCache = ConcurrentHashMap<String, String>()

    @Volatile
    private var isInForeground = false

    override fun onListenerConnected() {
        super.onListenerConnected()
        instanceRef = WeakReference(this)
        _isServiceConnected.value = true

        val repo = (application as NotiGlassApp).repository
        repo.refreshAllAsync { loadedStats ->
            syncForegroundNotification(
                stats = loadedStats,
                lastCleanedApp = null,
                isFilterActive = repo.isFilterEnabled.value,
                showCompactLog = repo.showCompactLog.value
            )
        }
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        instanceRef = null
        _isServiceConnected.value = false
        isInForeground = false
        requestServiceRebind(this)
    }

    override fun onDestroy() {
        instanceRef = null
        _isServiceConnected.value = false
        isInForeground = false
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

        if (sbn.isOngoing ||
            (flags and Notification.FLAG_ONGOING_EVENT) != 0 ||
            (flags and Notification.FLAG_FOREGROUND_SERVICE) != 0 ||
            (flags and Notification.FLAG_GROUP_SUMMARY) != 0
        ) {
            return
        }

        val category = notification.category ?: ""
        if (category in criticalCategories) return

        val extras = notification.extras ?: return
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
        if (!repo.isFilterEnabled.value) return

        val now = System.currentTimeMillis()
        val contentHash = TextNormalizer.contentFingerprint(pkg, title, bodyText)
        val contentKey = "$pkg|$contentHash"

        // لایه اول حذف تکرار: کش سریع ۶۰ ثانیه‌ای در RAM (در صورت آشغال بودن، دوباره پاک می‌کند)
        val prevByKey = recentByKey[sbn.key]
        if (prevByKey != null && prevByKey.contentHash == contentHash && (now - prevByKey.timestamp) < FAST_DEDUP_WINDOW_MS) {
            if (prevByKey.wasJunk) dismissActiveIfPresent(sbn.key)
            return
        }

        val prevByContent = recentByContent[contentKey]
        if (prevByContent != null && (now - prevByContent.timestamp) < FAST_DEDUP_WINDOW_MS) {
            if (prevByContent.wasJunk) dismissActiveIfPresent(sbn.key)
            return
        }

        val channelId = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            notification.channelId.orEmpty()
        } else {
            ""
        }
        val sbnKey = sbn.key
        val postTime = sbn.postTime.takeIf { it > 0 } ?: now
        val appName = resolveAppName(pkg)

        if (repo.aiEngine.isCacheReady()) {
            classifyAndPersist(
                repo = repo,
                sbnKey = sbnKey,
                pkg = pkg,
                appName = appName,
                channelId = channelId,
                category = category,
                title = title,
                bodyText = bodyText,
                contentHash = contentHash,
                contentKey = contentKey,
                postTime = postTime
            )
        } else {
            repo.runOnDbThread {
                repo.aiEngine.preloadCache()
                classifyAndPersist(
                    repo = repo,
                    sbnKey = sbnKey,
                    pkg = pkg,
                    appName = appName,
                    channelId = channelId,
                    category = category,
                    title = title,
                    bodyText = bodyText,
                    contentHash = contentHash,
                    contentKey = contentKey,
                    postTime = postTime
                )
            }
        }
    }

    private fun classifyAndPersist(
        repo: NotiGlassRepository,
        sbnKey: String,
        pkg: String,
        appName: String,
        channelId: String,
        category: String,
        title: String,
        bodyText: String,
        contentHash: String,
        contentKey: String,
        postTime: Long
    ) {
        val result = repo.aiEngine.classify(
            packageName = pkg,
            channelId = channelId,
            category = category,
            title = title,
            text = bodyText,
            sensitivityThreshold = repo.sensitivity.value
        )

        val decision = if (result.isJunk) {
            dismissActiveIfPresent(sbnKey)
            NotificationDecision.CLEANED
        } else {
            NotificationDecision.KEPT
        }

        val entry = SeenEntry(
            contentHash = contentHash,
            timestamp = System.currentTimeMillis(),
            wasJunk = result.isJunk
        )
        recentByKey[sbnKey] = entry
        recentByContent[contentKey] = entry
        if (recentByKey.size > 100) {
            val cutoff = entry.timestamp - FAST_DEDUP_WINDOW_MS
            recentByKey.entries.removeIf { it.value.timestamp < cutoff }
            recentByContent.entries.removeIf { it.value.timestamp < cutoff }
            if (recentByKey.size > 250) {
                recentByKey.clear()
                recentByContent.clear()
            }
        }

        val record = NotificationRecord(
            sbnKey = sbnKey,
            packageName = pkg,
            appName = appName,
            channelId = channelId,
            category = category,
            title = title.ifBlank { appName },
            text = bodyText.ifBlank { "بدون متن" },
            timestamp = postTime,
            decision = decision,
            junkScore = result.junkProbability,
            reason = result.reason
        )

        val appContext = applicationContext
        repo.recordNotificationAsync(record, contentHash) { updatedStats, outcome ->
            if (outcome != UpsertOutcome.DUPLICATE_IGNORED) {
                SummaryNotificationManager.updateCompactLogThrottled(
                    context = appContext,
                    stats = updatedStats,
                    lastCleanedApp = if (decision == NotificationDecision.CLEANED) appName else null,
                    isFilterActive = repo.isFilterEnabled.value,
                    showCompactLog = repo.showCompactLog.value
                )
            }
        }
    }

    fun syncForegroundNotification(
        stats: DailySummaryStats,
        lastCleanedApp: String? = null,
        isFilterActive: Boolean,
        showCompactLog: Boolean
    ) {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (!showCompactLog) {
            if (isInForeground) {
                try {
                    stopForeground(STOP_FOREGROUND_REMOVE)
                } catch (_: Exception) {
                }
                isInForeground = false
            }
            manager.cancel(SummaryNotificationManager.NOTIFICATION_ID)
            return
        }

        val notification = SummaryNotificationManager.buildCompactNotification(
            context = this,
            stats = stats,
            lastCleanedApp = lastCleanedApp,
            isFilterActive = isFilterActive
        )

        if (!isInForeground) {
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    startForeground(
                        SummaryNotificationManager.NOTIFICATION_ID,
                        notification,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                    )
                } else {
                    startForeground(SummaryNotificationManager.NOTIFICATION_ID, notification)
                }
                isInForeground = true
                return
            } catch (_: Exception) {
            }
        }

        try {
            manager.notify(SummaryNotificationManager.NOTIFICATION_ID, notification)
        } catch (_: SecurityException) {
        }
    }

    fun dismissActiveIfPresent(sbnKey: String) {
        try {
            cancelNotification(sbnKey)
        } catch (_: Exception) {
        }
    }

    private fun resolveAppName(packageName: String): String {
        appNameCache[packageName]?.let { return it }
        val resolved = try {
            val info = packageManager.getApplicationInfo(packageName, 0)
            packageManager.getApplicationLabel(info).toString()
        } catch (_: PackageManager.NameNotFoundException) {
            packageName.substringAfterLast('.')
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
        private var instanceRef: WeakReference<NotiGlassListenerService>? = null

        private val _isServiceConnected = MutableStateFlow(false)
        val isServiceConnected: StateFlow<Boolean> = _isServiceConnected.asStateFlow()

        fun getActiveInstance(): NotiGlassListenerService? = instanceRef?.get()

        fun ensureBound(context: Context) {
            if (getActiveInstance() != null) return
            requestServiceRebind(context)
        }

        fun requestServiceRebind(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N &&
                isNotificationAccessGranted(context)
            ) {
                try {
                    requestRebind(ComponentName(context, NotiGlassListenerService::class.java))
                } catch (t: Throwable) {
                    Log.w(TAG, "requestRebind failed", t)
                }
            }
        }

        fun isNotificationAccessGranted(context: Context): Boolean {
            val enabledListeners = Settings.Secure.getString(
                context.contentResolver,
                "enabled_notification_listeners"
            ) ?: return false
            val componentName = ComponentName(context, NotiGlassListenerService::class.java).flattenToString()
            return enabledListeners.contains(componentName)
        }
    }
}

