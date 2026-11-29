package com.sharemeal.app.data.local

import com.sharemeal.app.data.discovery.MockFoodDiscoveryRepository
import com.sharemeal.app.data.donation.MockDonationRepository
import com.sharemeal.app.domain.model.FoodDiscoveryQuery
import com.sharemeal.app.domain.model.DonationStatus
import com.sharemeal.app.domain.model.FoodCategory
import com.sharemeal.app.domain.model.FoodClassification
import com.sharemeal.app.domain.model.DonationQuantityUnit
import com.sharemeal.app.domain.model.DonationDraft
import com.sharemeal.app.domain.model.Address
import com.sharemeal.app.testutil.FakeSearchLocationRepository
import com.sharemeal.app.testutil.FakeUserRepository
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExpiredListingRestrictionTest {

    private val now = System.currentTimeMillis()
    private val address = Address("1 Test Road", "Bengaluru", "Karnataka", "560001")

    private fun draft(deadline: Long) = DonationDraft(
        title = "Safety test donation",
        description = "Cooked meals",
        category = FoodCategory.COOKED_MEAL,
        images = emptyList(),
        quantity = 10,
        quantityUnit = DonationQuantityUnit.MEALS,
        customQuantityUnit = null,
        classification = FoodClassification.VEGETARIAN,
        preparedAt = now - 3_600_000L,
        pickupWindowStart = now - 1_800_000L,
        pickupDeadline = deadline,
        storageConditions = "Refrigerated",
        packaging = "Sealed container",
        allergenInformation = "None reported",
        foodConditionDeclared = true,
        pickupAddress = address.line1,
        city = address.city,
        state = address.state,
        pinCode = address.pinCode,
        contactPerson = "Donor",
        contactPhone = "9000000002",
        specialInstructions = null
    )

    @Test
    fun `expired withdrawn and safety held donations are not discoverable`() = runTest {
        val store = MockDonationStore()
        val expired = store.publish(draft(now - 60_000L), MockDonationSeed.DemoDonorId)
        val withdrawn = store.publish(draft(now + 3_600_000L), MockDonationSeed.DemoDonorId)
        val held = store.publish(draft(now + 7_200_000L), MockDonationSeed.DemoDonorId)
        store.setAllocation(withdrawn.id, withdrawn.remainingQuantity, DonationStatus.WITHDRAWN)
        store.setSafetyHold(held.id, onHold = true)

        val discovery = MockFoodDiscoveryRepository(
            MockDonationRepository(store),
            FakeUserRepository(),
            FakeSearchLocationRepository()
        )
        val visibleIds = discovery.filterDonations(FoodDiscoveryQuery()).map { it.donation.id }

        assertFalse(expired.id in visibleIds)
        assertFalse(withdrawn.id in visibleIds)
        assertFalse(held.id in visibleIds)
        assertTrue(store.donations.value.any { it.id == expired.id })
    }
}
