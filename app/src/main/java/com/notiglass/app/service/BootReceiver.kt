package com.notiglass.app.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.notiglass.app.NotiGlassApp

/**
 * Restores periodic health checks and requests listener rebind after device reboot or app update.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action == Intent.ACTION_BOOT_COMPLETED || action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            val appCtx = context.applicationContext
            val trigger = if (action == Intent.ACTION_BOOT_COMPLETED) "BOOT_COMPLETED" else "PACKAGE_REPLACED"

            ListenerHealthJobService.schedulePeriodicIfNeeded(appCtx)
            ListenerHealthJobService.scheduleDelayedRebind(appCtx, 4_000L)

            val pendingResult = goAsync()
            val app = appCtx as? NotiGlassApp
            if (app != null) {
                app.repository.runOnDbThread {
                    try {
                        ListenerRecovery.executeHealthCheckAndRecover(appCtx, trigger)
                    } finally {
                        pendingResult.finish()
                    }
                }
            } else {
                Thread {
                    try {
                        ListenerRecovery.executeHealthCheckAndRecover(appCtx, trigger)
                    } finally {
                        pendingResult.finish()
                    }
                }.start()
            }
        }
    }
}
