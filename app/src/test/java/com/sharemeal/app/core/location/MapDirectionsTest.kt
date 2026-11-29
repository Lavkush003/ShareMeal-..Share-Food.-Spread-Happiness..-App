package com.sharemeal.app.core.location

import com.sharemeal.app.domain.model.GeoPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MapDirectionsTest {

    @Test
    fun `geo uri uses exact coordinates for external directions`() {
        val uri = MapDirections.geoUri(GeoPoint(18.5204, 73.8567))
        assertEquals("geo:18.5204,73.8567?q=18.5204,73.8567", uri)
    }

    @Test
    fun `label is url encoded`() {
        val uri = MapDirections.geoUri(GeoPoint(19.0760, 72.8777), "Community kitchen & shelter")
        assertTrue(uri.contains("Community%20kitchen"))
        assertTrue(uri.contains("%26"))
    }
}
