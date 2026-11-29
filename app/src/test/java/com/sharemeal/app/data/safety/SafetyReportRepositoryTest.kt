package com.sharemeal.app.data.safety

import com.sharemeal.app.core.common.AppError
import com.sharemeal.app.core.common.AppResult
import com.sharemeal.app.data.admin.MockAdminAuthorizationVerifier
import com.sharemeal.app.data.admin.MockSafetyReportAdminService
import com.sharemeal.app.data.local.MockDonationStore
import com.sharemeal.app.domain.model.AccountStatus
import com.sharemeal.app.domain.model.Address
import com.sharemeal.app.domain.model.DonationStatus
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

class SafetyReportRepositoryTest {

    private val now = System.currentTimeMillis()
    private val address = Address("1 Test Road", "Bengaluru", "Karnataka", "560001")
    private val verifier = MockAdminAuthorizationVerifier()

    private fun ngo(): User = User(
        id = "ngo-1",
        email = "ngo@test.dev",
        mobile = "9000000001",
        role = UserRole.NGO,
        displayName = "Test NGO",
        ngoProfile = NgoProfile(
            ngoName = "Test NGO",
            registrationNumber = "REG-1",
            contactPersonName = "Contact",
            address = address,
            operatingArea = "Bengaluru",
            estimatedDistributionCapacity = "100 people",
            verificationDocumentInfo = "mock",
            verificationStatus = NgoVerificationStatus.VERIFIED,
            accountStatus = AccountStatus.ACTIVE
        ),
        createdAt = now
    )

    @Test
    fun `report submission records audit and places unsafe donation on hold`() = runTest {
        val store = MockDonationStore()
        val repository = MockSafetyReportRepository(store, FakeUserRepository(ngo()), verifier)

        val result = repository.submitReport(
            reporterId = "ngo-1",
            reason = SafetyReportReason.UNSAFE_FOOD,
            description = "Food smelled spoiled",
            donationId = "sample_don_3"
        )

        assertTrue(result is AppResult.Success)
        val report = (result as AppResult.Success).data
        assertEquals(SafetyReportStatus.OPEN, report.status)
        assertEquals(1, report.auditHistory.size)
        assertEquals("REPORTER", report.auditHistory.first().actorRole)
        assertEquals(DonationStatus.SAFETY_HOLD, store.getDonation("sample_don_3")!!.status)
    }

    @Test
    fun `users can only submit and view their own reports`() = runTest {
        val userRepository = FakeUserRepository(ngo())
        val repository = MockSafetyReportRepository(MockDonationStore(), userRepository, verifier)
        val submitResult = repository.submitReport(
            reporterId = "ngo-1",
            reason = SafetyReportReason.MISSED_COLLECTION,
            description = "Donor did not arrive"
        )
        val reportId = (submitResult as AppResult.Success).data.id

        val forbiddenSubmit = repository.submitReport(
            reporterId = "other-ngo",
            reason = SafetyReportReason.MISSED_COLLECTION,
            description = "Spoofed report"
        )
        userRepository.setUser(ngo().copy(id = "other-ngo"))
        val forbiddenRead = repository.getReport(reportId)
        val otherUserReports = repository.getMyReports("other-ngo")
        userRepository.setUser(ngo())
        repository.submitReport(
            reporterId = "ngo-1",
            reason = SafetyReportReason.FALSE_DONATION,
            description = "Listing looks fake"
        )
        val ownReports = repository.getMyReports("ngo-1")

        assertTrue(forbiddenSubmit is AppResult.Failure)
        assertTrue((forbiddenSubmit as AppResult.Failure).error is AppError.Forbidden)
        assertTrue(forbiddenRead is AppResult.Failure)
        assertTrue((forbiddenRead as AppResult.Failure).error is AppError.Forbidden)
        assertTrue(otherUserReports is AppResult.Success)
        assertEquals(0, (otherUserReports as AppResult.Success).data.size)
        assertEquals(2, (ownReports as AppResult.Success).data.size)
    }

    @Test
    fun `admin review requires authorization and appends audit history`() = runTest {
        val repository = MockSafetyReportRepository(MockDonationStore(), FakeUserRepository(ngo()), verifier)
        val service = MockSafetyReportAdminService(repository)
        val submitResult = repository.submitReport(
            reporterId = "ngo-1",
            reason = SafetyReportReason.DAMAGED_PACKAGING,
            description = "Torn seal"
        )
        val reportId = (submitResult as AppResult.Success).data.id

        val adminToken = verifier.registerAdminToken("safety-admin-token")
        val nonAdminToken = verifier.registerNonAdminToken("safety-reporter-token")
        val unauthorized = service.resolve(null, reportId, "Looks fine")
        val nonAdmin = service.resolve(nonAdminToken, reportId, "Looks fine")
        val authorized = service.resolve(adminToken, reportId, "Verified with donor")
        val updated = repository.getReport(reportId) as AppResult.Success

        assertTrue(unauthorized is AppResult.Failure)
        assertTrue((unauthorized as AppResult.Failure).error is AppError.Forbidden)
        assertTrue(nonAdmin is AppResult.Failure)
        assertTrue((nonAdmin as AppResult.Failure).error is AppError.Forbidden)
        assertTrue(authorized is AppResult.Success)
        assertEquals(SafetyReportStatus.RESOLVED, updated.data.status)
        assertEquals(2, updated.data.auditHistory.size)
        assertEquals("ADMIN", updated.data.auditHistory.last().actorRole)
        assertEquals("Verified with donor", updated.data.auditHistory.last().note)
    }
}
