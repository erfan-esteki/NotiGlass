package com.notiglass.app.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import com.notiglass.app.MainActivity
import com.notiglass.app.R
import com.notiglass.app.data.DailySummaryStats

/**
 * مدیریت تک‌نوتیفیکیشن لاگ کامپکت بالای گوشی با تراتل تجمیعی (Trailing-Edge Throttle)
 * و هماهنگی کامل با Foreground Service.
 */
object SummaryNotificationManager {

    const val CHANNEL_ID = "notiglass_compact_summary"
    const val NOTIFICATION_ID = 7071
    const val EXTRA_OPEN_TAB = "open_tab"
    const val TAB_CLEANED = 1

    private const val MIN_UPDATE_INTERVAL_MS = 1200L
    private val mainHandler = Handler(Looper.getMainLooper())
    private val throttleLock = Any()
    private var updateScheduled = false
    private var lastPostAt = 0L
    private var pendingStats: DailySummaryStats? = null
    private var pendingLastApp: String? = null
    private var pendingActive = true
    private var pendingShow = true

    fun updateCompactLogThrottled(
        context: Context,
        stats: DailySummaryStats,
        lastCleanedApp: String? = null,
        isFilterActive: Boolean = true,
        showCompactLog: Boolean = true
    ) {
        val appContext = context.applicationContext
        synchronized(throttleLock) {
            pendingStats = stats
            if (lastCleanedApp != null) pendingLastApp = lastCleanedApp
            pendingActive = isFilterActive
            pendingShow = showCompactLog
            if (updateScheduled) return
            updateScheduled = true
            val wait = (MIN_UPDATE_INTERVAL_MS - (SystemClock.elapsedRealtime() - lastPostAt)).coerceAtLeast(0L)
            mainHandler.postDelayed({ flushPending(appContext) }, wait)
        }
    }

    private class Pending(
        val stats: DailySummaryStats,
        val lastApp: String?,
        val active: Boolean,
        val show: Boolean
    )

    private fun flushPending(context: Context) {
        val pending: Pending? = synchronized(throttleLock) {
            updateScheduled = false
            val st = pendingStats
            if (st == null) {
                null
            } else {
                val p = Pending(st, pendingLastApp, pendingActive, pendingShow)
                pendingLastApp = null
                lastPostAt = SystemClock.elapsedRealtime()
                p
            }
        }
        if (pending != null) {
            updateCompactLog(context, pending.stats, pending.lastApp, pending.active, pending.show)
        }
    }

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channel = NotificationChannel(
                CHANNEL_ID,
                "گزارش کامپکت NotiGlass",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "نمایش تعداد نوتیفیکیشن‌های تبلیغاتی پاک‌شده در نوار وضعیت"
                setShowBadge(false)
                enableLights(false)
                enableVibration(false)
            }
            manager.createNotificationChannel(channel)
        }
    }

    fun buildCompactNotification(
        context: Context,
        stats: DailySummaryStats,
        lastCleanedApp: String? = null,
        isFilterActive: Boolean = true
    ): Notification {
        ensureChannel(context)

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_TAB, TAB_CLEANED)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            100,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = when {
            !isFilterActive -> "NotiGlass متوقف است"
            stats.cleanedTodayCount == 0 -> "NotiGlass فعال است • نوار نوتیفیکیشن تمیز است"
            else -> "${toPersianDigits(stats.cleanedTodayCount)} نوتیفیکیشن اضافی از ${toPersianDigits(stats.cleanedTodayAppCount)} اپ پاک شد"
        }

        val content = when {
            !isFilterActive -> "برای فعال‌سازی مجدد فیلتر هوشمند لمس کنید"
            stats.cleanedTodayCount == 0 -> "هوش مصنوعی داخلی در پس‌زمینه آماده بررسی نوتیفیکیشن‌هاست"
            lastCleanedApp != null -> "آخرین مورد از $lastCleanedApp • برای مشاهده گزارش و آموزش AI لمس کنید"
            else -> "برای مشاهده گزارش کامل و بررسی موارد پاک‌شده لمس کنید"
        }

        return NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notiglass_status)
            .setContentTitle(title)
            .setContentText(content)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setContentIntent(pendingIntent)
            .build()
    }

    fun updateCompactLog(
        context: Context,
        stats: DailySummaryStats,
        lastCleanedApp: String? = null,
        isFilterActive: Boolean = true,
        showCompactLog: Boolean = true
    ) {
        val activeService = NotiGlassListenerService.getActiveInstance()
        if (activeService != null) {
            activeService.syncForegroundNotification(
                stats = stats,
                lastCleanedApp = lastCleanedApp,
                isFilterActive = isFilterActive,
                showCompactLog = showCompactLog
            )
            return
        }

        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (!showCompactLog) {
            manager.cancel(NOTIFICATION_ID)
            return
        }

        val notification = buildCompactNotification(context, stats, lastCleanedApp, isFilterActive)
        try {
            manager.notify(NOTIFICATION_ID, notification)
        } catch (_: SecurityException) {
        }
    }

    fun toPersianDigits(number: Int): String {
        val persian = charArrayOf('۰', '۱', '۲', '۳', '۴', '۵', '۶', '۷', '۸', '۹')
        return number.toString().map { ch ->
            if (ch in '0'..'9') persian[ch - '0'] else ch
        }.joinToString("")
    }
}

