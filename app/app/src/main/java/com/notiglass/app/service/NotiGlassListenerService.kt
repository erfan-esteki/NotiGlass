package com.notiglass.app.service

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.notiglass.app.NotiGlassApp
import com.notiglass.app.data.NotificationDecision
import com.notiglass.app.data.NotificationRecord
import java.lang.ref.WeakReference
import java.util.concurrent.ConcurrentHashMap

/**
 * سرویس پس‌زمینه پایدار اندروید با کش جلوگیری از ثبت تکراری نوتیفیکیشن‌ها (Deduplication)
 * و اجرای غیرمسدودکننده روی ترد پس‌زمینه.
 */
class NotiGlassListenerService : NotificationListenerService() {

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

    // جلوگیری از ثبت تکراری آپدیت‌های سریع همان نوتیفیکیشن در بازه ۱۰ ثانیه‌ای
    private val recentFingerprints = ConcurrentHashMap<String, Pair<Int, Long>>()

    override fun onListenerConnected() {
        super.onListenerConnected()
        instanceRef = WeakReference(this)
        val repo = (application as NotiGlassApp).repository
        SummaryNotificationManager.updateCompactLog(
            context = this,
            stats = repo.stats.value,
            isFilterActive = repo.isFilterEnabled.value,
            showCompactLog = repo.showCompactLog.value
        )
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        instanceRef = null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            requestRebind(ComponentName(this, NotiGlassListenerService::class.java))
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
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
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty().trim()
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString().orEmpty().trim()
        val normalText = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty().trim()
        val subText = extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString().orEmpty().trim()

        val bodyText = when {
            bigText.isNotBlank() -> bigText
            normalText.isNotBlank() -> normalText
            else -> subText
        }

        if (title.isBlank() && bodyText.isBlank()) return

        // فیلتر آپدیت‌های تکراری سریع برای همان کلید نوتیفیکیشن
        val now = System.currentTimeMillis()
        val contentHash = (title + "|" + bodyText).hashCode()
        val prev = recentFingerprints[sbn.key]
        if (prev != null && prev.first == contentHash && (now - prev.second) < DEDUP_WINDOW_MS) {
            return
        }
        recentFingerprints[sbn.key] = contentHash to now
        if (recentFingerprints.size > 120) {
            recentFingerprints.entries.removeIf { now - it.value.second > DEDUP_WINDOW_MS }
        }

        val repo = (application as NotiGlassApp).repository
        if (!repo.isFilterEnabled.value) return

        val channelId = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            notification.channelId.orEmpty()
        } else {
            ""
        }

        val appName = resolveAppName(pkg)

        val result = repo.aiEngine.classify(
            packageName = pkg,
            channelId = channelId,
            category = category,
            title = title,
            text = bodyText,
            sensitivityThreshold = repo.sensitivity.value
        )

        val decision = if (result.isJunk) {
            try {
                cancelNotification(sbn.key)
            } catch (_: Exception) {
            }
            NotificationDecision.CLEANED
        } else {
            NotificationDecision.KEPT
        }

        val record = NotificationRecord(
            sbnKey = sbn.key,
            packageName = pkg,
            appName = appName,
            channelId = channelId,
            category = category,
            title = title.ifBlank { appName },
            text = bodyText.ifBlank { "بدون متن" },
            timestamp = sbn.postTime.takeIf { it > 0 } ?: now,
            decision = decision,
            junkScore = result.junkProbability,
            reason = result.reason
        )

        repo.recordNotificationAsync(record) { updatedStats ->
            SummaryNotificationManager.updateCompactLog(
                context = this,
                stats = updatedStats,
                lastCleanedApp = if (decision == NotificationDecision.CLEANED) appName else null,
                isFilterActive = repo.isFilterEnabled.value,
                showCompactLog = repo.showCompactLog.value
            )
        }
    }

    fun dismissActiveIfPresent(sbnKey: String) {
        try {
            cancelNotification(sbnKey)
        } catch (_: Exception) {
        }
    }

    private fun resolveAppName(packageName: String): String {
        return try {
            val info = packageManager.getApplicationInfo(packageName, 0)
            packageManager.getApplicationLabel(info).toString()
        } catch (_: PackageManager.NameNotFoundException) {
            packageName.substringAfterLast('.')
        }
    }

    companion object {
        private const val DEDUP_WINDOW_MS = 10_000L
        private var instanceRef: WeakReference<NotiGlassListenerService>? = null

        fun getActiveInstance(): NotiGlassListenerService? = instanceRef?.get()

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
