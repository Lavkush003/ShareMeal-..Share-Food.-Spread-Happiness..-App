package com.sharemeal.app.domain.notification

import com.sharemeal.app.domain.model.AppNotificationType
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationPreferencesTest {

    @Test
    fun `all categories are enabled by default`() {
        val preferences = NotificationPreferences()
        AppNotificationType.entries.forEach { type ->
            assertTrue(preferences.isEnabled(type))
        }
    }

    @Test
    fun `category update is immutable and scoped to its group`() {
        val original = NotificationPreferences()
        val updated = original.withCategory(AppNotificationType.PICKUP_REMINDER, enabled = false)

        assertFalse(updated.isEnabled(AppNotificationType.PICKUP_REMINDER))
        assertTrue(original.isEnabled(AppNotificationType.PICKUP_REMINDER))
        assertTrue(updated.isEnabled(AppNotificationType.PICKUP_SCHEDULED))
    }

    @Test
    fun `related exception events share the pickup scheduled switch`() {
        val updated = NotificationPreferences()
            .withCategory(AppNotificationType.PICKUP_EXCEPTION, enabled = false)

        assertFalse(updated.isEnabled(AppNotificationType.PICKUP_EXCEPTION))
        assertFalse(updated.isEnabled(AppNotificationType.PICKUP_DONOR_READY))
    }

    @Test
    fun `master switch can disable local alerts without changing categories`() {
        val updated = NotificationPreferences(localNotificationsEnabled = false)
        assertFalse(updated.localNotificationsEnabled)
        assertTrue(updated.isEnabled(AppNotificationType.SAFETY_ALERT))
    }
}
