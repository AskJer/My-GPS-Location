package io.github.askjer.mygpslocation.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color as AndroidColor
import android.os.Build
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import io.github.askjer.mygpslocation.model.GeoPoint
import io.github.askjer.mygpslocation.model.TrackPoint
import io.github.askjer.mygpslocation.model.TrackWaypoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapLibreMapOptions
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory.circleColor
import org.maplibre.android.style.layers.PropertyFactory.circleRadius
import org.maplibre.android.style.layers.PropertyFactory.circleStrokeColor
import org.maplibre.android.style.layers.PropertyFactory.circleStrokeWidth
import org.maplibre.android.style.layers.PropertyFactory.lineCap
import org.maplibre.android.style.layers.PropertyFactory.lineColor
import org.maplibre.android.style.layers.PropertyFactory.lineJoin
import org.maplibre.android.style.layers.PropertyFactory.lineWidth
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point
import java.io.File
import kotlin.math.abs
import kotlin.math.max

private const val PREVIEW_TRACK_SOURCE_ID = "preview-track-source"
private const val PREVIEW_TRACK_CASING_ID = "preview-track-casing"
private const val PREVIEW_TRACK_LINE_ID = "preview-track-line"
private const val PREVIEW_START_SOURCE_ID = "preview-start-source"
private const val PREVIEW_START_LAYER_ID = "preview-start-layer"
private const val PREVIEW_END_SOURCE_ID = "preview-end-source"
private const val PREVIEW_END_LAYER_ID = "preview-end-layer"
private const val PREVIEW_WAYPOINTS_SOURCE_ID = "preview-waypoints-source"
private const val PREVIEW_WAYPOINTS_LAYER_ID = "preview-waypoints-layer"

/**
 * TextureView-backed MapLibre map centered on a single [GeoPoint] at [zoomLevel].
 * Uses textureMode so it renders cleanly inside Compose dialogs/sheets without SurfaceView z-fighting.
 */
@Composable
fun EmbeddedLocationMapPreview(
    point: GeoPoint,
    zoomLevel: Double,
    styleUri: String,
    allowUserZoom: Boolean = false,
    onZoomChangedByUser: ((Double) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.N_MR1) {
        val isDarkStyle = styleUri.endsWith("/dark") || styleUri.endsWith("/fiord")
        Box(
            modifier = modifier
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
        ) {
            LegacyEmbeddedLocationPreview(
                point = point,
                zoomLevel = zoomLevel,
                isDarkStyle = isDarkStyle,
                allowUserZoom = allowUserZoom,
                onZoomChangedByUser = onZoomChangedByUser,
                modifier = Modifier.fillMaxSize()
            )
            Icon(
                imageVector = Icons.Filled.LocationOn,
                contentDescription = "Tagged location pin",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(38.dp)
                    .padding(bottom = 12.dp)
            )
            PreviewAttributionPill(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(8.dp)
            )
        }
        return
    }

    val context = LocalContext.current
    val currentOnZoomChanged by rememberUpdatedState(onZoomChangedByUser)

    val mapView = remember {
        val options = MapLibreMapOptions.createFromAttributes(context)
            .textureMode(true)
        MapView(context, options).apply {
            onCreate(null)
            onStart()
            onResume()
        }
    }
    var mapRef by remember { mutableStateOf<MapLibreMap?>(null) }

    DisposableEffect(mapView) {
        onDispose {
            mapView.onPause()
            mapView.onStop()
            mapView.onDestroy()
        }
    }

    LaunchedEffect(mapRef, point, zoomLevel) {
        val map = mapRef ?: return@LaunchedEffect
        val currentZoom = map.cameraPosition.zoom
        val currentTarget = map.cameraPosition.target
        val needsMove = currentTarget == null ||
            abs(currentTarget.latitude - point.latitude) > 1e-6 ||
            abs(currentTarget.longitude - point.longitude) > 1e-6 ||
            abs(currentZoom - zoomLevel) > 0.05
        if (needsMove) {
            map.moveCamera(
                CameraUpdateFactory.newCameraPosition(
                    CameraPosition.Builder()
                        .target(LatLng(point.latitude, point.longitude))
                        .zoom(zoomLevel)
                        .build()
                )
            )
        }
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
    ) {
        AndroidView(
            factory = {
                mapView.apply {
                    getMapAsync { map ->
                        map.uiSettings.isLogoEnabled = false
                        map.uiSettings.isAttributionEnabled = false
                        map.uiSettings.isCompassEnabled = false
                        map.uiSettings.isRotateGesturesEnabled = false
                        map.uiSettings.isTiltGesturesEnabled = false
                        map.uiSettings.isScrollGesturesEnabled = false
                        map.uiSettings.isZoomGesturesEnabled = allowUserZoom
                        map.uiSettings.isDoubleTapGesturesEnabled = allowUserZoom

                        map.moveCamera(
                            CameraUpdateFactory.newCameraPosition(
                                CameraPosition.Builder()
                                    .target(LatLng(point.latitude, point.longitude))
                                    .zoom(zoomLevel)
                                    .build()
                            )
                        )

                        if (allowUserZoom) {
                            map.addOnCameraIdleListener {
                                val z = map.cameraPosition.zoom
                                currentOnZoomChanged?.invoke(z)
                            }
                        }

                        map.setStyle(Style.Builder().fromUri(styleUri))
                        mapRef = map
                    }
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        Icon(
            imageVector = Icons.Filled.LocationOn,
            contentDescription = "Tagged location pin",
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .align(Alignment.Center)
                .size(38.dp)
                .padding(bottom = 12.dp)
        )

        PreviewAttributionPill(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(8.dp)
        )
    }
}

/**
 * TextureView-backed MapLibre map displaying a recorded GPS track polyline with Start & End markers.
 */
@Composable
fun EmbeddedTrackMapPreview(
    points: List<TrackPoint>,
    waypoints: List<TrackWaypoint> = emptyList(),
    styleUri: String,
    modifier: Modifier = Modifier
) {
    if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.N_MR1) {
        val isDarkStyle = styleUri.endsWith("/dark") || styleUri.endsWith("/fiord")
        Box(
            modifier = modifier
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
        ) {
            LegacyEmbeddedTrackPreview(
                points = points,
                waypoints = waypoints,
                isDarkStyle = isDarkStyle,
                modifier = Modifier.fillMaxSize()
            )
            PreviewAttributionPill(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(8.dp)
            )
        }
        return
    }

    val context = LocalContext.current
    val mapView = remember {
        val options = MapLibreMapOptions.createFromAttributes(context)
            .textureMode(true)
        MapView(context, options).apply {
            onCreate(null)
            onStart()
            onResume()
        }
    }

    DisposableEffect(mapView) {
        onDispose {
            mapView.onPause()
            mapView.onStop()
            mapView.onDestroy()
        }
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
    ) {
        AndroidView(
            factory = {
                mapView.apply {
                    getMapAsync { map ->
                        map.uiSettings.isLogoEnabled = false
                        map.uiSettings.isAttributionEnabled = false
                        map.uiSettings.isCompassEnabled = false
                        map.uiSettings.isTiltGesturesEnabled = false

                        fitCameraToTrack(map, points)

                        map.setStyle(Style.Builder().fromUri(styleUri)) { style ->
                            drawTrackLayers(style, points, waypoints)
                            fitCameraToTrack(map, points)
                        }
                    }
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        PreviewAttributionPill(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(8.dp)
        )
    }
}

@Composable
fun LocalPhotoImage(
    file: File,
    contentDescription: String?,
    maxDimensionPx: Int = 512,
    contentScale: ContentScale = ContentScale.Crop,
    modifier: Modifier = Modifier
) {
    val bitmap by produceState<ImageBitmap?>(initialValue = null, key1 = file.absolutePath, key2 = maxDimensionPx) {
        value = withContext(Dispatchers.IO) {
            decodeScaledBitmap(file, maxDimensionPx)?.asImageBitmap()
        }
    }

    val loaded = bitmap
    if (loaded != null) {
        Image(
            bitmap = loaded,
            contentDescription = contentDescription,
            contentScale = contentScale,
            modifier = modifier
        )
    } else {
        Box(
            modifier = modifier.background(MaterialTheme.colorScheme.surfaceVariant)
        )
    }
}

@Composable
private fun PreviewAttributionPill(modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
        modifier = modifier
    ) {
        Text(
            text = "© OpenStreetMap · OpenFreeMap",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
        )
    }
}

private fun fitCameraToTrack(map: MapLibreMap, points: List<TrackPoint>) {
    if (points.isEmpty()) return
    if (points.size == 1) {
        val only = points.first()
        map.moveCamera(
            CameraUpdateFactory.newCameraPosition(
                CameraPosition.Builder()
                    .target(LatLng(only.latitude, only.longitude))
                    .zoom(16.0)
                    .build()
            )
        )
        return
    }

    var minLat = Double.POSITIVE_INFINITY
    var maxLat = Double.NEGATIVE_INFINITY
    var minLon = Double.POSITIVE_INFINITY
    var maxLon = Double.NEGATIVE_INFINITY
    for (p in points) {
        if (p.latitude < minLat) minLat = p.latitude
        if (p.latitude > maxLat) maxLat = p.latitude
        if (p.longitude < minLon) minLon = p.longitude
        if (p.longitude > maxLon) maxLon = p.longitude
    }

    val latSpan = max(maxLat - minLat, 0.0015)
    val lonSpan = max(maxLon - minLon, 0.0015)
    val bounds = LatLngBounds.from(
        (maxLat + latSpan * 0.12).coerceIn(-85.0, 85.0),
        (maxLon + lonSpan * 0.12).coerceIn(-180.0, 180.0),
        (minLat - latSpan * 0.12).coerceIn(-85.0, 85.0),
        (minLon - lonSpan * 0.12).coerceIn(-180.0, 180.0)
    )
    map.moveCamera(CameraUpdateFactory.newLatLngBounds(bounds, 48))
}

private fun drawTrackLayers(style: Style, points: List<TrackPoint>, waypoints: List<TrackWaypoint>) {
    if (points.isEmpty()) return
    if (points.size >= 2) {
        val linePoints = points.map { Point.fromLngLat(it.longitude, it.latitude) }
        val lineFc = FeatureCollection.fromFeature(Feature.fromGeometry(LineString.fromLngLats(linePoints)))
        style.addSource(GeoJsonSource(PREVIEW_TRACK_SOURCE_ID, lineFc))
        style.addLayer(
            LineLayer(PREVIEW_TRACK_CASING_ID, PREVIEW_TRACK_SOURCE_ID).withProperties(
                lineColor(AndroidColor.WHITE),
                lineWidth(8f),
                lineCap(Property.LINE_CAP_ROUND),
                lineJoin(Property.LINE_JOIN_ROUND)
            )
        )
        style.addLayer(
            LineLayer(PREVIEW_TRACK_LINE_ID, PREVIEW_TRACK_SOURCE_ID).withProperties(
                lineColor(AndroidColor.parseColor("#D94E2A")),
                lineWidth(4.8f),
                lineCap(Property.LINE_CAP_ROUND),
                lineJoin(Property.LINE_JOIN_ROUND)
            )
        )
    }

    val startFeature = Feature.fromGeometry(
        Point.fromLngLat(points.first().longitude, points.first().latitude)
    )
    style.addSource(GeoJsonSource(PREVIEW_START_SOURCE_ID, FeatureCollection.fromFeature(startFeature)))
    style.addLayer(
        CircleLayer(PREVIEW_START_LAYER_ID, PREVIEW_START_SOURCE_ID).withProperties(
            circleColor(AndroidColor.parseColor("#1D8348")),
            circleRadius(7f),
            circleStrokeWidth(2.5f),
            circleStrokeColor(AndroidColor.WHITE)
        )
    )

    if (points.size >= 2) {
        val endFeature = Feature.fromGeometry(
            Point.fromLngLat(points.last().longitude, points.last().latitude)
        )
        style.addSource(GeoJsonSource(PREVIEW_END_SOURCE_ID, FeatureCollection.fromFeature(endFeature)))
        style.addLayer(
            CircleLayer(PREVIEW_END_LAYER_ID, PREVIEW_END_SOURCE_ID).withProperties(
                circleColor(AndroidColor.parseColor("#C0392B")),
                circleRadius(7f),
                circleStrokeWidth(2.5f),
                circleStrokeColor(AndroidColor.WHITE)
            )
        )
    }

    if (waypoints.isNotEmpty()) {
        val wpFeatures = waypoints.map { wp ->
            Feature.fromGeometry(Point.fromLngLat(wp.point.longitude, wp.point.latitude))
        }
        style.addSource(GeoJsonSource(PREVIEW_WAYPOINTS_SOURCE_ID, FeatureCollection.fromFeatures(wpFeatures)))
        style.addLayer(
            CircleLayer(PREVIEW_WAYPOINTS_LAYER_ID, PREVIEW_WAYPOINTS_SOURCE_ID).withProperties(
                circleColor(AndroidColor.parseColor("#7B1FA2")),
                circleRadius(6.5f),
                circleStrokeWidth(2.2f),
                circleStrokeColor(AndroidColor.WHITE)
            )
        )
    }
}

private fun decodeScaledBitmap(file: File, maxDim: Int): Bitmap? {
    if (!file.isFile) return null
    return try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        val longest = max(bounds.outWidth, bounds.outHeight)
        if (longest <= 0) return null
        var sample = 1
        while (longest / (sample * 2) >= maxDim) {
            sample *= 2
        }
        BitmapFactory.decodeFile(
            file.absolutePath,
            BitmapFactory.Options().apply { inSampleSize = sample }
        )
    } catch (_: Exception) {
        null
    }
}
