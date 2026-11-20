package com.notiglass.app.service

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.service.notification.NotificationListenerService
import com.notiglass.app.NotiGlassApp

/**
 * پس از ری‌استارت گوشی یا آپدیت برنامه، اتصال سرویس پس‌زمینه را به شکل خودکار برقرار می‌کند.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action == Intent.ACTION_BOOT_COMPLETED || action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N &&
                NotiGlassListenerService.isNotificationAccessGranted(context)
            ) {
                NotificationListenerService.requestRebind(
                    ComponentName(context, NotiGlassListenerService::class.java)
                )
            }
            val app = context.applicationContext as? NotiGlassApp ?: return
            SummaryNotificationManager.updateCompactLog(
                context = context,
                stats = app.repository.stats.value,
                isFilterActive = app.repository.isFilterEnabled.value,
                showCompactLog = app.repository.showCompactLog.value
            )
        }
    }
}
