package io.github.askjer.mygpslocation.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import io.github.askjer.mygpslocation.MyGpsLocationApp
import io.github.askjer.mygpslocation.gpx.GpxRoute
import io.github.askjer.mygpslocation.map.ViewportBounds
import io.github.askjer.mygpslocation.model.GeoPoint
import io.github.askjer.mygpslocation.model.LocationTagRecord
import io.github.askjer.mygpslocation.model.TrackPoint
import io.github.askjer.mygpslocation.model.TrackWaypoint
import io.github.askjer.mygpslocation.ui.CameraMoveRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Cache
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.Collections
import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sinh
import kotlin.math.tan

private const val TILE_SIZE_PX = 256.0
private const val MIN_ZOOM = 2.0
private const val MAX_ZOOM = 18.0

private val DarkMapColorFilter = ColorFilter.colorMatrix(
    ColorMatrix(
        floatArrayOf(
            -0.88f, 0f, 0f, 0f, 232f,
            0f, -0.88f, 0f, 0f, 238f,
            0f, 0f, -0.84f, 0f, 245f,
            0f, 0f, 0f, 1f, 0f
        )
    )
)

/**
 * Pure Kotlin/Compose Web Mercator OpenStreetMap tile cache (disk + memory LRU).
 * Used automatically on Android 7.x (API 24-25) so the app avoids legacy Qualcomm Adreno 3xx
 * OpenGL ES / KGSL driver crashes caused by concurrent MapLibre + HWUI GL contexts.
 */
internal object OsmRasterTileStore {
    private val memCache = object : LruCache<String, ImageBitmap>(110) {}
    private val inFlight = Collections.synchronizedSet(mutableSetOf<String>())

    @Volatile
    private var tileClient: OkHttpClient? = null

    private fun getClient(context: Context): OkHttpClient {
        tileClient?.let { return it }
        return synchronized(this) {
            tileClient ?: run {
                val app = context.applicationContext as MyGpsLocationApp
                val cacheDir = File(context.applicationContext.cacheDir, "osm_raster_tiles")
                app.okHttpClient.newBuilder()
                    .cache(Cache(cacheDir, 32L * 1024L * 1024L))
                    .build()
                    .also { tileClient = it }
            }
        }
    }

    fun getCached(z: Int, x: Int, y: Int): ImageBitmap? = memCache.get("$z/$x/$y")

    suspend fun fetchTile(context: Context, z: Int, x: Int, y: Int): ImageBitmap? {
        val key = "$z/$x/$y"
        memCache.get(key)?.let { return it }
        if (!inFlight.add(key)) return null
        return try {
            withContext(Dispatchers.IO) {
                val url = "https://tile.openstreetmap.org/$z/$x/$y.png"
                val request = Request.Builder()
                    .url(url)
                    .header("Accept", "image/png")
                    .get()
                    .build()
                getClient(context).newCall(request).execute().use { resp ->
                    if (!resp.isSuccessful) return@withContext null
                    val bytes = resp.body.bytes()
                    val bmp: Bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                        ?: return@withContext null
                    val img = bmp.asImageBitmap()
                    memCache.put(key, img)
                    img
                }
            }
        } catch (_: Exception) {
            null
        } finally {
            inFlight.remove(key)
        }
    }
}

/**
 * Pure Compose 2D Canvas street map for Android 7.x (API 24-25) devices.
 * Renders OpenStreetMap raster tiles with zero extra OpenGL ES threads or MapLibre native contexts.
 */
@Composable
fun LegacyRasterMapView(
    isDarkStyle: Boolean,
    cameraMoveEvent: CameraMoveRequest?,
    realDeviceLocation: GeoPoint?,
    activeMockLocation: GeoPoint?,
    loadedGpxRoute: GpxRoute?,
    liveTrackingPoints: List<TrackPoint>,
    savedTrackOverlayPoints: List<TrackPoint>,
    drawnRoutePoints: List<GeoPoint>,
    taggedLocations: List<LocationTagRecord>,
    isDrawingRoute: Boolean,
    isMocking: Boolean,
    showCenterPin: Boolean,
    onCameraSettled: (point: GeoPoint, zoom: Double, bounds: ViewportBounds?, userGesture: Boolean) -> Unit,
    onMapTapped: (point: GeoPoint) -> Unit,
    onTagPinTapped: (tagId: String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var centerLat by remember { mutableDoubleStateOf(37.7749) }
    var centerLon by remember { mutableDoubleStateOf(-122.4194) }
    var zoom by remember { mutableDoubleStateOf(13.0) }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    var tileTick by remember { mutableIntStateOf(0) }

    val currentOnCameraSettled by rememberUpdatedState(onCameraSettled)
    val currentOnMapTapped by rememberUpdatedState(onMapTapped)
    val currentOnTagPinTapped by rememberUpdatedState(onTagPinTapped)
    val currentIsDrawingRoute by rememberUpdatedState(isDrawingRoute)
    val currentTags by rememberUpdatedState(taggedLocations)

    LaunchedEffect(cameraMoveEvent?.requestId) {
        val move = cameraMoveEvent ?: return@LaunchedEffect
        centerLat = move.target.latitude.coerceIn(-85.0, 85.0)
        centerLon = move.target.longitude.coerceIn(-180.0, 180.0)
        if (move.zoom != null) {
            zoom = move.zoom.coerceIn(MIN_ZOOM, MAX_ZOOM)
        }
        val bounds = computeBounds(centerLat, centerLon, zoom, canvasSize)
        currentOnCameraSettled(GeoPoint(centerLat, centerLon), zoom, bounds, false)
    }

    LaunchedEffect(canvasSize) {
        if (canvasSize.width > 0 && canvasSize.height > 0) {
            val bounds = computeBounds(centerLat, centerLon, zoom, canvasSize)
            currentOnCameraSettled(GeoPoint(centerLat, centerLon), zoom, bounds, false)
        }
    }

    val tileZ = zoom.roundToInt().coerceIn(2, 18)
    val tileScale = 2.0.pow(zoom - tileZ)
    val renderedTilePx = TILE_SIZE_PX * tileScale

    // Request visible tiles asynchronously whenever camera or size changes
    LaunchedEffect(centerLat, centerLon, tileZ, canvasSize) {
        if (canvasSize.width <= 0 || canvasSize.height <= 0) return@LaunchedEffect
        val maxTile = (1 shl tileZ)
        val cxWorld = lonToWorldX(centerLon, tileZ)
        val cyWorld = latToWorldY(centerLat, tileZ)
        val halfW = (canvasSize.width / 2.0) / tileScale
        val halfH = (canvasSize.height / 2.0) / tileScale

        val minTx = floor((cxWorld - halfW) / TILE_SIZE_PX).toInt() - 1
        val maxTx = floor((cxWorld + halfW) / TILE_SIZE_PX).toInt() + 1
        val minTy = floor((cyWorld - halfH) / TILE_SIZE_PX).toInt().coerceAtLeast(0)
        val maxTy = floor((cyWorld + halfH) / TILE_SIZE_PX).toInt().coerceAtMost(maxTile - 1)

        for (ty in minTy..maxTy) {
            for (txRaw in minTx..maxTx) {
                val tx = ((txRaw % maxTile) + maxTile) % maxTile
                if (OsmRasterTileStore.getCached(tileZ, tx, ty) == null) {
                    scope.launch {
                        if (OsmRasterTileStore.fetchTile(context, tileZ, tx, ty) != null) {
                            tileTick += 1
                        }
                    }
                }
            }
        }
    }

    val bgColor = if (isDarkStyle) Color(0xFF161D24) else Color(0xFFE7ECF0)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(bgColor)
            .onSizeChanged { canvasSize = it }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    var totalPanPx = 0f
                    var didTransform = false
                    val downPos = down.position

                    while (true) {
                        val event = awaitPointerEvent()
                        val pressed = event.changes.any { it.pressed }
                        if (!pressed) break

                        val zoomChange = event.calculateZoom()
                        val panChange = event.calculatePan()

                        if (zoomChange != 1f || panChange != Offset.Zero) {
                            totalPanPx += hypot(panChange.x.toDouble(), panChange.y.toDouble()).toFloat()
                            if (totalPanPx > 10f || kotlin.math.abs(zoomChange - 1f) > 0.015f) {
                                didTransform = true
                                val newZoom = (zoom + ln(zoomChange.toDouble()) / ln(2.0))
                                    .coerceIn(MIN_ZOOM, MAX_ZOOM)
                                val worldSize = TILE_SIZE_PX * 2.0.pow(newZoom)
                                val curWx = lonToNormX(centerLon) * worldSize - panChange.x
                                val curWy = latToNormY(centerLat) * worldSize - panChange.y
                                centerLon = normXToLon(curWx / worldSize)
                                centerLat = normYToLat(curWy / worldSize)
                                zoom = newZoom
                                event.changes.forEach { it.consume() }
                            }
                        }
                    }

                    if (didTransform) {
                        val bounds = computeBounds(centerLat, centerLon, zoom, canvasSize)
                        currentOnCameraSettled(GeoPoint(centerLat, centerLon), zoom, bounds, true)
                    } else if (canvasSize.width > 0 && canvasSize.height > 0) {
                        // Single tap
                        if (!currentIsDrawingRoute) {
                            val hitTag = currentTags.firstOrNull { tag ->
                                val screenPt = geoToScreen(
                                    tag.point.latitude,
                                    tag.point.longitude,
                                    centerLat,
                                    centerLon,
                                    zoom,
                                    canvasSize
                                )
                                hypot(
                                    (screenPt.x - downPos.x).toDouble(),
                                    (screenPt.y - downPos.y).toDouble()
                                ) <= 38.0
                            }
                            if (hitTag != null) {
                                currentOnTagPinTapped(hitTag.id)
                                return@awaitEachGesture
                            }
                        }

                        val tapped = screenToGeo(downPos.x, downPos.y, centerLat, centerLon, zoom, canvasSize)
                        if (tapped.isValid()) {
                            currentOnMapTapped(tapped)
                        }
                    }
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            // Read tileTick to redraw when newly fetched tiles land in cache.
            @Suppress("UNUSED_VARIABLE")
            val redrawTrigger = tileTick

            val w = size.width
            val h = size.height
            if (w <= 0f || h <= 0f) return@Canvas

            val maxTile = (1 shl tileZ)
            val cxWorld = lonToWorldX(centerLon, tileZ)
            val cyWorld = latToWorldY(centerLat, tileZ)
            val halfW = (w / 2.0) / tileScale
            val halfH = (h / 2.0) / tileScale

            val minTx = floor((cxWorld - halfW) / TILE_SIZE_PX).toInt()
            val maxTx = floor((cxWorld + halfW) / TILE_SIZE_PX).toInt()
            val minTy = floor((cyWorld - halfH) / TILE_SIZE_PX).toInt().coerceAtLeast(0)
            val maxTy = floor((cyWorld + halfH) / TILE_SIZE_PX).toInt().coerceAtMost(maxTile - 1)

            val dstSize = IntSize(renderedTilePx.roundToInt() + 1, renderedTilePx.roundToInt() + 1)
            val colorFilter = if (isDarkStyle) DarkMapColorFilter else null

            for (ty in minTy..maxTy) {
                for (txRaw in minTx..maxTx) {
                    val tx = ((txRaw % maxTile) + maxTile) % maxTile
                    val tile = OsmRasterTileStore.getCached(tileZ, tx, ty) ?: continue
                    val left = ((txRaw * TILE_SIZE_PX - cxWorld) * tileScale + w / 2.0).roundToInt()
                    val top = ((ty * TILE_SIZE_PX - cyWorld) * tileScale + h / 2.0).roundToInt()
                    drawImage(
                        image = tile,
                        dstOffset = IntOffset(left, top),
                        dstSize = dstSize,
                        colorFilter = colorFilter
                    )
                }
            }

            val intSize = IntSize(w.roundToInt(), h.roundToInt())

            // Saved track overlay (purple)
            drawGeoPolyline(
                points = savedTrackOverlayPoints.map { it.toGeoPoint() },
                centerLat = centerLat,
                centerLon = centerLon,
                zoom = zoom,
                canvasSize = intSize,
                color = Color(0xFF5E35B1),
                strokeWidthPx = 9f
            )

            // Loaded GPX route (teal)
            loadedGpxRoute?.let { route ->
                drawGeoPolyline(
                    points = route.waypoints.map { it.point },
                    centerLat = centerLat,
                    centerLon = centerLon,
                    zoom = zoom,
                    canvasSize = intSize,
                    color = Color(0xFF0B5F7A),
                    strokeWidthPx = 9f
                )
            }

            // Drawn custom route (orange)
            drawGeoPolyline(
                points = drawnRoutePoints,
                centerLat = centerLat,
                centerLon = centerLon,
                zoom = zoom,
                canvasSize = intSize,
                color = Color(0xFFE67E22),
                strokeWidthPx = 10f
            )
            drawnRoutePoints.forEach { pt ->
                val p = geoToScreen(pt.latitude, pt.longitude, centerLat, centerLon, zoom, intSize)
                drawCircle(Color.White, radius = 12f, center = p)
                drawCircle(Color(0xFFE67E22), radius = 8.5f, center = p)
            }

            // Live GPS tracking path (coral)
            drawGeoPolyline(
                points = liveTrackingPoints.map { it.toGeoPoint() },
                centerLat = centerLat,
                centerLon = centerLon,
                zoom = zoom,
                canvasSize = intSize,
                color = Color(0xFFD94E2A),
                strokeWidthPx = 10f
            )

            // Tagged location pins (purple)
            taggedLocations.forEach { tag ->
                if (tag.point.isValid()) {
                    val p = geoToScreen(tag.point.latitude, tag.point.longitude, centerLat, centerLon, zoom, intSize)
                    drawCircle(Color.White, radius = 14f, center = p)
                    drawCircle(Color(0xFF7B1FA2), radius = 10.5f, center = p)
                }
            }

            // Real device location dot (blue)
            realDeviceLocation?.takeIf { it.isValid() }?.let { loc ->
                val p = geoToScreen(loc.latitude, loc.longitude, centerLat, centerLon, zoom, intSize)
                drawCircle(Color(0x381A73E8), radius = 28f, center = p)
                drawCircle(Color.White, radius = 13f, center = p)
                drawCircle(Color(0xFF1A73E8), radius = 9.5f, center = p)
            }

            // Active mock location dot (green)
            activeMockLocation?.takeIf { it.isValid() }?.let { loc ->
                val p = geoToScreen(loc.latitude, loc.longitude, centerLat, centerLon, zoom, intSize)
                drawCircle(Color(0x421D8348), radius = 34f, center = p)
                drawCircle(Color.White, radius = 15f, center = p)
                drawCircle(Color(0xFF1D8348), radius = 11.5f, center = p)
            }
        }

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
                    tint = if (isMocking) Color(0xFF1D8348) else MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .size(40.dp)
                        .offset(y = (-18).dp)
                )
            }
        }
    }
}

/**
 * Lightweight zero-GL embedded map preview for Location Records and Zoom Prompt on Android 7.x.
 */
@Composable
fun LegacyEmbeddedLocationPreview(
    point: GeoPoint,
    zoomLevel: Double,
    isDarkStyle: Boolean,
    allowUserZoom: Boolean,
    onZoomChangedByUser: ((Double) -> Unit)?,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    var tileTick by remember { mutableIntStateOf(0) }
    val currentOnZoomChanged by rememberUpdatedState(onZoomChangedByUser)
    var localZoom by remember(zoomLevel) { mutableDoubleStateOf(zoomLevel.coerceIn(MIN_ZOOM, MAX_ZOOM)) }

    val tileZ = localZoom.roundToInt().coerceIn(2, 18)
    val tileScale = 2.0.pow(localZoom - tileZ)
    val renderedTilePx = TILE_SIZE_PX * tileScale

    LaunchedEffect(point, tileZ, canvasSize) {
        if (canvasSize.width <= 0 || canvasSize.height <= 0) return@LaunchedEffect
        val maxTile = (1 shl tileZ)
        val cxWorld = lonToWorldX(point.longitude, tileZ)
        val cyWorld = latToWorldY(point.latitude, tileZ)
        val halfW = (canvasSize.width / 2.0) / tileScale
        val halfH = (canvasSize.height / 2.0) / tileScale
        val minTx = floor((cxWorld - halfW) / TILE_SIZE_PX).toInt()
        val maxTx = floor((cxWorld + halfW) / TILE_SIZE_PX).toInt()
        val minTy = floor((cyWorld - halfH) / TILE_SIZE_PX).toInt().coerceAtLeast(0)
        val maxTy = floor((cyWorld + halfH) / TILE_SIZE_PX).toInt().coerceAtMost(maxTile - 1)
        for (ty in minTy..maxTy) {
            for (txRaw in minTx..maxTx) {
                val tx = ((txRaw % maxTile) + maxTile) % maxTile
                if (OsmRasterTileStore.getCached(tileZ, tx, ty) == null) {
                    scope.launch {
                        if (OsmRasterTileStore.fetchTile(context, tileZ, tx, ty) != null) {
                            tileTick += 1
                        }
                    }
                }
            }
        }
    }

    Box(
        modifier = modifier
            .onSizeChanged { canvasSize = it }
            .pointerInput(allowUserZoom) {
                if (!allowUserZoom) return@pointerInput
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    while (true) {
                        val event = awaitPointerEvent()
                        if (event.changes.none { it.pressed }) break
                        val zChange = event.calculateZoom()
                        if (kotlin.math.abs(zChange - 1f) > 0.01f) {
                            val updated = (localZoom + ln(zChange.toDouble()) / ln(2.0)).coerceIn(MIN_ZOOM, MAX_ZOOM)
                            localZoom = updated
                            currentOnZoomChanged?.invoke(updated)
                            event.changes.forEach { it.consume() }
                        }
                    }
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            @Suppress("UNUSED_VARIABLE")
            val trigger = tileTick
            val w = size.width
            val h = size.height
            if (w <= 0f || h <= 0f) return@Canvas

            val maxTile = (1 shl tileZ)
            val cxWorld = lonToWorldX(point.longitude, tileZ)
            val cyWorld = latToWorldY(point.latitude, tileZ)
            val halfW = (w / 2.0) / tileScale
            val halfH = (h / 2.0) / tileScale
            val minTx = floor((cxWorld - halfW) / TILE_SIZE_PX).toInt()
            val maxTx = floor((cxWorld + halfW) / TILE_SIZE_PX).toInt()
            val minTy = floor((cyWorld - halfH) / TILE_SIZE_PX).toInt().coerceAtLeast(0)
            val maxTy = floor((cyWorld + halfH) / TILE_SIZE_PX).toInt().coerceAtMost(maxTile - 1)
            val dstSize = IntSize(renderedTilePx.roundToInt() + 1, renderedTilePx.roundToInt() + 1)
            val colorFilter = if (isDarkStyle) DarkMapColorFilter else null

            for (ty in minTy..maxTy) {
                for (txRaw in minTx..maxTx) {
                    val tx = ((txRaw % maxTile) + maxTile) % maxTile
                    val tile = OsmRasterTileStore.getCached(tileZ, tx, ty) ?: continue
                    val left = ((txRaw * TILE_SIZE_PX - cxWorld) * tileScale + w / 2.0).roundToInt()
                    val top = ((ty * TILE_SIZE_PX - cyWorld) * tileScale + h / 2.0).roundToInt()
                    drawImage(tile, dstOffset = IntOffset(left, top), dstSize = dstSize, colorFilter = colorFilter)
                }
            }
        }
    }
}

/**
 * Lightweight zero-GL embedded track preview for Tracking Logs on Android 7.x.
 */
@Composable
fun LegacyEmbeddedTrackPreview(
    points: List<TrackPoint>,
    waypoints: List<TrackWaypoint>,
    isDarkStyle: Boolean,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    var tileTick by remember { mutableIntStateOf(0) }

    val (centerLat, centerLon, fitZoom) = remember(points, canvasSize) {
        computeTrackCamera(points, canvasSize)
    }

    val tileZ = fitZoom.roundToInt().coerceIn(2, 18)
    val tileScale = 2.0.pow(fitZoom - tileZ)
    val renderedTilePx = TILE_SIZE_PX * tileScale

    LaunchedEffect(centerLat, centerLon, tileZ, canvasSize) {
        if (canvasSize.width <= 0 || canvasSize.height <= 0 || points.isEmpty()) return@LaunchedEffect
        val maxTile = (1 shl tileZ)
        val cxWorld = lonToWorldX(centerLon, tileZ)
        val cyWorld = latToWorldY(centerLat, tileZ)
        val halfW = (canvasSize.width / 2.0) / tileScale
        val halfH = (canvasSize.height / 2.0) / tileScale
        val minTx = floor((cxWorld - halfW) / TILE_SIZE_PX).toInt()
        val maxTx = floor((cxWorld + halfW) / TILE_SIZE_PX).toInt()
        val minTy = floor((cyWorld - halfH) / TILE_SIZE_PX).toInt().coerceAtLeast(0)
        val maxTy = floor((cyWorld + halfH) / TILE_SIZE_PX).toInt().coerceAtMost(maxTile - 1)
        for (ty in minTy..maxTy) {
            for (txRaw in minTx..maxTx) {
                val tx = ((txRaw % maxTile) + maxTile) % maxTile
                if (OsmRasterTileStore.getCached(tileZ, tx, ty) == null) {
                    scope.launch {
                        if (OsmRasterTileStore.fetchTile(context, tileZ, tx, ty) != null) {
                            tileTick += 1
                        }
                    }
                }
            }
        }
    }

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { canvasSize = it }
    ) {
        @Suppress("UNUSED_VARIABLE")
        val trigger = tileTick
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f || points.isEmpty()) return@Canvas

        val maxTile = (1 shl tileZ)
        val cxWorld = lonToWorldX(centerLon, tileZ)
        val cyWorld = latToWorldY(centerLat, tileZ)
        val halfW = (w / 2.0) / tileScale
        val halfH = (h / 2.0) / tileScale
        val minTx = floor((cxWorld - halfW) / TILE_SIZE_PX).toInt()
        val maxTx = floor((cxWorld + halfW) / TILE_SIZE_PX).toInt()
        val minTy = floor((cyWorld - halfH) / TILE_SIZE_PX).toInt().coerceAtLeast(0)
        val maxTy = floor((cyWorld + halfH) / TILE_SIZE_PX).toInt().coerceAtMost(maxTile - 1)
        val dstSize = IntSize(renderedTilePx.roundToInt() + 1, renderedTilePx.roundToInt() + 1)
        val colorFilter = if (isDarkStyle) DarkMapColorFilter else null

        for (ty in minTy..maxTy) {
            for (txRaw in minTx..maxTx) {
                val tx = ((txRaw % maxTile) + maxTile) % maxTile
                val tile = OsmRasterTileStore.getCached(tileZ, tx, ty) ?: continue
                val left = ((txRaw * TILE_SIZE_PX - cxWorld) * tileScale + w / 2.0).roundToInt()
                val top = ((ty * TILE_SIZE_PX - cyWorld) * tileScale + h / 2.0).roundToInt()
                drawImage(tile, dstOffset = IntOffset(left, top), dstSize = dstSize, colorFilter = colorFilter)
            }
        }

        val intSize = IntSize(w.roundToInt(), h.roundToInt())
        drawGeoPolyline(
            points = points.map { it.toGeoPoint() },
            centerLat = centerLat,
            centerLon = centerLon,
            zoom = fitZoom,
            canvasSize = intSize,
            color = Color(0xFFD94E2A),
            strokeWidthPx = 9f
        )

        val start = geoToScreen(points.first().latitude, points.first().longitude, centerLat, centerLon, fitZoom, intSize)
        drawCircle(Color.White, radius = 12f, center = start)
        drawCircle(Color(0xFF1D8348), radius = 9f, center = start)

        if (points.size >= 2) {
            val end = geoToScreen(points.last().latitude, points.last().longitude, centerLat, centerLon, fitZoom, intSize)
            drawCircle(Color.White, radius = 12f, center = end)
            drawCircle(Color(0xFFC0392B), radius = 9f, center = end)
        }

        waypoints.forEach { wp ->
            val p = geoToScreen(wp.point.latitude, wp.point.longitude, centerLat, centerLon, fitZoom, intSize)
            drawCircle(Color.White, radius = 11f, center = p)
            drawCircle(Color(0xFF7B1FA2), radius = 8f, center = p)
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawGeoPolyline(
    points: List<GeoPoint>,
    centerLat: Double,
    centerLon: Double,
    zoom: Double,
    canvasSize: IntSize,
    color: Color,
    strokeWidthPx: Float
) {
    if (points.size < 2) return
    val path = Path()
    points.forEachIndexed { idx, pt ->
        val s = geoToScreen(pt.latitude, pt.longitude, centerLat, centerLon, zoom, canvasSize)
        if (idx == 0) path.moveTo(s.x, s.y) else path.lineTo(s.x, s.y)
    }
    drawPath(
        path = path,
        color = Color.White,
        style = Stroke(width = strokeWidthPx + 5f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
    drawPath(
        path = path,
        color = color,
        style = Stroke(width = strokeWidthPx, cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
}

private fun computeTrackCamera(points: List<TrackPoint>, size: IntSize): Triple<Double, Double, Double> {
    if (points.isEmpty()) return Triple(0.0, 0.0, 2.0)
    if (points.size == 1) return Triple(points[0].latitude, points[0].longitude, 16.0)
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
    val cLat = (minLat + maxLat) / 2.0
    val cLon = (minLon + maxLon) / 2.0
    val w = max(size.width, 300).toDouble() * 0.72
    val h = max(size.height, 200).toDouble() * 0.72
    val dx = max(lonToNormX(maxLon) - lonToNormX(minLon), 1e-6)
    val dy = max(latToNormY(minLat) - latToNormY(maxLat), 1e-6)
    val zx = ln(w / (TILE_SIZE_PX * dx)) / ln(2.0)
    val zy = ln(h / (TILE_SIZE_PX * dy)) / ln(2.0)
    val z = minOf(zx, zy).coerceIn(MIN_ZOOM, 17.0)
    return Triple(cLat, cLon, z)
}

private fun lonToNormX(lon: Double): Double = (lon + 180.0) / 360.0

private fun latToNormY(lat: Double): Double {
    val rad = Math.toRadians(lat.coerceIn(-85.0511, 85.0511))
    return (1.0 - ln(tan(rad) + 1.0 / cos(rad)) / PI) / 2.0
}

private fun normXToLon(nx: Double): Double {
    var lon = nx * 360.0 - 180.0
    while (lon > 180.0) lon -= 360.0
    while (lon < -180.0) lon += 360.0
    return lon
}

private fun normYToLat(ny: Double): Double {
    val clamped = ny.coerceIn(0.0, 1.0)
    val n = PI - 2.0 * PI * clamped
    return Math.toDegrees(atan(sinh(n))).coerceIn(-85.0, 85.0)
}

private fun lonToWorldX(lon: Double, tileZ: Int): Double = lonToNormX(lon) * TILE_SIZE_PX * (1 shl tileZ)
private fun latToWorldY(lat: Double, tileZ: Int): Double = latToNormY(lat) * TILE_SIZE_PX * (1 shl tileZ)

private fun geoToScreen(
    lat: Double,
    lon: Double,
    centerLat: Double,
    centerLon: Double,
    zoom: Double,
    size: IntSize
): Offset {
    val worldSize = TILE_SIZE_PX * 2.0.pow(zoom)
    val x = (lonToNormX(lon) - lonToNormX(centerLon)) * worldSize + size.width / 2.0
    val y = (latToNormY(lat) - latToNormY(centerLat)) * worldSize + size.height / 2.0
    return Offset(x.toFloat(), y.toFloat())
}

private fun screenToGeo(
    sx: Float,
    sy: Float,
    centerLat: Double,
    centerLon: Double,
    zoom: Double,
    size: IntSize
): GeoPoint {
    val worldSize = TILE_SIZE_PX * 2.0.pow(zoom)
    val nx = lonToNormX(centerLon) + (sx - size.width / 2.0) / worldSize
    val ny = latToNormY(centerLat) + (sy - size.height / 2.0) / worldSize
    return GeoPoint(normYToLat(ny), normXToLon(nx))
}

private fun computeBounds(
    centerLat: Double,
    centerLon: Double,
    zoom: Double,
    size: IntSize
): ViewportBounds? {
    if (size.width <= 0 || size.height <= 0) return null
    val nw = screenToGeo(0f, 0f, centerLat, centerLon, zoom, size)
    val se = screenToGeo(size.width.toFloat(), size.height.toFloat(), centerLat, centerLon, zoom, size)
    return ViewportBounds(
        north = nw.latitude,
        south = se.latitude,
        east = se.longitude,
        west = nw.longitude
    )
}
