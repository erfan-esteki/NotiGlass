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

/**
 * سرویس پس‌زمینه پایدار اندروید که بدون نیاز به باز بودن برنامه،
 * تمام نوتیفیکیشن‌های ورودی را لحظه‌ای تحلیل می‌کند و موارد تبلیغاتی/آشغال را پاک می‌کند.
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

        // هرگز نوتیفیکیشن‌های خود NotiGlass یا سیستم حیاتی را دستکاری نکن
        if (pkg == packageName || pkg in ignoredPackages) return

        val notification = sbn.notification ?: return
        val flags = notification.flags

        // نوتیفیکیشن‌های در حال اجرا (پخش موزیک، تماس، دانلود) یا خلاصه گروه را نادیده بگیر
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
            // پاک کردن هوشمند نوتیفیکیشن آشغال از نوار بالای گوشی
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
            timestamp = sbn.postTime.takeIf { it > 0 } ?: System.currentTimeMillis(),
            decision = decision,
            junkScore = result.junkProbability,
            reason = result.reason
        )

        repo.recordNotification(record)

        SummaryNotificationManager.updateCompactLog(
            context = this,
            stats = repo.stats.value,
            lastCleanedApp = if (decision == NotificationDecision.CLEANED) appName else null,
            isFilterActive = repo.isFilterEnabled.value,
            showCompactLog = repo.showCompactLog.value
        )
    }

    /**
     * اگر کاربر روی یک نوتیفیکیشن نگه‌داشته‌شده بزند «آشغاله»، در صورت زنده بودن از نوار بالا پاک می‌شود.
     */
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
