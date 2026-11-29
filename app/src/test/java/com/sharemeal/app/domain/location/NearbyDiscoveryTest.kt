package com.sharemeal.app.domain.location

import com.sharemeal.app.domain.model.FoodCategory
import com.sharemeal.app.domain.model.FoodClassification
import com.sharemeal.app.domain.model.FoodDiscoveryQuery
import com.sharemeal.app.domain.model.FoodSortOrder
import com.sharemeal.app.domain.model.GeoPoint
import com.sharemeal.app.testutil.testDiscoveryItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NearbyDiscoveryTest {

    private val center = GeoPoint(18.5204, 73.8567)
    private val items = listOf(
        testDiscoveryItem("close", distanceKm = 1.2, location = GeoPoint(18.53, 73.86)),
        testDiscoveryItem("far", distanceKm = 42.0, location = GeoPoint(19.07, 72.87)),
        testDiscoveryItem("unknown", distanceKm = null, location = null)
    )

    @Test
    fun `radius filter keeps only nearby items with known distance`() {
        val result = NearbyDiscovery.filter(
            items,
            FoodDiscoveryQuery(center = center, maxDistanceKm = 5.0)
        )
        assertEquals(listOf("close"), result.map { it.donation.id })
    }

    @Test
    fun `nearest sort places unknown distance last`() {
        val result = NearbyDiscovery.filter(
            items,
            FoodDiscoveryQuery(sortBy = FoodSortOrder.NEAREST)
        )
        assertEquals(listOf("close", "far", "unknown"), result.map { it.donation.id })
    }

    @Test
    fun `category classification and quantity filters combine`() {
        val base = testDiscoveryItem("matching")
        val matching = base.copy(
            donation = base.donation.copy(
                category = FoodCategory.BAKERY,
                classification = FoodClassification.VEGETARIAN,
                quantity = 20
            )
        )
        val result = NearbyDiscovery.filter(
            listOf(matching, testDiscoveryItem("other")),
            FoodDiscoveryQuery(
                category = FoodCategory.BAKERY,
                classification = FoodClassification.VEGETARIAN,
                minQuantity = 15
            )
        )
        assertEquals(listOf("matching"), result.map { it.donation.id })
    }

    @Test
    fun `search query matches city donor and text`() {
        val puneItem = testDiscoveryItem("pune", city = "Pune")
        val result = NearbyDiscovery.filter(
            listOf(puneItem, testDiscoveryItem("mumbai", city = "Mumbai")),
            FoodDiscoveryQuery(searchQuery = "pune")
        )
        assertEquals(listOf("pune"), result.map { it.donation.id })
    }

    @Test
    fun `expired deadline filter removes old donations`() {
        val expired = testDiscoveryItem("expired", deadline = System.currentTimeMillis() - 60_000L)
        val fresh = testDiscoveryItem("fresh", deadline = System.currentTimeMillis() + 60_000L)
        val result = NearbyDiscovery.filter(
            listOf(expired, fresh),
            FoodDiscoveryQuery(maxDeadlineHours = 1)
        )
        assertEquals(listOf("fresh"), result.map { it.donation.id })
    }

    @Test
    fun `map location is approximate and never the exact donation location`() {
        val exact = GeoPoint(18.5204, 73.8567)
        val donation = testDiscoveryItem("private").donation.copy(location = exact)
        val approximate = NearbyDiscovery.mapLocation(donation)

        assertTrue(approximate != null)
        assertNotEquals(exact, approximate)
        assertTrue(DistanceCalculator.distanceKm(exact, approximate!!) <= 2.0)
    }
}
