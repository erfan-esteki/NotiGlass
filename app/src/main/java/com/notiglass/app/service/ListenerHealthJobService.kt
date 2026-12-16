package com.notiglass.app.service

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.util.Log
import com.notiglass.app.NotiGlassApp

/**
 * Lightweight, Play-policy-compliant JobService performing periodic (15 min) and delayed
 * NotificationListenerService health verification and automatic rebind recovery.
 */
class ListenerHealthJobService : JobService() {

    override fun onStartJob(params: JobParameters?): Boolean {
        val jobId = params?.jobId ?: JOB_ID_PERIODIC
        val source = if (jobId == JOB_ID_REBIND) "JOB_DELAYED_REBIND" else "JOB_PERIODIC"
        val app = applicationContext as? NotiGlassApp

        if (app != null) {
            app.repository.runOnDbThread {
                try {
                    ListenerRecovery.executeHealthCheckAndRecover(applicationContext, source)
                } finally {
                    jobFinished(params, false)
                }
            }
            return true
        }

        Thread {
            try {
                ListenerRecovery.executeHealthCheckAndRecover(applicationContext, source)
            } finally {
                jobFinished(params, false)
            }
        }.start()
        return true
    }

    override fun onStopJob(params: JobParameters?): Boolean {
        return false
    }

    companion object {
        private const val TAG = "NotiGlassHealthJob"
        const val JOB_ID_PERIODIC = 7101
        const val JOB_ID_REBIND = 7102
        private const val PERIODIC_INTERVAL_MS = 15L * 60L * 1000L

        fun schedulePeriodicIfNeeded(context: Context) {
            val appCtx = context.applicationContext
            val scheduler = appCtx.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler ?: return
            if (scheduler.getPendingJob(JOB_ID_PERIODIC) != null) return

            val job = JobInfo.Builder(
                JOB_ID_PERIODIC,
                ComponentName(appCtx, ListenerHealthJobService::class.java)
            )
                .setPeriodic(PERIODIC_INTERVAL_MS)
                .setPersisted(true)
                .build()

            try {
                scheduler.schedule(job)
            } catch (t: Throwable) {
                Log.w(TAG, "Failed to schedule periodic health job", t)
            }
        }

        fun scheduleDelayedRebind(context: Context, delayMs: Long = 3_000L) {
            val appCtx = context.applicationContext
            val scheduler = appCtx.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler ?: return
            val safeDelay = delayMs.coerceAtLeast(1_000L)
            val job = JobInfo.Builder(
                JOB_ID_REBIND,
                ComponentName(appCtx, ListenerHealthJobService::class.java)
            )
                .setMinimumLatency(safeDelay)
                .setOverrideDeadline(safeDelay + 10_000L)
                .build()

            try {
                scheduler.schedule(job)
            } catch (t: Throwable) {
                Log.w(TAG, "Failed to schedule delayed rebind job", t)
            }
        }
    }
}
