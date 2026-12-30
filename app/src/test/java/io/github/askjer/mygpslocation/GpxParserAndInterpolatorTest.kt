package io.github.askjer.mygpslocation

import io.github.askjer.mygpslocation.gpx.GpxParser
import io.github.askjer.mygpslocation.gpx.GpxRouteInterpolator
import io.github.askjer.mygpslocation.model.GeoPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GpxParserAndInterpolatorTest {

    @Test
    fun `parses gpx track points with name and elevation`() {
        val gpxXml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <gpx version="1.1" creator="Test">
              <trk>
                <name>Morning Walk</name>
                <trkseg>
                  <trkpt lat="37.77490" lon="-122.41940"><ele>10.0</ele></trkpt>
                  <trkpt lat="37.77490" lon="-122.41940"><ele>10.0</ele></trkpt>
                  <trkpt lat="37.77590" lon="-122.41940"><ele>20.0</ele></trkpt>
                  <trkpt lat="37.77590" lon="-122.41840"><ele>30.0</ele></trkpt>
                </trkseg>
              </trk>
            </gpx>
        """.trimIndent()

        val route = GpxParser.parse(gpxXml.byteInputStream())
        assertEquals("Morning Walk", route.name)
        // Duplicate consecutive point should be filtered out
        assertEquals(3, route.waypoints.size)
        assertTrue(route.totalDistanceMeters > 150.0)
        assertEquals(10.0, route.waypoints.first().elevationMeters!!, 1e-6)
        assertEquals(30.0, route.waypoints.last().elevationMeters!!, 1e-6)
    }

    @Test
    fun `falls back to rtept when no trkpt present`() {
        val gpxXml = """
            <gpx version="1.1">
              <rte>
                <name>Bike Path</name>
                <rtept lat="48.8566" lon="2.3522" />
                <rtept lat="48.8580" lon="2.3522" />
              </rte>
            </gpx>
        """.trimIndent()

        val route = GpxParser.parse(gpxXml.byteInputStream())
        assertEquals("Bike Path", route.name)
        assertEquals(2, route.waypoints.size)
    }

    @Test
    fun `interpolates midpoint, elevation, bearing, finish and looping`() {
        val gpxXml = """
            <gpx version="1.1">
              <trk>
                <name>Straight North</name>
                <trkseg>
                  <trkpt lat="37.77000" lon="-122.42000"><ele>10.0</ele></trkpt>
                  <trkpt lat="37.78000" lon="-122.42000"><ele>50.0</ele></trkpt>
                </trkseg>
              </trk>
            </gpx>
        """.trimIndent()

        val route = GpxParser.parse(gpxXml.byteInputStream())
        val interpolator = GpxRouteInterpolator(route)
        val halfDist = interpolator.totalDistanceMeters / 2.0

        val mid = interpolator.sampleAt(halfDist, loop = false)
        assertEquals(37.77500, mid.point.latitude, 1e-4)
        assertEquals(-122.42000, mid.point.longitude, 1e-4)
        assertNotNull(mid.elevationMeters)
        assertEquals(30.0, mid.elevationMeters!!, 0.2)
        assertEquals(0f, mid.bearingDegrees, 0.5f)
        assertEquals(0.5f, mid.progressFraction, 0.01f)
        assertFalse(mid.isFinished)

        val end = interpolator.sampleAt(interpolator.totalDistanceMeters + 100.0, loop = false)
        assertTrue(end.isFinished)
        assertEquals(1f, end.progressFraction, 1e-5f)

        val looped = interpolator.sampleAt(interpolator.totalDistanceMeters + halfDist, loop = true)
        assertFalse(looped.isFinished)
        assertEquals(0.5f, looped.progressFraction, 0.01f)
    }

    @Test
    fun `creates closed demo loop around center`() {
        val center = GeoPoint(37.7749, -122.4194)
        val demo = GpxParser.createDemoLoopRoute(center, radiusMeters = 200.0)
        assertEquals(9, demo.waypoints.size)
        assertTrue(demo.totalDistanceMeters > 1_000.0)
        assertEquals(demo.startPoint, demo.endPoint)
    }
}
