package com.sharemeal.app.data.safety

import com.sharemeal.app.core.common.AppResult
import com.sharemeal.app.data.admin.MockAdminAuthorizationVerifier
import com.sharemeal.app.data.admin.MockSafetyReportAdminService
import com.sharemeal.app.data.local.MockDonationStore
import com.sharemeal.app.domain.model.AccountStatus
import com.sharemeal.app.domain.model.Address
import com.sharemeal.app.domain.model.NgoProfile
import com.sharemeal.app.domain.model.NgoVerificationStatus
import com.sharemeal.app.domain.model.SafetyReportReason
import com.sharemeal.app.domain.model.SafetyReportStatus
import com.sharemeal.app.domain.model.User
import com.sharemeal.app.domain.model.UserRole
import com.sharemeal.app.testutil.FakeUserRepository
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ComplaintReportingTest {

    private val address = Address("1 Test Road", "Bengaluru", "Karnataka", "560001")

    private fun ngo(): User = User(
        id = "complaint-ngo",
        email = "complaint@test.dev",
        mobile = "9000000001",
        role = UserRole.NGO,
        displayName = "Complaint NGO",
        ngoProfile = NgoProfile(
            ngoName = "Complaint NGO",
            registrationNumber = "REG-COMPLAINT",
            contactPersonName = "Contact",
            address = address,
            operatingArea = "Bengaluru",
            estimatedDistributionCapacity = "100 people",
            verificationDocumentInfo = "mock",
            verificationStatus = NgoVerificationStatus.VERIFIED,
            accountStatus = AccountStatus.ACTIVE
        ),
        createdAt = System.currentTimeMillis()
    )

    @Test
    fun `all complaint reasons can be submitted with audit entries`() = runTest {
        val repository = MockSafetyReportRepository(
            MockDonationStore(),
            FakeUserRepository(ngo()),
            MockAdminAuthorizationVerifier()
        )

        SafetyReportReason.entries.forEachIndexed { index, reason ->
            val result = repository.submitReport(
                reporterId = "complaint-ngo",
                reason = reason,
                description = "Complaint $index for $reason",
                donationId = if (reason == SafetyReportReason.FAKE_NGO_ACCOUNT) null else "don-$index",
                ngoId = if (reason == SafetyReportReason.FAKE_NGO_ACCOUNT) "fake-ngo-$index" else null
            )

            assertTrue(result is AppResult.Success)
            val report = (result as AppResult.Success).data
            assertEquals(reason, report.reason)
            assertEquals(SafetyReportStatus.OPEN, report.status)
            assertEquals("REPORTER", report.auditHistory.single().actorRole)
        }

        val mine = repository.getMyReports("complaint-ngo") as AppResult.Success
        assertEquals(SafetyReportReason.entries.size, mine.data.size)
    }

    @Test
    fun `complaint status history is maintained through admin review`() = runTest {
        val verifier = MockAdminAuthorizationVerifier()
        val token = verifier.registerAdminToken("complaint-admin")
        val repository = MockSafetyReportRepository(
            MockDonationStore(),
            FakeUserRepository(ngo()),
            verifier
        )
        val adminService = MockSafetyReportAdminService(repository)

        val submitted = repository.submitReport(
            reporterId = "complaint-ngo",
            reason = SafetyReportReason.UNSAFE_FOOD,
            description = "Food was spoiled",
            donationId = "don-complaint"
        ) as AppResult.Success
        val reportId = submitted.data.id

        assertTrue(adminService.markUnderReview(token, reportId, "Checking with donor") is AppResult.Success)
        assertTrue(adminService.resolve(token, reportId, "Confirmed unsafe") is AppResult.Success)
        val resolved = repository.getReport(reportId) as AppResult.Success

        assertEquals(SafetyReportStatus.RESOLVED, resolved.data.status)
        assertEquals(3, resolved.data.auditHistory.size)
        assertEquals(SafetyReportStatus.UNDER_REVIEW, resolved.data.auditHistory[1].status)
        assertEquals("ADMIN", resolved.data.auditHistory[2].actorRole)
        assertEquals("Confirmed unsafe", resolved.data.auditHistory[2].note)

        val dismissed = adminService.dismiss(token, reportId, "Duplicate report")
        assertEquals(
            SafetyReportStatus.DISMISSED,
            (dismissed as AppResult.Success).data.status
        )
        assertEquals(4, repository.getReport(reportId).getOrNull()?.auditHistory?.size)
    }

    @Test
    fun `blank complaint description is rejected before any report is created`() = runTest {
        val repository = MockSafetyReportRepository(
            MockDonationStore(),
            FakeUserRepository(ngo()),
            MockAdminAuthorizationVerifier()
        )

        val result = repository.submitReport(
            reporterId = "complaint-ngo",
            reason = SafetyReportReason.MISSED_COLLECTION,
            description = "   ",
            donationId = "don-complaint"
        )

        assertTrue(result is AppResult.Failure)
        assertTrue((repository.getMyReports("complaint-ngo") as AppResult.Success).data.isEmpty())
    }
}
