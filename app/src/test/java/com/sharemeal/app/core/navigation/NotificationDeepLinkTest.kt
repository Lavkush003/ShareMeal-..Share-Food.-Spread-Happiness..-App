package com.sharemeal.app.core.navigation

import com.sharemeal.app.domain.model.AppNotification
import com.sharemeal.app.domain.model.AppNotificationType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NotificationDeepLinkTest {

    private fun notification(
        type: AppNotificationType,
        requestId: String? = null,
        donationId: String? = null
    ) = AppNotification(
        id = "notification-1",
        recipientId = "user-1",
        type = type,
        title = "Title",
        body = "Body",
        requestId = requestId,
        donationId = donationId,
        createdAt = 0L
    )

    @Test
    fun `uri includes type and identifiers`() {
        val uri = NotificationDeepLink.uriStringFor(
            notification(AppNotificationType.REQUEST_APPROVED, requestId = "req-1")
        )
        assertEquals(
            "${NotificationDeepLink.BASE_URI}?type=REQUEST_APPROVED&requestId=req-1",
            uri
        )
    }

    @Test
    fun `request notification deep links to request details`() {
        val uri = NotificationDeepLink.uriStringFor(
            notification(AppNotificationType.NEW_REQUEST, requestId = "req-42")
        )
        assertEquals("request/req-42", NotificationDeepLink.routeFromUriString(uri))
    }

    @Test
    fun `pickup notification deep links to pickup details`() {
        val uri = NotificationDeepLink.uriStringFor(
            notification(AppNotificationType.PICKUP_REMINDER, requestId = "req-7")
        )
        assertEquals("pickup/detail/req-7", NotificationDeepLink.routeFromUriString(uri))
    }

    @Test
    fun `verification and report deep links target their screens`() {
        val profileUri = NotificationDeepLink.uriStringFor(
            notification(AppNotificationType.NGO_VERIFICATION_UPDATE)
        )
        val safetyUri = NotificationDeepLink.uriStringFor(
            notification(AppNotificationType.SAFETY_ALERT)
        )
        val reportUri = NotificationDeepLink.uriStringFor(
            notification(AppNotificationType.SAFETY_REPORT_UPDATE)
        )
        assertEquals(Routes.NGO_VERIFICATION, NotificationDeepLink.routeFromUriString(profileUri))
        assertEquals(Routes.NOTIFICATIONS, NotificationDeepLink.routeFromUriString(safetyUri))
        assertEquals(Routes.SAFETY_REPORTS, NotificationDeepLink.routeFromUriString(reportUri))
    }

    @Test
    fun `unknown or malformed deep links are ignored`() {
        assertNull(NotificationDeepLink.routeFromUriString(null))
        assertNull(NotificationDeepLink.routeFromUriString("https://example.com/notification"))
        assertEquals(
            Routes.NOTIFICATIONS,
            NotificationDeepLink.routeFromUriString("${NotificationDeepLink.BASE_URI}?type=UNKNOWN")
        )
    }
}
