package io.github.askjer.mygpslocation

import io.github.askjer.mygpslocation.export.GeoFormatExporter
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

    @Test
    fun `parses timestamps preserving stationary pauses and replays original timing`() {
        val gpxXml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <gpx version="1.1" creator="Test">
              <trk>
                <name>Timed Walk With Stop</name>
                <trkseg>
                  <trkpt lat="37.77000" lon="-122.42000"><ele>10.0</ele><time>2026-12-30T18:00:00Z</time></trkpt>
                  <trkpt lat="37.77090" lon="-122.42000"><ele>20.0</ele><time>2026-12-30T18:00:10Z</time></trkpt>
                  <trkpt lat="37.77090" lon="-122.42000"><ele>20.0</ele><time>2026-12-30T18:00:25Z</time></trkpt>
                  <trkpt lat="37.77090" lon="-122.41900"><ele>25.0</ele><time>2026-12-30T18:00:35Z</time></trkpt>
                </trkseg>
              </trk>
            </gpx>
        """.trimIndent()

        val route = GpxParser.parse(gpxXml.byteInputStream())
        assertTrue(route.hasOriginalTiming)
        assertEquals(4, route.waypoints.size) // pause point preserved!
        assertEquals(35_000L, route.totalDurationMs)

        val interp = GpxRouteInterpolator(route)
        assertTrue(interp.hasOriginalTiming)
        assertEquals(35_000L, interp.totalDurationMs)

        // Midpoint of first 10s north segment (~100m -> ~10 m/s)
        val seg1 = interp.sampleAtElapsedMs(5_000L, loop = false)
        assertEquals(37.77045, seg1.point.latitude, 1e-4)
        assertEquals(15.0, seg1.elevationMeters!!, 0.2)
        assertTrue((seg1.speedMps ?: 0f) > 8.0f)
        assertEquals(0f, seg1.bearingDegrees, 1.0f)
        assertFalse(seg1.isFinished)

        // Inside 15s stationary stop: speed 0, position stays at stop, bearing preserved (0° north)
        val pause = interp.sampleAtElapsedMs(18_000L, loop = false)
        assertEquals(37.77090, pause.point.latitude, 1e-5)
        assertEquals(-122.42000, pause.point.longitude, 1e-5)
        assertEquals(0f, pause.speedMps ?: -1f, 0.01f)
        assertEquals(0f, pause.bearingDegrees, 1.0f)

        // Moving east on final segment
        val seg3 = interp.sampleAtElapsedMs(30_000L, loop = false)
        assertEquals(90f, seg3.bearingDegrees, 2.0f)
        assertTrue((seg3.speedMps ?: 0f) > 6.0f)

        // Finish and loop wrap
        val done = interp.sampleAtElapsedMs(40_000L, loop = false)
        assertTrue(done.isFinished)
        assertEquals(0f, done.speedMps ?: -1f, 0.01f)
        assertEquals(1f, done.progressFraction, 1e-5f)

        val wrapped = interp.sampleAtElapsedMs(40_000L, loop = true)
        assertFalse(wrapped.isFinished)
        assertEquals(5_000L, wrapped.elapsedTimeMs)

        // Distance -> elapsed estimate lands on first segment midpoint (~5s)
        val firstSegDist = route.waypoints[0].point.distanceMetersTo(route.waypoints[1].point)
        val estimated = interp.estimateElapsedMsForDistance(firstSegDist / 2.0)
        assertTrue(estimated in 4_500L..5_500L)

        // Round-trip GPX export -> parse preserves timing
        val exported = GeoFormatExporter.gpxRouteToGpx(route)
        val reparsed = GpxParser.parse(exported.byteInputStream())
        assertTrue(reparsed.hasOriginalTiming)
        assertEquals(35_000L, reparsed.totalDurationMs)
    }

    @Test
    fun `route without timestamps disables original timing`() {
        val gpxXml = """
            <gpx version="1.1">
              <trk><trkseg>
                <trkpt lat="37.77000" lon="-122.42000" />
                <trkpt lat="37.77100" lon="-122.42000" />
              </trkseg></trk>
            </gpx>
        """.trimIndent()
        val route = GpxParser.parse(gpxXml.byteInputStream())
        assertFalse(route.hasOriginalTiming)
        assertEquals(0L, route.totalDurationMs)
    }
}
