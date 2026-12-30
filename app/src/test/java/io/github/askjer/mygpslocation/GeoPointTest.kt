package io.github.askjer.mygpslocation

import io.github.askjer.mygpslocation.model.GeoPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GeoPointTest {

    @Test
    fun `validates latitude and longitude bounds`() {
        assertTrue(GeoPoint(37.7749, -122.4194).isValid())
        assertTrue(GeoPoint(-90.0, 180.0).isValid())
        assertFalse(GeoPoint(90.0001, 0.0).isValid())
        assertFalse(GeoPoint(0.0, -180.0001).isValid())
        assertFalse(GeoPoint(Double.NaN, 0.0).isValid())
        assertFalse(GeoPoint(0.0, Double.POSITIVE_INFINITY).isValid())
    }

    @Test
    fun `parses direct coordinate strings`() {
        val comma = GeoPoint.parseCoordinates("37.7749, -122.4194")
        assertNotNull(comma)
        assertEquals(37.7749, comma!!.latitude, 1e-6)
        assertEquals(-122.4194, comma.longitude, 1e-6)

        val space = GeoPoint.parseCoordinates("  48.8566 2.3522  ")
        assertNotNull(space)
        assertEquals(48.8566, space!!.latitude, 1e-6)
        assertEquals(2.3522, space.longitude, 1e-6)

        assertNull(GeoPoint.parseCoordinates("1600 Amphitheatre Parkway"))
        assertNull(GeoPoint.parseCoordinates("95.0, 10.0"))
    }

    @Test
    fun `computes accurate haversine distance`() {
        val sanFrancisco = GeoPoint(37.7749, -122.4194)
        val nearby = GeoPoint(37.7758, -122.4194) // ~100 meters north
        val distance = sanFrancisco.distanceMetersTo(nearby)
        assertTrue("Expected ~100m, got $distance", distance in 95.0..105.0)
        assertEquals(0.0, sanFrancisco.distanceMetersTo(sanFrancisco), 1e-6)
    }
}
