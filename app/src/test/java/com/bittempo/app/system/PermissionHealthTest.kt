package com.bittempo.app.system

import android.app.Notification
import android.app.NotificationManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PermissionHealthTest {
    private val android11 = PermissionHealth(
        notificationsEnabled = true,
        ringingChannel = RingingChannelStatus.HIGH_IMPORTANCE,
        exactAlarmAccess = null,
        fullScreenAccess = null,
        backgroundRestricted = false,
        ignoringBatteryOptimizations = false,
    )

    @Test
    fun noSeparatePermissionOnAndroid11IsNotADenial() {
        assertTrue(android11.canScheduleExactAlarms)
        assertTrue(android11.allowsLockScreenFallback)
        assertNull(android11.alarmWarning)
    }

    @Test
    fun disabledOrQuietChannelMattersEvenWithAppNotificationsEnabled() {
        val blocked = RingingChannelStatus.from(NotificationManager.IMPORTANCE_NONE, null)
        val quiet = RingingChannelStatus.from(NotificationManager.IMPORTANCE_DEFAULT, Notification.VISIBILITY_PUBLIC)
        val hidden = RingingChannelStatus.from(NotificationManager.IMPORTANCE_HIGH, Notification.VISIBILITY_SECRET)
        assertEquals(RingingChannelStatus.BLOCKED, blocked)
        assertEquals(RingingChannelStatus.LOW_IMPORTANCE, quiet)
        assertEquals(RingingChannelStatus.HIDDEN_ON_LOCK_SCREEN, hidden)
        for (channel in listOf(blocked, quiet, hidden)) {
            val health = android11.copy(ringingChannel = channel)
            assertNotNull(health.alarmWarning)
            assertFalse(health.allowsLockScreenFallback)
        }
    }

    @Test
    fun unknownChannelDoesNotClaimDenialOrAuthorizeExtraLaunch() {
        assertEquals(RingingChannelStatus.UNKNOWN, RingingChannelStatus.from(null, null))
        val unknown = android11.copy(ringingChannel = RingingChannelStatus.UNKNOWN)
        assertNull(unknown.alarmWarning)
        assertFalse(unknown.allowsLockScreenFallback)
    }

    @Test
    fun notificationAndFullscreenRestrictionsDoNotPreventScheduling() {
        val current = android11.copy(exactAlarmAccess = true, fullScreenAccess = true)
        for (health in listOf(current.copy(notificationsEnabled = false), current.copy(fullScreenAccess = false))) {
            assertTrue(health.canScheduleExactAlarms)
            assertNotNull(health.alarmWarning)
            assertFalse(health.allowsLockScreenFallback)
        }
        assertNull(current.alarmWarning)
        assertTrue(current.allowsLockScreenFallback)
    }

    @Test
    fun exactAlarmWarningHasPriorityAndClearsOnGrant() {
        val denied = android11.copy(exactAlarmAccess = false)
        assertFalse(denied.canScheduleExactAlarms)
        assertNotNull(denied.alarmWarning)
        assertEquals(denied.alarmWarning, denied.copy(notificationsEnabled = false).alarmWarning)
        assertNull(denied.copy(exactAlarmAccess = true).alarmWarning)
    }

    @Test
    fun normalBatteryOptimizationIsNotABackgroundBan() {
        assertNull(android11.alarmWarning)
        assertNotNull(android11.copy(backgroundRestricted = true).alarmWarning)
    }

    @Test
    fun missingOverlayPermissionDoesNotFabricateWarningOnAndroid11() {
        assertNull(android11.copy(canDrawOverlays = false).alarmWarning)
        assertNull(android11.copy(canDrawOverlays = true).alarmWarning)
        assertTrue(android11.copy(canDrawOverlays = false).allowsLockScreenFallback)
    }
}
