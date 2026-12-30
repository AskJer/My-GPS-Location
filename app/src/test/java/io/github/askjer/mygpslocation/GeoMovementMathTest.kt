package io.github.askjer.mygpslocation

import io.github.askjer.mygpslocation.location.GeoMovementMath
import io.github.askjer.mygpslocation.model.GeoPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GeoMovementMathTest {

    @Test
    fun `maps joystick axes to accurate compass bearings`() {
        assertEquals(0f, GeoMovementMath.bearingFromJoystick(east = 0f, north = 1f), 0.01f)
        assertEquals(90f, GeoMovementMath.bearingFromJoystick(east = 1f, north = 0f), 0.01f)
        assertEquals(180f, GeoMovementMath.bearingFromJoystick(east = 0f, north = -1f), 0.01f)
        assertEquals(270f, GeoMovementMath.bearingFromJoystick(east = -1f, north = 0f), 0.01f)
        assertEquals(45f, GeoMovementMath.bearingFromJoystick(east = 0.7f, north = 0.7f), 0.1f)
    }

    @Test
    fun `moves point accurately along great circle and computes inverse bearing`() {
        val origin = GeoPoint(37.7749, -122.4194)
        val movedNorth = GeoMovementMath.moveByMeters(origin, 500.0, 0.0)
        assertEquals(500.0, origin.distanceMetersTo(movedNorth), 1.5)
        assertEquals(0f, GeoMovementMath.bearingBetween(origin, movedNorth), 0.5f)

        val movedEast = GeoMovementMath.moveByMeters(origin, 1000.0, 90.0)
        assertEquals(1000.0, origin.distanceMetersTo(movedEast), 2.0)
        assertEquals(90f, GeoMovementMath.bearingBetween(origin, movedEast), 0.5f)
    }

    @Test
    fun `formats cardinal directions, distances, and speeds`() {
        assertEquals("N", GeoMovementMath.cardinalDirection(358f))
        assertEquals("E", GeoMovementMath.cardinalDirection(90f))
        assertEquals("SW", GeoMovementMath.cardinalDirection(225f))
        assertEquals("420 m", GeoMovementMath.formatDistance(420.0))
        assertEquals("2.50 km", GeoMovementMath.formatDistance(2500.0))
        assertTrue(GeoMovementMath.formatSpeed(1.4f).startsWith("1.4 m/s"))
    }
}
