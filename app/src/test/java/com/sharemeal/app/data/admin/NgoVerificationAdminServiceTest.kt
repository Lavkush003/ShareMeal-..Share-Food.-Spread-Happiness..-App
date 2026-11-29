package com.sharemeal.app.data.admin

import com.sharemeal.app.core.common.AppError
import com.sharemeal.app.core.common.AppResult
import com.sharemeal.app.data.admin.MockNgoVerificationAdminService
import com.sharemeal.app.domain.admin.AdminAccessToken
import com.sharemeal.app.domain.model.AccountStatus
import com.sharemeal.app.domain.model.Address
import com.sharemeal.app.domain.model.NgoProfile
import com.sharemeal.app.domain.model.NgoVerificationStatus
import com.sharemeal.app.domain.model.NgoVerificationSubmission
import com.sharemeal.app.domain.model.User
import com.sharemeal.app.domain.model.UserRole
import com.sharemeal.app.testutil.FakeUserRepository
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NgoVerificationAdminServiceTest {

    private val now = System.currentTimeMillis()
    private val address = Address("1 Test Road", "Bengaluru", "Karnataka", "560001")
    private val verifier = MockAdminAuthorizationVerifier()
    private val adminToken: AdminAccessToken = verifier.registerAdminToken("admin-token")
    private val donorToken: AdminAccessToken = verifier.registerNonAdminToken("donor-token")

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
            verificationDocumentInfo = "old document",
            verificationStatus = NgoVerificationStatus.REJECTED,
            verificationRejectionReason = "Unclear document",
            accountStatus = AccountStatus.ACTIVE
        ),
        createdAt = now
    )

    @Test
    fun `resubmission clears rejection and returns to pending`() = runTest {
        val repository = FakeUserRepository(ngo())
        val result = repository.submitNgoVerification(
            userId = "ngo-1",
            submission = NgoVerificationSubmission(
                documentInfo = "new registration certificate",
                documents = emptyList()
            )
        )

        assertTrue(result is AppResult.Success)
        val profile = (result as AppResult.Success).data.ngoProfile!!
        assertEquals(NgoVerificationStatus.PENDING, profile.verificationStatus)
        assertEquals("new registration certificate", profile.verificationDocumentInfo)
        assertEquals(null, profile.verificationRejectionReason)
        assertTrue(profile.verificationDocuments.isEmpty())
    }

    @Test
    fun `non admin cannot approve NGO verification`() = runTest {
        val repository = FakeUserRepository(ngo(), verifier)
        val service = MockNgoVerificationAdminService(repository, verifier)

        val missingToken = service.approve(adminToken = null, ngoId = "ngo-1")
        val nonAdminToken = service.approve(adminToken = donorToken, ngoId = "ngo-1")

        assertTrue(missingToken is AppResult.Failure)
        assertTrue((missingToken as AppResult.Failure).error is AppError.Forbidden)
        assertTrue(nonAdminToken is AppResult.Failure)
        assertTrue((nonAdminToken as AppResult.Failure).error is AppError.Forbidden)
        assertEquals(
            NgoVerificationStatus.REJECTED,
            repository.currentUser.value?.ngoProfile?.verificationStatus
        )
    }

    @Test
    fun `admin can approve NGO verification`() = runTest {
        val repository = FakeUserRepository(ngo(), verifier)
        val service = MockNgoVerificationAdminService(repository, verifier)

        val result = service.approve(adminToken, "ngo-1")

        assertTrue(result is AppResult.Success)
        val profile = (result as AppResult.Success).data.ngoProfile!!
        assertEquals(NgoVerificationStatus.VERIFIED, profile.verificationStatus)
        assertEquals(null, profile.verificationRejectionReason)
        assertEquals(AccountStatus.ACTIVE, profile.accountStatus)
        assertTrue(profile.verificationReviewedAt != null)
    }

    @Test
    fun `rejection requires a reason and records it`() = runTest {
        val repository = FakeUserRepository(ngo(), verifier)
        val service = MockNgoVerificationAdminService(repository, verifier)

        val blankResult = service.reject(adminToken, "ngo-1", "   ")
        val result = service.reject(adminToken, "ngo-1", "Document is unreadable")

        assertTrue(blankResult is AppResult.Failure)
        assertTrue((blankResult as AppResult.Failure).error is AppError.Validation)
        assertTrue(result is AppResult.Success)
        val profile = (result as AppResult.Success).data.ngoProfile!!
        assertEquals(NgoVerificationStatus.REJECTED, profile.verificationStatus)
        assertEquals("Document is unreadable", profile.verificationRejectionReason)
    }

    @Test
    fun `suspension blocks account access`() = runTest {
        val repository = FakeUserRepository(ngo(), verifier)
        val service = MockNgoVerificationAdminService(repository, verifier)

        val result = service.suspend(adminToken, "ngo-1", "Fraudulent documents")

        assertTrue(result is AppResult.Success)
        val profile = (result as AppResult.Success).data.ngoProfile!!
        assertEquals(NgoVerificationStatus.SUSPENDED, profile.verificationStatus)
        assertEquals(AccountStatus.SUSPENDED, profile.accountStatus)
        assertEquals("Fraudulent documents", profile.verificationRejectionReason)
    }

    @Test
    fun `direct status mutation without admin token is rejected`() = runTest {
        val repository = FakeUserRepository(ngo(), verifier)

        val result = repository.setNgoVerificationStatus(
            adminToken = null,
            userId = "ngo-1",
            status = NgoVerificationStatus.VERIFIED
        )

        assertTrue(result is AppResult.Failure)
        assertTrue((result as AppResult.Failure).error is AppError.Forbidden)
    }
}
