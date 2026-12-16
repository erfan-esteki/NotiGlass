package com.notiglass.app.service

import android.Manifest
import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.util.Log
import androidx.core.content.ContextCompat
import com.notiglass.app.NotiGlassApp
import com.notiglass.app.data.ListenerHealthState
import com.notiglass.app.data.SystemHealthSnapshot

enum class RecoveryAction {
    NONE_PERMISSION_MISSING,
    NONE_HEALTHY,
    REQUEST_REBIND,
    TOGGLE_COMPONENT_AND_REBIND
}

/**
 * Pure, unit-testable state machine + Android recovery utilities for maintaining a
 * truthful, resilient NotificationListenerService lifecycle without always-on FGS or
 * policy-violating permissions.
 */
object ListenerRecovery {

    private const val TAG = "ListenerRecovery"
    const val COMPONENT_TOGGLE_COOLDOWN_MS = 15L * 60L * 1000L
    const val REBIND_FAILURE_THRESHOLD_FOR_TOGGLE = 2

    fun parseEnabledListeners(
        enabledListenersSetting: String?,
        packageName: String,
        serviceClassName: String
    ): Boolean {
        if (enabledListenersSetting.isNullOrBlank()) return false
        val fullName = "$packageName/$serviceClassName"
        val simpleName = serviceClassName.substringAfterLast('.')
        val shortName = "$packageName/.$simpleName"
        val relativeIfUnderPkg = if (serviceClassName.startsWith("$packageName.")) {
            "$packageName/${serviceClassName.removePrefix(packageName)}"
        } else {
            shortName
        }

        return enabledListenersSetting
            .split(':')
            .asSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .any { entry ->
                entry == fullName || entry == shortName || entry == relativeIfUnderPkg
            }
    }

    fun deriveHealthState(
        hasConsent: Boolean,
        hasNotificationAccess: Boolean,
        isServiceConnected: Boolean,
        isFilterEnabled: Boolean,
        isBackgroundRestricted: Boolean
    ): ListenerHealthState {
        return when {
            !hasConsent || !hasNotificationAccess -> ListenerHealthState.PERMISSION_MISSING
            !isServiceConnected -> ListenerHealthState.DISCONNECTED
            !isFilterEnabled -> ListenerHealthState.PAUSED_BY_USER
            isBackgroundRestricted -> ListenerHealthState.BATTERY_RESTRICTED
            else -> ListenerHealthState.ACTIVE
        }
    }

    fun decideRecoveryAction(
        hasConsent: Boolean,
        hasNotificationAccess: Boolean,
        isServiceConnected: Boolean,
        consecutiveFailedRebinds: Int,
        lastComponentToggleAt: Long,
        nowMillis: Long
    ): RecoveryAction {
        if (!hasConsent || !hasNotificationAccess) {
            return RecoveryAction.NONE_PERMISSION_MISSING
        }
        if (isServiceConnected) {
            return RecoveryAction.NONE_HEALTHY
        }
        val cooldownElapsed = (nowMillis - lastComponentToggleAt) >= COMPONENT_TOGGLE_COOLDOWN_MS
        return if (consecutiveFailedRebinds >= REBIND_FAILURE_THRESHOLD_FOR_TOGGLE && cooldownElapsed) {
            RecoveryAction.TOGGLE_COMPONENT_AND_REBIND
        } else {
            RecoveryAction.REQUEST_REBIND
        }
    }

    fun listenerComponent(context: Context): ComponentName =
        ComponentName(context.applicationContext, NotiGlassListenerService::class.java)

    fun isNotificationAccessGranted(context: Context): Boolean {
        val appCtx = context.applicationContext
        val component = listenerComponent(appCtx)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            try {
                val nm = appCtx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                if (nm != null && nm.isNotificationListenerAccessGranted(component)) {
                    return true
                }
            } catch (t: Throwable) {
                Log.w(TAG, "NotificationManager.isNotificationListenerAccessGranted failed, falling back", t)
            }
        }
        val rawSetting = try {
            Settings.Secure.getString(appCtx.contentResolver, "enabled_notification_listeners")
        } catch (_: Throwable) {
            null
        }
        return parseEnabledListeners(
            enabledListenersSetting = rawSetting,
            packageName = appCtx.packageName,
            serviceClassName = NotiGlassListenerService::class.java.name
        )
    }

    fun isBackgroundRestricted(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return false
        return try {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            am?.isBackgroundRestricted == true
        } catch (_: Throwable) {
            false
        }
    }

    fun isIgnoringBatteryOptimizations(context: Context): Boolean {
        return try {
            val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
            pm?.isIgnoringBatteryOptimizations(context.packageName) == true
        } catch (_: Throwable) {
            true
        }
    }

    fun isPostNotificationsGranted(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun readLastExitReasonSummary(context: Context): String {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return "UNAVAILABLE_PRE_API30"
        return try {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
                ?: return "NONE"
            val reasons = am.getHistoricalProcessExitReasons(context.packageName, 0, 1)
            val info = reasons.firstOrNull() ?: return "NONE"
            val reasonCode: Int = info.reason
            when (reasonCode) {
                ApplicationExitInfo.REASON_EXIT_SELF -> "EXIT_SELF"
                ApplicationExitInfo.REASON_SIGNALED -> "SIGNALED"
                ApplicationExitInfo.REASON_LOW_MEMORY -> "LOW_MEMORY"
                ApplicationExitInfo.REASON_CRASH -> "CRASH"
                ApplicationExitInfo.REASON_CRASH_NATIVE -> "CRASH_NATIVE"
                ApplicationExitInfo.REASON_ANR -> "ANR"
                ApplicationExitInfo.REASON_INITIALIZATION_FAILURE -> "INIT_FAILURE"
                ApplicationExitInfo.REASON_PERMISSION_CHANGE -> "PERMISSION_CHANGE"
                ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE -> "EXCESSIVE_RESOURCE"
                ApplicationExitInfo.REASON_USER_REQUESTED -> "USER_REQUESTED"
                ApplicationExitInfo.REASON_USER_STOPPED -> "USER_STOPPED"
                ApplicationExitInfo.REASON_DEPENDENCY_DIED -> "DEPENDENCY_DIED"
                ApplicationExitInfo.REASON_OTHER -> "SYSTEM_OTHER"
                14 -> "APP_FREEZER"
                15 -> "PACKAGE_STATE_CHANGE"
                16 -> "PACKAGE_UPDATED"
                else -> "CODE_$reasonCode"
            }
        } catch (_: Throwable) {
            "NONE"
        }
    }

    fun ensureListenerComponentEnabled(context: Context) {
        try {
            val component = listenerComponent(context)
            val pm = context.packageManager
            if (pm.getComponentEnabledSetting(component) == PackageManager.COMPONENT_ENABLED_STATE_DISABLED) {
                pm.setComponentEnabledSetting(
                    component,
                    PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                    PackageManager.DONT_KILL_APP
                )
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Failed ensuring listener component enabled", t)
        }
    }

    fun buildHealthSnapshot(context: Context): SystemHealthSnapshot {
        val appCtx = context.applicationContext
        val repo = (appCtx as? NotiGlassApp)?.repository
        val hasConsent = repo?.hasAcceptedDisclosure?.value ?: false
        val isFilterEnabled = repo?.isFilterEnabled?.value ?: true
        val hasAccess = isNotificationAccessGranted(appCtx)
        val isConnected = NotiGlassListenerService.isServiceConnected.value &&
            NotiGlassListenerService.getActiveInstance() != null
        val bgRestricted = isBackgroundRestricted(appCtx)
        val ignoringOpt = isIgnoringBatteryOptimizations(appCtx)
        val postGranted = isPostNotificationsGranted(appCtx)
        val now = System.currentTimeMillis()

        val state = deriveHealthState(
            hasConsent = hasConsent,
            hasNotificationAccess = hasAccess,
            isServiceConnected = isConnected,
            isFilterEnabled = isFilterEnabled,
            isBackgroundRestricted = bgRestricted
        )

        return SystemHealthSnapshot(
            state = state,
            hasConsent = hasConsent,
            hasNotificationAccess = hasAccess,
            isServiceConnected = isConnected,
            isFilterEnabled = isFilterEnabled,
            isBackgroundRestricted = bgRestricted,
            isIgnoringBatteryOptimizations = ignoringOpt,
            isPostNotificationsGranted = postGranted,
            lastConnectedAt = repo?.getLastConnectedAt() ?: 0L,
            lastDisconnectedAt = repo?.getLastDisconnectedAt() ?: 0L,
            lastProcessedAt = repo?.getLastProcessedAt() ?: 0L,
            consecutiveFailedRebinds = repo?.getConsecutiveFailedRebinds() ?: 0,
            lastExitReasonSummary = readLastExitReasonSummary(appCtx),
            checkedAt = now
        )
    }

    fun executeHealthCheckAndRecover(context: Context, triggerSource: String): SystemHealthSnapshot {
        val appCtx = context.applicationContext
        ensureListenerComponentEnabled(appCtx)
        val repo = (appCtx as? NotiGlassApp)?.repository
        val snapshot = buildHealthSnapshot(appCtx)
        val now = snapshot.checkedAt

        if (repo != null) {
            val action = decideRecoveryAction(
                hasConsent = snapshot.hasConsent,
                hasNotificationAccess = snapshot.hasNotificationAccess,
                isServiceConnected = snapshot.isServiceConnected,
                consecutiveFailedRebinds = repo.getConsecutiveFailedRebinds(),
                lastComponentToggleAt = repo.getLastComponentToggleAt(),
                nowMillis = now
            )

            when (action) {
                RecoveryAction.NONE_PERMISSION_MISSING -> {
                    repo.recordDiagnosticSync("HEALTH_CHECK", "${triggerSource}_PERM_MISSING", now)
                }
                RecoveryAction.NONE_HEALTHY -> {
                    if (triggerSource == "MANUAL" || triggerSource == "BOOT_COMPLETED" || triggerSource == "PACKAGE_REPLACED") {
                        repo.recordDiagnosticSync("HEALTH_CHECK", "${triggerSource}_ACTIVE", now)
                    }
                }
                RecoveryAction.REQUEST_REBIND -> {
                    requestSimpleRebind(appCtx)
                    repo.recordRebindAttempt(toggledComponent = false, now = now)
                    repo.recordDiagnosticSync("RECOVERY_REBIND", "${triggerSource}_EXIT_${snapshot.lastExitReasonSummary}", now)
                }
                RecoveryAction.TOGGLE_COMPONENT_AND_REBIND -> {
                    toggleComponentAndRebind(appCtx)
                    repo.recordRebindAttempt(toggledComponent = true, now = now)
                    repo.recordDiagnosticSync("RECOVERY_TOGGLE_REBIND", "${triggerSource}_EXIT_${snapshot.lastExitReasonSummary}", now)
                }
            }

            val updatedSnapshot = buildHealthSnapshot(appCtx)
            repo.updateHealthSnapshot(updatedSnapshot)

            SummaryNotificationManager.updateCompactLog(
                context = appCtx,
                stats = repo.stats.value,
                healthState = updatedSnapshot.state,
                showCompactLog = repo.showCompactLog.value
            )
            return updatedSnapshot
        }

        return snapshot
    }

    fun requestSimpleRebind(context: Context) {
        val component = listenerComponent(context)
        ensureListenerComponentEnabled(context)
        try {
            NotificationListenerService.requestRebind(component)
        } catch (t: Throwable) {
            Log.w(TAG, "requestRebind failed", t)
        }
    }

    fun toggleComponentAndRebind(context: Context) {
        val component = listenerComponent(context)
        val pm = context.packageManager
        try {
            pm.setComponentEnabledSetting(
                component,
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                PackageManager.DONT_KILL_APP
            )
            pm.setComponentEnabledSetting(
                component,
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                PackageManager.DONT_KILL_APP
            )
            NotificationListenerService.requestRebind(component)
        } catch (t: Throwable) {
            Log.w(TAG, "toggleComponentAndRebind failed", t)
            requestSimpleRebind(context)
        }
    }
}
