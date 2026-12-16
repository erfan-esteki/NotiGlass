package com.notiglass.app.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import com.notiglass.app.MainActivity
import com.notiglass.app.NotiGlassApp
import com.notiglass.app.R
import com.notiglass.app.data.AppLanguage
import com.notiglass.app.data.DailySummaryStats
import com.notiglass.app.data.ListenerHealthState
import java.util.Locale

/**
 * Manages the optional, quiet compact status summary notification with trailing-edge throttling,
 * bilingual localization, and truthful status reflection of ListenerHealthState.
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
    private var pendingHealthState: ListenerHealthState = ListenerHealthState.ACTIVE
    private var pendingShow = true

    fun updateCompactLogThrottled(
        context: Context,
        stats: DailySummaryStats,
        lastCleanedApp: String? = null,
        healthState: ListenerHealthState = ListenerHealthState.ACTIVE,
        showCompactLog: Boolean = true
    ) {
        val appContext = context.applicationContext
        synchronized(throttleLock) {
            pendingStats = stats
            if (lastCleanedApp != null) pendingLastApp = lastCleanedApp
            pendingHealthState = healthState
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
        val healthState: ListenerHealthState,
        val show: Boolean
    )

    private fun flushPending(context: Context) {
        val pending: Pending? = synchronized(throttleLock) {
            updateScheduled = false
            val st = pendingStats
            if (st == null) {
                null
            } else {
                val p = Pending(st, pendingLastApp, pendingHealthState, pendingShow)
                pendingLastApp = null
                lastPostAt = SystemClock.elapsedRealtime()
                p
            }
        }
        if (pending != null) {
            updateCompactLog(
                context = context,
                stats = pending.stats,
                lastCleanedApp = pending.lastApp,
                healthState = pending.healthState,
                showCompactLog = pending.show
            )
        }
    }

    private fun localizedContext(context: Context): Context {
        val app = context.applicationContext as? NotiGlassApp ?: return context
        val lang = app.repository.appLanguage.value
        val targetLocale = when (lang) {
            AppLanguage.EN -> Locale.ENGLISH
            AppLanguage.FA -> Locale.forLanguageTag("fa")
            AppLanguage.SYSTEM -> return context
        }
        val config = Configuration(context.resources.configuration)
        config.setLocale(targetLocale)
        return context.createConfigurationContext(config)
    }

    fun ensureChannel(context: Context) {
        val lCtx = localizedContext(context)
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            CHANNEL_ID,
            lCtx.getString(R.string.channel_compact_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = lCtx.getString(R.string.channel_compact_desc)
            setShowBadge(false)
            enableLights(false)
            enableVibration(false)
        }
        manager.createNotificationChannel(channel)
    }

    fun buildCompactNotification(
        context: Context,
        stats: DailySummaryStats,
        lastCleanedApp: String? = null,
        healthState: ListenerHealthState = ListenerHealthState.ACTIVE
    ): Notification {
        ensureChannel(context)
        val lCtx = localizedContext(context)
        val isPersian = lCtx.resources.configuration.locales[0].language.equals("fa", ignoreCase = true)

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

        val countStr = formatDigits(stats.cleanedTodayCount, isPersian)
        val appCountStr = formatDigits(stats.cleanedTodayAppCount, isPersian)

        val title = when (healthState) {
            ListenerHealthState.PERMISSION_MISSING -> lCtx.getString(R.string.notif_status_perm_missing_title)
            ListenerHealthState.DISCONNECTED -> lCtx.getString(R.string.notif_status_disconnected_title)
            ListenerHealthState.PAUSED_BY_USER -> lCtx.getString(R.string.notif_status_paused_title)
            ListenerHealthState.BATTERY_RESTRICTED -> lCtx.getString(R.string.notif_status_battery_title)
            ListenerHealthState.ACTIVE -> {
                if (stats.cleanedTodayCount == 0) {
                    lCtx.getString(R.string.notif_status_active_clean_title)
                } else {
                    lCtx.getString(R.string.notif_status_active_count_title, countStr, appCountStr)
                }
            }
        }

        val content = when (healthState) {
            ListenerHealthState.PERMISSION_MISSING -> lCtx.getString(R.string.notif_status_perm_missing_body)
            ListenerHealthState.DISCONNECTED -> lCtx.getString(R.string.notif_status_disconnected_body)
            ListenerHealthState.PAUSED_BY_USER -> lCtx.getString(R.string.notif_status_paused_body)
            ListenerHealthState.BATTERY_RESTRICTED -> lCtx.getString(R.string.notif_status_battery_body)
            ListenerHealthState.ACTIVE -> when {
                stats.cleanedTodayCount == 0 -> lCtx.getString(R.string.notif_status_active_clean_body)
                lastCleanedApp != null -> lCtx.getString(R.string.notif_status_active_last_app_body, lastCleanedApp)
                else -> lCtx.getString(R.string.notif_status_active_default_body)
            }
        }

        return NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notiglass_status)
            .setContentTitle(title)
            .setContentText(content)
            .setOngoing(false)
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
        healthState: ListenerHealthState = ListenerHealthState.ACTIVE,
        showCompactLog: Boolean = true
    ) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (!showCompactLog) {
            manager.cancel(NOTIFICATION_ID)
            return
        }
        if (!ListenerRecovery.isPostNotificationsGranted(context)) {
            return
        }

        val notification = buildCompactNotification(context, stats, lastCleanedApp, healthState)
        try {
            manager.notify(NOTIFICATION_ID, notification)
        } catch (_: SecurityException) {
        }
    }

    fun formatDigits(number: Int, usePersian: Boolean): String {
        val raw = number.toString()
        if (!usePersian) return raw
        val persian = charArrayOf('۰', '۱', '۲', '۳', '۴', '۵', '۶', '۷', '۸', '۹')
        return raw.map { ch ->
            if (ch in '0'..'9') persian[ch - '0'] else ch
        }.joinToString("")
    }

    fun toPersianDigits(number: Int): String = formatDigits(number, usePersian = true)
}
