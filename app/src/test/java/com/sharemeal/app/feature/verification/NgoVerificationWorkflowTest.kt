package com.sharemeal.app.feature.verification

import com.sharemeal.app.core.common.AppError
import com.sharemeal.app.core.common.AppResult
import com.sharemeal.app.data.admin.MockAdminAuthorizationVerifier
import com.sharemeal.app.data.admin.MockNgoVerificationAdminService
import com.sharemeal.app.data.local.MockDonationStore
import com.sharemeal.app.data.ngo.MockNgoRepository
import com.sharemeal.app.data.request.MockDonationRequestRepository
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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NgoVerificationWorkflowTest {

    private val now = System.currentTimeMillis()
    private val address = Address("1 Test Road", "Bengaluru", "Karnataka", "560001")
    private val verifier = MockAdminAuthorizationVerifier()
    private val adminToken = verifier.registerAdminToken("verification-workflow-admin")

    private fun ngo(status: NgoVerificationStatus = NgoVerificationStatus.NOT_SUBMITTED): User = User(
        id = "ngo-workflow",
        email = "ngo-workflow@test.dev",
        mobile = "9000000001",
        role = UserRole.NGO,
        displayName = "Workflow NGO",
        ngoProfile = NgoProfile(
            ngoName = "Workflow NGO",
            registrationNumber = "REG-WORKFLOW",
            contactPersonName = "Contact",
            address = address,
            operatingArea = "Bengaluru",
            estimatedDistributionCapacity = "100 people",
            verificationDocumentInfo = "",
            verificationStatus = status
        ),
        createdAt = now
    )

    @Test
    fun `submission moves through pending under review and verified states`() = runTest {
        val userRepository = FakeUserRepository(ngo(), verifier)
        val store = MockDonationStore()
        val ngoRepository = MockNgoRepository(
            store,
            MockDonationRequestRepository(store, userRepository),
            userRepository
        )
        val adminService = MockNgoVerificationAdminService(userRepository, verifier)

        val submitted = userRepository.submitNgoVerification(
            userId = "ngo-workflow",
            submission = NgoVerificationSubmission(
                documentInfo = "Registration certificate and authorization letter",
                documents = emptyList()
            )
        )
        assertEquals(
            NgoVerificationStatus.PENDING,
            (submitted as AppResult.Success).data.ngoProfile?.verificationStatus
        )

        val underReview = userRepository.setNgoVerificationStatus(
            adminToken = adminToken,
            userId = "ngo-workflow",
            status = NgoVerificationStatus.UNDER_REVIEW
        )
        assertEquals(
            NgoVerificationStatus.UNDER_REVIEW,
            (underReview as AppResult.Success).data.ngoProfile?.verificationStatus
        )

        val approved = adminService.approve(adminToken, "ngo-workflow")
        assertTrue(approved is AppResult.Success)
        val snapshot = ngoRepository.getVerificationSnapshot("ngo-workflow") as AppResult.Success

        assertEquals(NgoVerificationStatus.VERIFIED, snapshot.data.status)
        assertEquals(AccountStatus.ACTIVE, snapshot.data.accountStatus)
        assertNull(snapshot.data.rejectionReason)
        assertNotNull(snapshot.data.submittedAt)
        assertNotNull(snapshot.data.reviewedAt)
    }

    @Test
    fun `rejection reason is visible and resubmission resets to pending`() = runTest {
        val userRepository = FakeUserRepository(ngo(), verifier)
        val service = MockNgoVerificationAdminService(userRepository, verifier)

        val rejected = service.reject(adminToken, "ngo-workflow", "Document is unreadable")
        val rejectedProfile = (rejected as AppResult.Success).data.ngoProfile!!
        assertEquals(NgoVerificationStatus.REJECTED, rejectedProfile.verificationStatus)
        assertEquals("Document is unreadable", rejectedProfile.verificationRejectionReason)

        val resubmitted = userRepository.submitNgoVerification(
            userId = "ngo-workflow",
            submission = NgoVerificationSubmission(documentInfo = "Clear registration certificate")
        )
        val profile = (resubmitted as AppResult.Success).data.ngoProfile!!
        assertEquals(NgoVerificationStatus.PENDING, profile.verificationStatus)
        assertNull(profile.verificationRejectionReason)
    }

    @Test
    fun `suspension records rejection reason and suspended account status`() = runTest {
        val userRepository = FakeUserRepository(ngo(NgoVerificationStatus.VERIFIED), verifier)
        val store = MockDonationStore()
        val ngoRepository = MockNgoRepository(
            store,
            MockDonationRequestRepository(store, userRepository),
            userRepository
        )
        val service = MockNgoVerificationAdminService(userRepository, verifier)

        val suspended = service.suspend(adminToken, "ngo-workflow", "Fraudulent documents")
        assertTrue(suspended is AppResult.Success)
        val snapshot = ngoRepository.getVerificationSnapshot("ngo-workflow") as AppResult.Success

        assertEquals(NgoVerificationStatus.SUSPENDED, snapshot.data.status)
        assertEquals(AccountStatus.SUSPENDED, snapshot.data.accountStatus)
        assertEquals("Fraudulent documents", snapshot.data.rejectionReason)
    }

    @Test
    fun `NGO cannot change its own verification state without admin authorization`() = runTest {
        val userRepository = FakeUserRepository(ngo(), verifier)
        val snapshotBefore = userRepository.currentUser.value?.ngoProfile?.verificationStatus

        val attempted = userRepository.setNgoVerificationStatus(
            adminToken = null,
            userId = "ngo-workflow",
            status = NgoVerificationStatus.VERIFIED
        )

        assertTrue(attempted is AppResult.Failure)
        assertTrue((attempted as AppResult.Failure).error is AppError.Forbidden)
        assertEquals(snapshotBefore, userRepository.currentUser.value?.ngoProfile?.verificationStatus)
    }

    @Test
    fun `verification snapshot is private to the owning NGO`() = runTest {
        val userRepository = FakeUserRepository(ngo(), verifier)
        val ngoRepository = MockNgoRepository(
            MockDonationStore(),
            MockDonationRequestRepository(MockDonationStore(), userRepository),
            userRepository
        )

        val result = ngoRepository.getVerificationSnapshot("another-ngo")

        assertTrue(result is AppResult.Failure)
        assertTrue((result as AppResult.Failure).error is AppError.Forbidden)
    }
}
