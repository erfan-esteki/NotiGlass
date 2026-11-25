package com.notiglass.app.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.notiglass.app.MainActivity
import com.notiglass.app.R
import com.notiglass.app.data.DailySummaryStats

/**
 * مدیریت تک‌نوتیفیکیشن لاگ کامپکت بالای گوشی.
 * به کاربر نشان می‌دهد چند نوتیفیکیشن اضافی از چند اپ پاک شده و با لمس آن مستقیماً گزارش باز می‌شود.
 */
object SummaryNotificationManager {

    const val CHANNEL_ID = "notiglass_compact_summary"
    const val NOTIFICATION_ID = 7071
    const val EXTRA_OPEN_TAB = "open_tab"
    const val TAB_CLEANED = 1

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

    fun updateCompactLog(
        context: Context,
        stats: DailySummaryStats,
        lastCleanedApp: String? = null,
        isFilterActive: Boolean = true,
        showCompactLog: Boolean = true
    ) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (!showCompactLog) {
            manager.cancel(NOTIFICATION_ID)
            return
        }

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

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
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

        try {
            manager.notify(NOTIFICATION_ID, notification)
        } catch (_: SecurityException) {
            // اگر مجوز POST_NOTIFICATIONS در اندروید 13+ هنوز داده نشده باشد
        }
    }

    fun toPersianDigits(number: Int): String {
        val persian = charArrayOf('۰', '۱', '۲', '۳', '۴', '۵', '۶', '۷', '۸', '۹')
        return number.toString().map { ch ->
            if (ch in '0'..'9') persian[ch - '0'] else ch
        }.joinToString("")
    }
}
