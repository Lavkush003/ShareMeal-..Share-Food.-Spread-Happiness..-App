package com.sharemeal.app.data.local

import com.sharemeal.app.core.common.AppError
import com.sharemeal.app.domain.model.Address
import com.sharemeal.app.domain.model.DonationDraft
import com.sharemeal.app.domain.model.DonationQuantityUnit
import com.sharemeal.app.domain.model.DonationStatus
import com.sharemeal.app.domain.model.FoodCategory
import com.sharemeal.app.domain.model.FoodClassification
import com.sharemeal.app.domain.model.NgoProfile
import com.sharemeal.app.domain.model.NgoVerificationStatus
import com.sharemeal.app.domain.model.User
import com.sharemeal.app.domain.model.UserRole
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MockDonationStoreSafetyTest {

    private val now = System.currentTimeMillis()
    private val address = Address("1 Test Road", "Bengaluru", "Karnataka", "560001")

    private fun verifiedNgo(suspended: Boolean = false): User = User(
        id = "ngo-safety-test",
        email = "ngo-safety@test.dev",
        mobile = "9000000001",
        role = UserRole.NGO,
        displayName = "Verified NGO",
        ngoProfile = NgoProfile(
            ngoName = "Verified NGO",
            registrationNumber = "REG-SAFETY",
            contactPersonName = "Test Contact",
            address = address,
            operatingArea = "Bengaluru",
            estimatedDistributionCapacity = "100 people",
            verificationDocumentInfo = "mock",
            verificationStatus = NgoVerificationStatus.VERIFIED,
            accountStatus = if (suspended) {
                com.sharemeal.app.domain.model.AccountStatus.SUSPENDED
            } else {
                com.sharemeal.app.domain.model.AccountStatus.ACTIVE
            }
        ),
        createdAt = now
    )

    private fun expiredDraft() = DonationDraft(
        title = "Expired donation",
        description = "Past deadline",
        category = FoodCategory.COOKED_MEAL,
        images = emptyList(),
        quantity = 5,
        quantityUnit = DonationQuantityUnit.MEALS,
        customQuantityUnit = null,
        classification = FoodClassification.VEGETARIAN,
        preparedAt = now - 7_200_000L,
        pickupWindowStart = now - 7_200_000L,
        pickupDeadline = now - 3_600_000L,
        storageConditions = "Refrigerated",
        packaging = "Sealed",
        allergenInformation = "None",
        foodConditionDeclared = true,
        pickupAddress = address.line1,
        city = address.city,
        state = address.state,
        pinCode = address.pinCode,
        contactPerson = "Donor",
        contactPhone = "9000000002",
        specialInstructions = null
    )

    private suspend fun assertError(block: suspend () -> Unit): Throwable? = try {
        block()
        null
    } catch (error: Throwable) {
        error
    }

    @Test
    fun `suspended NGO account cannot request donations`() = runTest {
        val store = MockDonationStore()
        val error = assertError {
            store.submitRequest(
                user = verifiedNgo(suspended = true),
                donationId = "sample_don_3",
                requestedQuantity = 1,
                peopleToServe = 1,
                expectedPickupAt = now + 60_000L,
                notes = null,
                idempotencyKey = null
            )
        }

        assertTrue(error is AppError.Forbidden)
    }

    @Test
    fun `withdrawn and safety held donations cannot be requested`() = runTest {
        val store = MockDonationStore()
        val ngo = verifiedNgo()
        val donation = store.getDonation("sample_don_3")!!
        store.setAllocation(
            donationId = donation.id,
            remainingQuantity = donation.remainingQuantity,
            status = DonationStatus.WITHDRAWN
        )
        val withdrawnError = assertError {
            store.submitRequest(
                user = ngo,
                donationId = donation.id,
                requestedQuantity = 1,
                peopleToServe = 1,
                expectedPickupAt = donation.pickupWindowStart + 60_000L,
                notes = null,
                idempotencyKey = null
            )
        }

        store.setSafetyHold("sample_don_3", onHold = true)
        val holdError = assertError {
            store.submitRequest(
                user = ngo,
                donationId = donation.id,
                requestedQuantity = 1,
                peopleToServe = 1,
                expectedPickupAt = donation.pickupWindowStart + 60_000L,
                notes = null,
                idempotencyKey = "hold-test"
            )
        }

        assertTrue(withdrawnError is AppError.Conflict)
        assertTrue(holdError is AppError.Conflict)
        assertEquals(DonationStatus.SAFETY_HOLD, store.getDonation(donation.id)!!.status)
    }

    @Test
    fun `expired and out-of-window requests are rejected`() = runTest {
        val store = MockDonationStore()
        val ngo = verifiedNgo()
        val expired = store.publish(expiredDraft(), MockDonationSeed.DemoDonorId)
        val expiredError = assertError {
            store.submitRequest(
                user = ngo,
                donationId = expired.id,
                requestedQuantity = 1,
                peopleToServe = 1,
                expectedPickupAt = expired.pickupDeadline - 1_000L,
                notes = null,
                idempotencyKey = null
            )
        }
        val donation = store.getDonation("sample_don_3")!!
        val windowError = assertError {
            store.submitRequest(
                user = ngo,
                donationId = donation.id,
                requestedQuantity = 1,
                peopleToServe = 1,
                expectedPickupAt = donation.pickupDeadline + 1_000L,
                notes = null,
                idempotencyKey = null
            )
        }

        assertTrue(expiredError is AppError.Conflict)
        assertTrue(windowError is AppError.Validation)
    }
}
