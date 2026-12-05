package com.notiglass.app.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.notiglass.app.NotiGlassApp

/**
 * پس از ری‌استارت گوشی یا آپدیت برنامه، اتصال سرویس پس‌زمینه را به شکل خودکار برقرار می‌کند.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action == Intent.ACTION_BOOT_COMPLETED || action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            NotiGlassListenerService.ensureBound(context)
            val app = context.applicationContext as? NotiGlassApp ?: return
            val pendingResult = goAsync()
            app.repository.refreshAllAsync { loadedStats ->
                try {
                    SummaryNotificationManager.updateCompactLog(
                        context = context,
                        stats = loadedStats,
                        isFilterActive = app.repository.isFilterEnabled.value,
                        showCompactLog = app.repository.showCompactLog.value
                    )
                } finally {
                    pendingResult.finish()
                }
            }
        }
    }
}

