package io.github.askjer.mygpslocation.ui.components

import android.graphics.Color as AndroidColor
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.github.askjer.mygpslocation.gpx.GpxRoute
import io.github.askjer.mygpslocation.model.GeoPoint
import io.github.askjer.mygpslocation.model.LocationTagRecord
import io.github.askjer.mygpslocation.model.TrackPoint
import io.github.askjer.mygpslocation.ui.CameraMoveRequest
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory.circleColor
import org.maplibre.android.style.layers.PropertyFactory.circleOpacity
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

private const val GPX_ROUTE_SOURCE_ID = "gpx-route-source"
private const val GPX_ROUTE_CASING_LAYER_ID = "gpx-route-casing-layer"
private const val GPX_ROUTE_LINE_LAYER_ID = "gpx-route-line-layer"
private const val GPX_ENDPOINTS_SOURCE_ID = "gpx-endpoints-source"
private const val GPX_ENDPOINTS_LAYER_ID = "gpx-endpoints-layer"

private const val LIVE_TRACK_SOURCE_ID = "live-gps-track-source"
private const val LIVE_TRACK_CASING_LAYER_ID = "live-gps-track-casing-layer"
private const val LIVE_TRACK_LINE_LAYER_ID = "live-gps-track-line-layer"

private const val TAGGED_LOCATIONS_SOURCE_ID = "tagged-locations-source"
private const val TAGGED_LOCATIONS_LAYER_ID = "tagged-locations-layer"

private const val REAL_LOCATION_SOURCE_ID = "real-device-location-source"
private const val REAL_LOCATION_HALO_LAYER_ID = "real-device-location-halo-layer"
private const val REAL_LOCATION_DOT_LAYER_ID = "real-device-location-dot-layer"

private const val ACTIVE_MOCK_SOURCE_ID = "active-mock-location-source"
private const val ACTIVE_MOCK_HALO_LAYER_ID = "active-mock-location-halo-layer"
private const val ACTIVE_MOCK_DOT_LAYER_ID = "active-mock-location-dot-layer"

@Composable
fun MapLibreView(
    styleUri: String,
    cameraMoveEvent: CameraMoveRequest?,
    realDeviceLocation: GeoPoint?,
    activeMockLocation: GeoPoint?,
    loadedGpxRoute: GpxRoute?,
    liveTrackingPoints: List<TrackPoint>,
    taggedLocations: List<LocationTagRecord>,
    isMocking: Boolean,
    showCenterPin: Boolean,
    onCameraSettled: (point: GeoPoint, zoom: Double, userGesture: Boolean) -> Unit,
    onMapTapped: (point: GeoPoint) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val currentOnCameraSettled by rememberUpdatedState(onCameraSettled)
    val currentOnMapTapped by rememberUpdatedState(onMapTapped)
    val currentRealLocation by rememberUpdatedState(realDeviceLocation)
    val currentActiveMock by rememberUpdatedState(activeMockLocation)
    val currentGpxRoute by rememberUpdatedState(loadedGpxRoute)
    val currentLiveTrack by rememberUpdatedState(liveTrackingPoints)
    val currentTags by rememberUpdatedState(taggedLocations)

    val mapView = remember {
        MapView(context).apply {
            onCreate(null)
        }
    }

    var mapLibreMap by remember { mutableStateOf<MapLibreMap?>(null) }
    var loadedStyleUri by remember { mutableStateOf<String?>(null) }
    var lastMoveReasonWasGesture by remember { mutableStateOf(false) }

    DisposableEffect(lifecycleOwner, mapView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> mapView.onStart()
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                Lifecycle.Event.ON_STOP -> mapView.onStop()
                Lifecycle.Event.ON_DESTROY -> mapView.onDestroy()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)

        val currentState = lifecycleOwner.lifecycle.currentState
        if (currentState.isAtLeast(Lifecycle.State.STARTED)) {
            mapView.onStart()
        }
        if (currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            mapView.onResume()
        }

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            mapView.onPause()
            mapView.onStop()
            mapView.onDestroy()
        }
    }

    LaunchedEffect(mapLibreMap, styleUri) {
        val map = mapLibreMap ?: return@LaunchedEffect
        if (loadedStyleUri == styleUri) return@LaunchedEffect
        loadedStyleUri = styleUri
        map.setStyle(Style.Builder().fromUri(styleUri)) { style ->
            ensureOverlayLayers(style)
            updateGpxRouteOverlay(style, currentGpxRoute)
            updateLiveTrackOverlay(style, currentLiveTrack)
            updateTaggedLocationsOverlay(style, currentTags)
            updateGeoJsonPoint(style, REAL_LOCATION_SOURCE_ID, currentRealLocation)
            updateGeoJsonPoint(style, ACTIVE_MOCK_SOURCE_ID, currentActiveMock)
        }
    }

    LaunchedEffect(
        mapLibreMap,
        realDeviceLocation,
        activeMockLocation,
        loadedGpxRoute,
        liveTrackingPoints,
        taggedLocations
    ) {
        val style = mapLibreMap?.style ?: return@LaunchedEffect
        if (!style.isFullyLoaded) return@LaunchedEffect
        ensureOverlayLayers(style)
        updateGpxRouteOverlay(style, loadedGpxRoute)
        updateLiveTrackOverlay(style, liveTrackingPoints)
        updateTaggedLocationsOverlay(style, taggedLocations)
        updateGeoJsonPoint(style, REAL_LOCATION_SOURCE_ID, realDeviceLocation)
        updateGeoJsonPoint(style, ACTIVE_MOCK_SOURCE_ID, activeMockLocation)
    }

    LaunchedEffect(mapLibreMap, cameraMoveEvent?.requestId) {
        val map = mapLibreMap ?: return@LaunchedEffect
        val move = cameraMoveEvent ?: return@LaunchedEffect
        lastMoveReasonWasGesture = false

        val targetZoom = move.zoom ?: map.cameraPosition.zoom.coerceAtLeast(14.5)
        val cameraPosition = CameraPosition.Builder()
            .target(LatLng(move.target.latitude, move.target.longitude))
            .zoom(targetZoom)
            .build()
        val update = CameraUpdateFactory.newCameraPosition(cameraPosition)
        if (move.animate) {
            map.animateCamera(update, move.durationMs)
        } else {
            map.moveCamera(update)
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        AndroidView(
            factory = {
                mapView.apply {
                    getMapAsync { map ->
                        map.uiSettings.isLogoEnabled = false
                        // Attribution is prominently rendered in Compose so it is never hidden by the bottom card.
                        map.uiSettings.isAttributionEnabled = false
                        map.uiSettings.isCompassEnabled = true
                        map.uiSettings.setCompassMargins(16, 220, 16, 16)

                        map.addOnCameraMoveStartedListener { reason ->
                            lastMoveReasonWasGesture =
                                reason == MapLibreMap.OnCameraMoveStartedListener.REASON_API_GESTURE
                        }

                        map.addOnCameraIdleListener {
                            val center = map.cameraPosition.target ?: return@addOnCameraIdleListener
                            val zoom = map.cameraPosition.zoom
                            val point = GeoPoint(center.latitude, center.longitude)
                            if (point.isValid()) {
                                val wasGesture = lastMoveReasonWasGesture
                                lastMoveReasonWasGesture = false
                                currentOnCameraSettled(point, zoom, wasGesture)
                            }
                        }

                        map.addOnMapClickListener { latLng ->
                            val tapped = GeoPoint(latLng.latitude, latLng.longitude)
                            if (tapped.isValid()) {
                                currentOnMapTapped(tapped)
                            }
                            true
                        }

                        mapLibreMap = map
                    }
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        if (showCenterPin) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.align(Alignment.Center)
            ) {
                Icon(
                    imageVector = Icons.Outlined.MyLocation,
                    contentDescription = null,
                    tint = if (isMocking) {
                        MaterialTheme.colorScheme.secondary.copy(alpha = 0.75f)
                    } else {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)
                    },
                    modifier = Modifier.size(22.dp)
                )
                Icon(
                    imageVector = Icons.Filled.LocationOn,
                    contentDescription = "Selected target pin",
                    tint = if (isMocking) {
                        Color(0xFF1D8348)
                    } else {
                        MaterialTheme.colorScheme.primary
                    },
                    modifier = Modifier
                        .size(40.dp)
                        .offset(y = (-18).dp)
                )
            }
        }
    }
}

private fun ensureOverlayLayers(style: Style) {
    if (style.getSource(GPX_ROUTE_SOURCE_ID) == null) {
        style.addSource(GeoJsonSource(GPX_ROUTE_SOURCE_ID, FeatureCollection.fromFeatures(emptyList())))
        style.addLayer(
            LineLayer(GPX_ROUTE_CASING_LAYER_ID, GPX_ROUTE_SOURCE_ID).withProperties(
                lineColor(AndroidColor.WHITE),
                lineWidth(7.5f),
                lineCap(Property.LINE_CAP_ROUND),
                lineJoin(Property.LINE_JOIN_ROUND)
            )
        )
        style.addLayer(
            LineLayer(GPX_ROUTE_LINE_LAYER_ID, GPX_ROUTE_SOURCE_ID).withProperties(
                lineColor(AndroidColor.parseColor("#0B5F7A")),
                lineWidth(4.5f),
                lineCap(Property.LINE_CAP_ROUND),
                lineJoin(Property.LINE_JOIN_ROUND)
            )
        )
    }

    if (style.getSource(GPX_ENDPOINTS_SOURCE_ID) == null) {
        style.addSource(GeoJsonSource(GPX_ENDPOINTS_SOURCE_ID, FeatureCollection.fromFeatures(emptyList())))
        style.addLayer(
            CircleLayer(GPX_ENDPOINTS_LAYER_ID, GPX_ENDPOINTS_SOURCE_ID).withProperties(
                circleColor(AndroidColor.parseColor("#0B5F7A")),
                circleRadius(5.5f),
                circleStrokeWidth(2f),
                circleStrokeColor(AndroidColor.WHITE)
            )
        )
    }

    if (style.getSource(LIVE_TRACK_SOURCE_ID) == null) {
        style.addSource(GeoJsonSource(LIVE_TRACK_SOURCE_ID, FeatureCollection.fromFeatures(emptyList())))
        style.addLayer(
            LineLayer(LIVE_TRACK_CASING_LAYER_ID, LIVE_TRACK_SOURCE_ID).withProperties(
                lineColor(AndroidColor.WHITE),
                lineWidth(8.5f),
                lineCap(Property.LINE_CAP_ROUND),
                lineJoin(Property.LINE_JOIN_ROUND)
            )
        )
        style.addLayer(
            LineLayer(LIVE_TRACK_LINE_LAYER_ID, LIVE_TRACK_SOURCE_ID).withProperties(
                lineColor(AndroidColor.parseColor("#D94E2A")),
                lineWidth(5.0f),
                lineCap(Property.LINE_CAP_ROUND),
                lineJoin(Property.LINE_JOIN_ROUND)
            )
        )
    }

    if (style.getSource(TAGGED_LOCATIONS_SOURCE_ID) == null) {
        style.addSource(GeoJsonSource(TAGGED_LOCATIONS_SOURCE_ID, FeatureCollection.fromFeatures(emptyList())))
        style.addLayer(
            CircleLayer(TAGGED_LOCATIONS_LAYER_ID, TAGGED_LOCATIONS_SOURCE_ID).withProperties(
                circleColor(AndroidColor.parseColor("#7B1FA2")),
                circleRadius(6.5f),
                circleStrokeWidth(2.2f),
                circleStrokeColor(AndroidColor.WHITE)
            )
        )
    }

    if (style.getSource(REAL_LOCATION_SOURCE_ID) == null) {
        style.addSource(GeoJsonSource(REAL_LOCATION_SOURCE_ID, FeatureCollection.fromFeatures(emptyList())))
        style.addLayer(
            CircleLayer(REAL_LOCATION_HALO_LAYER_ID, REAL_LOCATION_SOURCE_ID).withProperties(
                circleColor(AndroidColor.parseColor("#1A73E8")),
                circleOpacity(0.22f),
                circleRadius(18f)
            )
        )
        style.addLayer(
            CircleLayer(REAL_LOCATION_DOT_LAYER_ID, REAL_LOCATION_SOURCE_ID).withProperties(
                circleColor(AndroidColor.parseColor("#1A73E8")),
                circleRadius(7f),
                circleStrokeWidth(2.5f),
                circleStrokeColor(AndroidColor.WHITE)
            )
        )
    }

    if (style.getSource(ACTIVE_MOCK_SOURCE_ID) == null) {
        style.addSource(GeoJsonSource(ACTIVE_MOCK_SOURCE_ID, FeatureCollection.fromFeatures(emptyList())))
        style.addLayer(
            CircleLayer(ACTIVE_MOCK_HALO_LAYER_ID, ACTIVE_MOCK_SOURCE_ID).withProperties(
                circleColor(AndroidColor.parseColor("#1D8348")),
                circleOpacity(0.26f),
                circleRadius(22f)
            )
        )
        style.addLayer(
            CircleLayer(ACTIVE_MOCK_DOT_LAYER_ID, ACTIVE_MOCK_SOURCE_ID).withProperties(
                circleColor(AndroidColor.parseColor("#1D8348")),
                circleRadius(8.5f),
                circleStrokeWidth(2.5f),
                circleStrokeColor(AndroidColor.WHITE)
            )
        )
    }
}

private fun updateGpxRouteOverlay(style: Style, route: GpxRoute?) {
    val lineSource = style.getSourceAs<GeoJsonSource>(GPX_ROUTE_SOURCE_ID)
    val endpointsSource = style.getSourceAs<GeoJsonSource>(GPX_ENDPOINTS_SOURCE_ID)

    if (route == null || route.waypoints.size < 2) {
        lineSource?.setGeoJson(FeatureCollection.fromFeatures(emptyList()))
        endpointsSource?.setGeoJson(FeatureCollection.fromFeatures(emptyList()))
        return
    }

    val linePoints = route.waypoints.map { wp ->
        Point.fromLngLat(wp.point.longitude, wp.point.latitude)
    }
    lineSource?.setGeoJson(
        FeatureCollection.fromFeature(Feature.fromGeometry(LineString.fromLngLats(linePoints)))
    )

    val endpoints = listOf(
        Feature.fromGeometry(Point.fromLngLat(route.startPoint.longitude, route.startPoint.latitude)),
        Feature.fromGeometry(Point.fromLngLat(route.endPoint.longitude, route.endPoint.latitude))
    )
    endpointsSource?.setGeoJson(FeatureCollection.fromFeatures(endpoints))
}

private fun updateLiveTrackOverlay(style: Style, points: List<TrackPoint>) {
    val source = style.getSourceAs<GeoJsonSource>(LIVE_TRACK_SOURCE_ID) ?: return
    if (points.size < 2) {
        source.setGeoJson(FeatureCollection.fromFeatures(emptyList()))
        return
    }
    val linePoints = points.map { Point.fromLngLat(it.longitude, it.latitude) }
    source.setGeoJson(
        FeatureCollection.fromFeature(Feature.fromGeometry(LineString.fromLngLats(linePoints)))
    )
}

private fun updateTaggedLocationsOverlay(style: Style, tags: List<LocationTagRecord>) {
    val source = style.getSourceAs<GeoJsonSource>(TAGGED_LOCATIONS_SOURCE_ID) ?: return
    val features = tags.mapNotNull { tag ->
        if (tag.point.isValid()) {
            Feature.fromGeometry(Point.fromLngLat(tag.point.longitude, tag.point.latitude))
        } else {
            null
        }
    }
    source.setGeoJson(FeatureCollection.fromFeatures(features))
}

private fun updateGeoJsonPoint(style: Style, sourceId: String, point: GeoPoint?) {
    val source = style.getSourceAs<GeoJsonSource>(sourceId) ?: return
    val features = if (point != null && point.isValid()) {
        listOf(Feature.fromGeometry(Point.fromLngLat(point.longitude, point.latitude)))
    } else {
        emptyList()
    }
    source.setGeoJson(FeatureCollection.fromFeatures(features))
}
