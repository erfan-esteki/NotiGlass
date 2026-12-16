package com.notiglass.app.service

import com.notiglass.app.data.ListenerHealthState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ListenerRecoveryTest {

    private val pkg = "com.notiglass.app"
    private val serviceCls = "com.notiglass.app.service.NotiGlassListenerService"

    @Test
    fun parseEnabledListenersMatchesFullAndShortComponentNamesWithoutSubstringSpoof() {
        assertTrue(
            ListenerRecovery.parseEnabledListeners(
                enabledListenersSetting = "com.other/.Listener:$pkg/$serviceCls",
                packageName = pkg,
                serviceClassName = serviceCls
            )
        )
        assertTrue(
            ListenerRecovery.parseEnabledListeners(
                enabledListenersSetting = "$pkg/.service.NotiGlassListenerService",
                packageName = pkg,
                serviceClassName = serviceCls
            )
        )
        assertTrue(
            ListenerRecovery.parseEnabledListeners(
                enabledListenersSetting = "$pkg/.NotiGlassListenerService",
                packageName = pkg,
                serviceClassName = serviceCls
            )
        )

        // Substring spoof / wrong class / empty must fail
        assertFalse(
            ListenerRecovery.parseEnabledListeners(
                enabledListenersSetting = "com.notiglass.app.evil/$serviceCls",
                packageName = pkg,
                serviceClassName = serviceCls
            )
        )
        assertFalse(ListenerRecovery.parseEnabledListeners(null, pkg, serviceCls))
        assertFalse(ListenerRecovery.parseEnabledListeners("   ", pkg, serviceCls))
    }

    @Test
    fun deriveHealthStateNeverReportsActiveWhenPermissionOrBindingIsMissing() {
        assertEquals(
            ListenerHealthState.PERMISSION_MISSING,
            ListenerRecovery.deriveHealthState(
                hasConsent = false,
                hasNotificationAccess = true,
                isServiceConnected = true,
                isFilterEnabled = true,
                isBackgroundRestricted = false
            )
        )
        assertEquals(
            ListenerHealthState.PERMISSION_MISSING,
            ListenerRecovery.deriveHealthState(
                hasConsent = true,
                hasNotificationAccess = false,
                isServiceConnected = false,
                isFilterEnabled = true,
                isBackgroundRestricted = false
            )
        )
        assertEquals(
            ListenerHealthState.DISCONNECTED,
            ListenerRecovery.deriveHealthState(
                hasConsent = true,
                hasNotificationAccess = true,
                isServiceConnected = false,
                isFilterEnabled = true,
                isBackgroundRestricted = false
            )
        )
        assertEquals(
            ListenerHealthState.PAUSED_BY_USER,
            ListenerRecovery.deriveHealthState(
                hasConsent = true,
                hasNotificationAccess = true,
                isServiceConnected = true,
                isFilterEnabled = false,
                isBackgroundRestricted = false
            )
        )
        assertEquals(
            ListenerHealthState.BATTERY_RESTRICTED,
            ListenerRecovery.deriveHealthState(
                hasConsent = true,
                hasNotificationAccess = true,
                isServiceConnected = true,
                isFilterEnabled = true,
                isBackgroundRestricted = true
            )
        )
        assertEquals(
            ListenerHealthState.ACTIVE,
            ListenerRecovery.deriveHealthState(
                hasConsent = true,
                hasNotificationAccess = true,
                isServiceConnected = true,
                isFilterEnabled = true,
                isBackgroundRestricted = false
            )
        )
    }

    @Test
    fun decideRecoveryActionEscalatesToToggleWithCooldownProtection() {
        val now = 2_000_000L

        assertEquals(
            RecoveryAction.NONE_PERMISSION_MISSING,
            ListenerRecovery.decideRecoveryAction(
                hasConsent = true,
                hasNotificationAccess = false,
                isServiceConnected = false,
                consecutiveFailedRebinds = 5,
                lastComponentToggleAt = 0L,
                nowMillis = now
            )
        )

        assertEquals(
            RecoveryAction.NONE_HEALTHY,
            ListenerRecovery.decideRecoveryAction(
                hasConsent = true,
                hasNotificationAccess = true,
                isServiceConnected = true,
                consecutiveFailedRebinds = 0,
                lastComponentToggleAt = 0L,
                nowMillis = now
            )
        )

        assertEquals(
            RecoveryAction.REQUEST_REBIND,
            ListenerRecovery.decideRecoveryAction(
                hasConsent = true,
                hasNotificationAccess = true,
                isServiceConnected = false,
                consecutiveFailedRebinds = 1,
                lastComponentToggleAt = 0L,
                nowMillis = now
            )
        )

        assertEquals(
            RecoveryAction.TOGGLE_COMPONENT_AND_REBIND,
            ListenerRecovery.decideRecoveryAction(
                hasConsent = true,
                hasNotificationAccess = true,
                isServiceConnected = false,
                consecutiveFailedRebinds = 2,
                lastComponentToggleAt = 0L,
                nowMillis = now
            )
        )

        // Inside 15-minute cooldown, do not repeatedly toggle component
        assertEquals(
            RecoveryAction.REQUEST_REBIND,
            ListenerRecovery.decideRecoveryAction(
                hasConsent = true,
                hasNotificationAccess = true,
                isServiceConnected = false,
                consecutiveFailedRebinds = 3,
                lastComponentToggleAt = now - 60_000L,
                nowMillis = now
            )
        )
    }
}
