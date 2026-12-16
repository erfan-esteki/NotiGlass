package com.notiglass.app

import android.app.Application
import com.notiglass.app.data.NotiGlassRepository
import com.notiglass.app.service.ListenerHealthJobService
import com.notiglass.app.service.SummaryNotificationManager

class NotiGlassApp : Application() {

    lateinit var repository: NotiGlassRepository
        private set

    override fun onCreate() {
        super.onCreate()
        repository = NotiGlassRepository(this)
        // Non-critical startup steps must never crash the process.
        runCatching { SummaryNotificationManager.ensureChannel(this) }
        runCatching { ListenerHealthJobService.schedulePeriodicIfNeeded(this) }
    }
}
