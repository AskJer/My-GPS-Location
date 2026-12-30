package io.github.askjer.mygpslocation

import io.github.askjer.mygpslocation.export.BackupArchiveManager
import io.github.askjer.mygpslocation.export.GeoFormatExporter
import io.github.askjer.mygpslocation.export.HtmlReportExporter
import io.github.askjer.mygpslocation.export.TrackChartBuilder
import io.github.askjer.mygpslocation.gpx.GpxRoute
import io.github.askjer.mygpslocation.gpx.GpxWaypoint
import io.github.askjer.mygpslocation.map.OfflineMapManager
import io.github.askjer.mygpslocation.map.ViewportBounds
import io.github.askjer.mygpslocation.model.CoordinateFormat
import io.github.askjer.mygpslocation.model.GeoPoint
import io.github.askjer.mygpslocation.model.LocationTagRecord
import io.github.askjer.mygpslocation.model.MapStyleOption
import io.github.askjer.mygpslocation.model.MockConfig
import io.github.askjer.mygpslocation.model.TrackPoint
import io.github.askjer.mygpslocation.model.TrackWaypoint
import io.github.askjer.mygpslocation.model.TrackingLog
import io.github.askjer.mygpslocation.network.OsrmRouteClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class V2FeaturesTest {

    @Test
    fun geoPoint_formatsDmsAndGeoUri() {
        val sf = GeoPoint(37.7749, -122.4194)
        assertEquals("37°46'29.6\"N, 122°25'09.8\"W", sf.formatDms())
        assertEquals("37.77490, -122.41940", sf.format(CoordinateFormat.DECIMAL, 5))
        assertEquals("37°46'29.6\"N, 122°25'09.8\"W", sf.format(CoordinateFormat.DMS, 5))

        val uriWithLabel = sf.toGeoUri("San Francisco")
        assertEquals("geo:37.774900,-122.419400?q=37.774900,-122.419400(San+Francisco)", uriWithLabel)

        val uriPlain = sf.toGeoUri(null)
        assertEquals("geo:37.774900,-122.419400?q=37.774900,-122.419400", uriPlain)
    }

    @Test
    fun mockConfig_resolvesAutoDarkMapCorrectly() {
        val lightAuto = MockConfig(mapStyleId = MapStyleOption.LIBERTY.id, autoDarkMap = true)
        assertEquals(MapStyleOption.DARK, lightAuto.resolveEffectiveMapStyle(isSystemDarkTheme = true))
        assertEquals(MapStyleOption.LIBERTY, lightAuto.resolveEffectiveMapStyle(isSystemDarkTheme = false))

        val fiordAuto = MockConfig(mapStyleId = MapStyleOption.FIORD.id, autoDarkMap = true)
        assertEquals(MapStyleOption.FIORD, fiordAuto.resolveEffectiveMapStyle(isSystemDarkTheme = true))

        val manualLight = MockConfig(mapStyleId = MapStyleOption.POSITRON.id, autoDarkMap = false)
        assertEquals(MapStyleOption.POSITRON, manualLight.resolveEffectiveMapStyle(isSystemDarkTheme = true))
    }

    @Test
    fun trackChartBuilder_extractsElevationAndSpeedSvg() {
        val t0 = 1_735_689_600_000L
        val points = listOf(
            TrackPoint(37.7740, -122.4190, altitudeMeters = 10.0, speedMps = 1.5f, timestampMs = t0),
            TrackPoint(37.7750, -122.4190, altitudeMeters = 25.0, speedMps = 3.0f, timestampMs = t0 + 30_000L),
            TrackPoint(37.7760, -122.4190, altitudeMeters = 18.0, speedMps = 2.2f, timestampMs = t0 + 60_000L)
        )

        val elevSeries = TrackChartBuilder.extractElevationSeries(points)
        assertEquals(3, elevSeries.size)
        assertTrue(elevSeries.last().distanceMeters > 200.0)

        val elevSvg = TrackChartBuilder.buildElevationChartSvg(points)
        assertNotNull(elevSvg)
        assertTrue(elevSvg!!.contains("<svg"))
        assertTrue(elevSvg.contains("25.0 m"))

        val speedSvg = TrackChartBuilder.buildSpeedChartSvg(points)
        assertNotNull(speedSvg)
        assertTrue(speedSvg!!.contains("3.0 m/s"))
    }

    @Test
    fun geoFormatExporter_generatesValidGpxKmlAndGeoJson() {
        val t0 = 1_735_689_600_000L
        val wp = TrackWaypoint(
            id = "wp-1",
            title = "Trailhead & View",
            notes = "Clear overlook",
            point = GeoPoint(37.7745, -122.4192),
            altitudeMeters = 42.5,
            timestampMs = t0 + 10_000L
        )
        val log = TrackingLog(
            id = "track-1",
            title = "Morning Hike <Test>",
            notes = "Sunny & cool",
            startedAtMs = t0,
            endedAtMs = t0 + 120_000L,
            pausedDurationMs = 15_000L,
            points = listOf(
                TrackPoint(37.7740, -122.4190, altitudeMeters = 12.0, speedMps = 1.4f, timestampMs = t0),
                TrackPoint(37.7750, -122.4190, altitudeMeters = 45.0, speedMps = 1.8f, timestampMs = t0 + 120_000L)
            ),
            waypoints = listOf(wp),
            totalDistanceMeters = 111.2
        )

        // Duration excludes paused time
        assertEquals(105_000L, log.durationMs)

        val gpx = GeoFormatExporter.trackingLogToGpx(log)
        assertTrue(gpx.contains("<gpx version=\"1.1\""))
        assertTrue(gpx.contains("Morning Hike &lt;Test&gt;"))
        assertTrue(gpx.contains("<wpt lat=\"37.774500\" lon=\"-122.419200\">"))
        assertTrue(gpx.contains("Trailhead &amp; View"))

        val kml = GeoFormatExporter.trackingLogToKml(log)
        assertTrue(kml.contains("<kml xmlns=\"http://www.opengis.net/kml/2.2\">"))
        assertTrue(kml.contains("-122.419000,37.774000,12.0"))
        assertTrue(kml.contains("Trailhead &amp; View"))

        val geoJson = GeoFormatExporter.trackingLogToGeoJson(log)
        assertTrue(geoJson.contains("\"type\": \"FeatureCollection\""))
        assertTrue(geoJson.contains("\"type\": \"LineString\""))
        assertTrue(geoJson.contains("\"type\": \"waypoint\""))

        val route = GpxRoute(
            name = "Drawn Route",
            waypoints = listOf(
                GpxWaypoint(GeoPoint(37.7740, -122.4190), 10.0),
                GpxWaypoint(GeoPoint(37.7750, -122.4195), 15.0)
            ),
            totalDistanceMeters = 120.0
        )
        val routeGpx = GeoFormatExporter.gpxRouteToGpx(route)
        assertTrue(routeGpx.contains("<name>Drawn Route</name>"))
        assertTrue(routeGpx.contains("<trkpt lat=\"37.775000\" lon=\"-122.419500\">"))

        val tag = LocationTagRecord(
            id = "tag-1",
            title = "Coffee Stop",
            addressSubtitle = "Market St",
            notes = "Great espresso",
            point = GeoPoint(37.7749, -122.4194),
            altitudeMeters = 20.0,
            mapZoomLevel = 16.5,
            createdAtMs = t0,
            updatedAtMs = t0
        )
        assertTrue(GeoFormatExporter.locationTagToKml(tag).contains("<name>Coffee Stop</name>"))
        assertTrue(GeoFormatExporter.locationTagToGeoJson(tag).contains("\"mapZoomLevel\": 16.5"))

        val html = HtmlReportExporter.buildTrackingLogHtml(
            log = log,
            mapSnapshotDataUri = null,
            waypointsWithPhotoDataUris = listOf(wp to "data:image/jpeg;base64,AAAA")
        )
        assertTrue(html.contains("Elevation Profile"))
        assertTrue(html.contains("Speed Profile"))
        assertTrue(html.contains("Waypoints &amp; Photos (1)"))
        assertTrue(html.contains("data:image/jpeg;base64,AAAA"))
    }

    @Test
    fun backupArchiveManager_rejectsPathTraversalEntries() {
        assertTrue(BackupArchiveManager.isSafeZipEntryPath("backup_manifest.json"))
        assertTrue(BackupArchiveManager.isSafeZipEntryPath("tag_photos/photo_123.jpg"))
        assertFalse(BackupArchiveManager.isSafeZipEntryPath("../evil.txt"))
        assertFalse(BackupArchiveManager.isSafeZipEntryPath("tag_photos/../../etc/passwd"))
        assertFalse(BackupArchiveManager.isSafeZipEntryPath("/absolute/path.json"))
        assertFalse(BackupArchiveManager.isSafeZipEntryPath(""))
    }

    @Test
    fun osrmRouteClient_parsesRouteGeoJson() {
        val sampleJson = """
            {
              "code": "Ok",
              "routes": [
                {
                  "geometry": {
                    "type": "LineString",
                    "coordinates": [
                      [-122.4194, 37.7749],
                      [-122.4180, 37.7755],
                      [-122.4165, 37.7762]
                    ]
                  }
                }
              ]
            }
        """.trimIndent()
        val points = OsrmRouteClient.parseRouteGeoJson(sampleJson)
        assertEquals(3, points.size)
        assertEquals(37.7749, points[0].latitude, 0.00001)
        assertEquals(-122.4194, points[0].longitude, 0.00001)

        val errPoints = OsrmRouteClient.parseRouteGeoJson("""{"code":"NoRoute","routes":[]}""")
        assertTrue(errPoints.isEmpty())
    }

    @Test
    fun offlineMapManager_estimatesTilesWithinAndAboveFairUseLimit() {
        val smallNeighborhood = ViewportBounds(
            north = 37.782,
            south = 37.768,
            east = -122.410,
            west = -122.428
        )
        val smallEstimate = OfflineMapManager.estimateTileCount(smallNeighborhood, minZoom = 10, maxZoom = 15)
        assertTrue(smallEstimate in 6L..200L)

        val hugeContinent = ViewportBounds(
            north = 50.0,
            south = 25.0,
            east = -70.0,
            west = -125.0
        )
        val hugeEstimate = OfflineMapManager.estimateTileCount(hugeContinent, minZoom = 10, maxZoom = 15)
        assertTrue(hugeEstimate > OfflineMapManager.OPENFREEMAP_MAX_TILES_PER_DOWNLOAD)

        assertNull(TrackChartBuilder.buildElevationChartSvg(emptyList()))
    }
}
