package io.github.askjer.mygpslocation

import io.github.askjer.mygpslocation.location.GpsJitterGenerator
import io.github.askjer.mygpslocation.model.GeoPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.random.Random

class GpsJitterGeneratorTest {

    @Test
    fun `returns exact point when jitter radius is zero`() {
        val base = GeoPoint(40.7128, -74.0060)
        val result = GpsJitterGenerator.applyJitter(base, 0f, Random(42))
        assertEquals(base, result)
    }

    @Test
    fun `jittered coordinates stay within configured radius`() {
        val base = GeoPoint(37.7749, -122.4194)
        val radius = 12f
        val rng = Random(1234)
        var maxObserved = 0.0

        repeat(500) {
            val jittered = GpsJitterGenerator.applyJitter(base, radius, rng)
            assertTrue(jittered.isValid())
            val distance = base.distanceMetersTo(jittered)
            assertTrue("Distance $distance exceeded radius $radius", distance <= radius + 0.5)
            if (distance > maxObserved) maxObserved = distance
        }

        assertTrue("Expected non-zero spread, max observed was $maxObserved", maxObserved > 2.0)
    }

    @Test
    fun `wraps longitude cleanly across antimeridian`() {
        val base = GeoPoint(0.0, 179.99999)
        val rng = Random(99)
        repeat(100) {
            val jittered = GpsJitterGenerator.applyJitter(base, 25f, rng)
            assertTrue(jittered.isValid())
            assertTrue(jittered.longitude in -180.0..180.0)
        }
    }

    @Test
    fun `altitude jitter stays bounded and disables at zero radius`() {
        assertEquals(50.0, GpsJitterGenerator.applyAltitudeJitter(50.0, 0f, Random(1)), 1e-6)
        val rng = Random(7)
        repeat(100) {
            val alt = GpsJitterGenerator.applyAltitudeJitter(100.0, 10f, rng)
            assertTrue(abs(alt - 100.0) <= 1.5001)
        }
    }
}
