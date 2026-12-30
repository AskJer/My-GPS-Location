package io.github.askjer.mygpslocation

import io.github.askjer.mygpslocation.data.MediaStorageHelper
import io.github.askjer.mygpslocation.export.HtmlReportExporter
import io.github.askjer.mygpslocation.location.GpsTrackingService
import io.github.askjer.mygpslocation.model.GeoPoint
import io.github.askjer.mygpslocation.model.LocationTagPhoto
import io.github.askjer.mygpslocation.model.LocationTagRecord
import io.github.askjer.mygpslocation.model.TrackPoint
import io.github.askjer.mygpslocation.model.TrackingLog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TrackingAndHtmlExportTest {

    @Test
    fun `filters noisy and stationary track points cleanly`() {
        val start = TrackPoint(37.77490, -122.41940, accuracyMeters = 5f, timestampMs = 1000L)
        assertTrue(GpsTrackingService.shouldAcceptPoint(null, start))

        val noisy = TrackPoint(37.77550, -122.41940, accuracyMeters = 120f, timestampMs = 2000L)
        assertFalse(GpsTrackingService.shouldAcceptPoint(start, noisy))

        val microJitter = TrackPoint(37.774901, -122.419401, accuracyMeters = 4f, timestampMs = 2000L)
        assertFalse(GpsTrackingService.shouldAcceptPoint(start, microJitter))

        val realMove = TrackPoint(37.77500, -122.41940, accuracyMeters = 4f, timestampMs = 3000L)
        assertTrue(GpsTrackingService.shouldAcceptPoint(start, realMove))
    }

    @Test
    fun `exports self-contained location record HTML with embedded map, photos, zoom, and escaped notes`() {
        val record = LocationTagRecord(
            id = "tag-1",
            title = "Trailhead <North>",
            addressSubtitle = "Mill Valley, CA",
            notes = "Great view!\nCheck <script>alert(1)</script> marker.",
            point = GeoPoint(37.9060, -122.5450),
            altitudeMeters = 142.5,
            accuracyMeters = 3.2f,
            mapZoomLevel = 17.5,
            photos = listOf(
                LocationTagPhoto("p1", "photo_1.jpg", "Trail sign", 1_700_000_000_000L)
            ),
            createdAtMs = 1_700_000_000_000L,
            updatedAtMs = 1_700_000_000_000L
        )

        val html = HtmlReportExporter.buildLocationRecordHtml(
            record = record,
            mapSnapshotDataUri = "data:image/png;base64,MAPDATA123",
            photosWithDataUris = listOf(record.photos.first() to "data:image/jpeg;base64,PHOTODATA456")
        )

        assertTrue(html.contains("data:image/png;base64,MAPDATA123"))
        assertTrue(html.contains("data:image/jpeg;base64,PHOTODATA456"))
        assertTrue(html.contains("Zoom 17.5"))
        assertTrue(html.contains("Trailhead &lt;North&gt;"))
        assertTrue(html.contains("Great view!<br>Check &lt;script&gt;alert(1)&lt;/script&gt; marker."))
        assertFalse(html.contains("<script>alert(1)</script>"))
    }

    @Test
    fun `location record HTML falls back to embedded inline SVG map when offline`() {
        val record = LocationTagRecord(
            id = "tag-offline",
            title = "Offline Spot",
            point = GeoPoint(40.7128, -74.0060),
            mapZoomLevel = 15.0,
            createdAtMs = 1_700_000_000_000L,
            updatedAtMs = 1_700_000_000_000L
        )

        val html = HtmlReportExporter.buildLocationRecordHtml(
            record = record,
            mapSnapshotDataUri = null,
            photosWithDataUris = emptyList()
        )

        assertTrue(html.contains("<svg viewBox=\"0 0 800 460\""))
        assertTrue(html.contains("Zoom 15.0"))
    }

    @Test
    fun `exports self-contained tracking log HTML with map, downsampling, and offline SVG fallback`() {
        val points = (0 until 250).map { i ->
            TrackPoint(
                latitude = 37.7700 + i * 0.0001,
                longitude = -122.4200 + i * 0.00005,
                altitudeMeters = 20.0 + i * 0.2,
                speedMps = 2.0f,
                timestampMs = 1_700_000_000_000L + i * 2_000L
            )
        }
        val log = TrackingLog(
            id = "track-1",
            title = "Morning Run",
            notes = "Sunny & breezy",
            startedAtMs = points.first().timestampMs,
            endedAtMs = points.last().timestampMs,
            points = points,
            totalDistanceMeters = 3100.0
        )

        val sampled = HtmlReportExporter.downsamplePoints(points, maxCount = 200)
        assertEquals(200, sampled.size)
        assertEquals(points.first(), sampled.first())
        assertEquals(points.last(), sampled.last())

        val htmlWithSnapshot = HtmlReportExporter.buildTrackingLogHtml(
            log = log,
            mapSnapshotDataUri = "data:image/png;base64,TRACKMAP789"
        )
        assertTrue(htmlWithSnapshot.contains("data:image/png;base64,TRACKMAP789"))
        assertTrue(htmlWithSnapshot.contains("3.10 km"))
        assertTrue(htmlWithSnapshot.contains("Sunny &amp; breezy"))
        assertTrue(htmlWithSnapshot.contains("downloadGpx()"))

        val htmlOffline = HtmlReportExporter.buildTrackingLogHtml(log = log, mapSnapshotDataUri = null)
        assertTrue(htmlOffline.contains("<polyline"))
    }

    @Test
    fun `sanitizes export filenames safely`() {
        assertEquals("Trailhead_North_1", MediaStorageHelper.sanitizeFileName("Trailhead / North #1!", "fallback"))
        assertEquals("fallback", MediaStorageHelper.sanitizeFileName("   ///   ", "fallback"))
    }
}
