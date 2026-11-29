package com.sharemeal.app.domain.location

import com.sharemeal.app.domain.model.GeoPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DistanceCalculatorTest {

    @Test
    fun `distance between identical points is zero`() {
        val point = GeoPoint(18.5204, 73.8567)
        assertEquals(0.0, DistanceCalculator.distanceKm(point, point), 0.0)
    }

    @Test
    fun `distance for one degree of longitude near equator is about 111 km`() {
        val distance = DistanceCalculator.distanceKm(GeoPoint(0.0, 0.0), GeoPoint(0.0, 1.0))
        assertEquals(111.19, distance, 0.5)
    }

    @Test
    fun `distance is symmetric`() {
        val pune = GeoPoint(18.5204, 73.8567)
        val mumbai = GeoPoint(19.0760, 72.8777)
        assertEquals(
            DistanceCalculator.distanceKm(pune, mumbai),
            DistanceCalculator.distanceKm(mumbai, pune),
            0.0001
        )
    }

    @Test
    fun `approximate stays within a cell and removes exact coordinates`() {
        val exact = GeoPoint(18.5204, 73.8567)
        val approximate = DistanceCalculator.approximate(exact, cellSizeKm = 2.0)

        assertNotEquals(exact, approximate)
        assertTrue(DistanceCalculator.distanceKm(exact, approximate) <= 2.0)
    }

    @Test
    fun `approximate is deterministic and respects latitude bounds`() {
        val northPole = GeoPoint(89.99, 10.0)
        val approximate = DistanceCalculator.approximate(northPole, cellSizeKm = 10.0)
        assertEquals(approximate, DistanceCalculator.approximate(northPole, cellSizeKm = 10.0))
        assertTrue(approximate.latitude <= 90.0)
        assertTrue(approximate.longitude in -180.0..180.0)
    }
}
