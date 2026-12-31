package io.github.askjer.mygpslocation.map

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Build
import io.github.askjer.mygpslocation.model.GeoPoint
import io.github.askjer.mygpslocation.model.TrackPoint
import io.github.askjer.mygpslocation.model.TrackWaypoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.Style
import org.maplibre.android.snapshotter.MapSnapshot
import org.maplibre.android.snapshotter.MapSnapshotter
import kotlin.coroutines.resume
import kotlin.math.max

/**
 * Generates headless raster map snapshots using MapLibre Native's [MapSnapshotter]
 * and overlays pins, recorded GPS paths, and OpenStreetMap attribution directly onto the image
 * for self-contained offline HTML exports.
 */
object MapSnapshotGenerator {

    private const val SNAPSHOT_TIMEOUT_MS = 14_000L

    suspend fun captureLocationTagSnapshot(
        context: Context,
        point: GeoPoint,
        zoomLevel: Double,
        styleUri: String,
        widthPx: Int = 960,
        heightPx: Int = 600
    ): Bitmap? {
        if (!point.isValid() || Build.VERSION.SDK_INT <= Build.VERSION_CODES.N_MR1) return null
        val options = MapSnapshotter.Options(widthPx, heightPx)
            .withStyleBuilder(Style.Builder().fromUri(styleUri))
            .withCameraPosition(
                CameraPosition.Builder()
                    .target(LatLng(point.latitude, point.longitude))
                    .zoom(zoomLevel)
                    .build()
            )
            .withLogo(false)

        return renderSnapshot(context.applicationContext, options) { snapshot, canvas ->
            val pt = snapshot.pixelForLatLng(LatLng(point.latitude, point.longitude))
            drawLocationPin(canvas, pt.x, pt.y)
            drawAttributionBadge(canvas, widthPx.toFloat(), heightPx.toFloat())
        }
    }

    suspend fun captureTrackingLogSnapshot(
        context: Context,
        points: List<TrackPoint>,
        waypoints: List<TrackWaypoint> = emptyList(),
        styleUri: String,
        widthPx: Int = 1080,
        heightPx: Int = 680
    ): Bitmap? {
        if (points.isEmpty() || Build.VERSION.SDK_INT <= Build.VERSION_CODES.N_MR1) return null

        val options = MapSnapshotter.Options(widthPx, heightPx)
            .withStyleBuilder(Style.Builder().fromUri(styleUri))
            .withLogo(false)

        if (points.size == 1) {
            val only = points.first()
            options.withCameraPosition(
                CameraPosition.Builder()
                    .target(LatLng(only.latitude, only.longitude))
                    .zoom(16.0)
                    .build()
            )
        } else {
            val bounds = computePaddedBounds(points)
            options.withRegion(bounds)
        }

        return renderSnapshot(context.applicationContext, options) { snapshot, canvas ->
            if (points.size >= 2) {
                val path = Path()
                points.forEachIndexed { index, trackPoint ->
                    val px = snapshot.pixelForLatLng(LatLng(trackPoint.latitude, trackPoint.longitude))
                    if (index == 0) path.moveTo(px.x, px.y) else path.lineTo(px.x, px.y)
                }

                val casingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    color = Color.WHITE
                    strokeWidth = 11f
                    strokeCap = Paint.Cap.ROUND
                    strokeJoin = Paint.Join.ROUND
                }
                val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    color = Color.parseColor("#D94E2A")
                    strokeWidth = 6.5f
                    strokeCap = Paint.Cap.ROUND
                    strokeJoin = Paint.Join.ROUND
                }
                canvas.drawPath(path, casingPaint)
                canvas.drawPath(path, linePaint)
            }

            val startPt = snapshot.pixelForLatLng(
                LatLng(points.first().latitude, points.first().longitude)
            )
            drawEndpointMarker(canvas, startPt.x, startPt.y, Color.parseColor("#1D8348"), "S")

            if (points.size >= 2) {
                val endPt = snapshot.pixelForLatLng(
                    LatLng(points.last().latitude, points.last().longitude)
                )
                drawEndpointMarker(canvas, endPt.x, endPt.y, Color.parseColor("#C0392B"), "E")
            }

            waypoints.forEachIndexed { idx, wp ->
                val wpPt = snapshot.pixelForLatLng(
                    LatLng(wp.point.latitude, wp.point.longitude)
                )
                drawEndpointMarker(
                    canvas,
                    wpPt.x,
                    wpPt.y,
                    Color.parseColor("#7B1FA2"),
                    (idx + 1).toString()
                )
            }

            drawAttributionBadge(canvas, widthPx.toFloat(), heightPx.toFloat())
        }
    }

    private suspend fun renderSnapshot(
        appContext: Context,
        options: MapSnapshotter.Options,
        overlayDrawer: (MapSnapshot, Canvas) -> Unit
    ): Bitmap? = withTimeoutOrNull(SNAPSHOT_TIMEOUT_MS) {
        withContext(Dispatchers.Main.immediate) {
            suspendCancellableCoroutine { continuation ->
                val snapshotter = MapSnapshotter(appContext, options)
                continuation.invokeOnCancellation {
                    try {
                        snapshotter.cancel()
                    } catch (_: Exception) {
                    }
                }
                try {
                    snapshotter.start(
                        { snapshot ->
                            if (!continuation.isActive) return@start
                            val mutable = snapshot.bitmap.copy(Bitmap.Config.ARGB_8888, true)
                            val canvas = Canvas(mutable)
                            overlayDrawer(snapshot, canvas)
                            continuation.resume(mutable)
                        },
                        { _ ->
                            if (continuation.isActive) {
                                continuation.resume(null)
                            }
                        }
                    )
                } catch (_: Exception) {
                    if (continuation.isActive) {
                        continuation.resume(null)
                    }
                }
            }
        }
    }

    private fun computePaddedBounds(points: List<TrackPoint>): LatLngBounds {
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

        val latSpan = max(maxLat - minLat, 0.0022)
        val lonSpan = max(maxLon - minLon, 0.0022)
        val latPad = latSpan * 0.22
        val lonPad = lonSpan * 0.22

        val south = (minLat - latPad).coerceIn(-85.0, 85.0)
        val north = (maxLat + latPad).coerceIn(-85.0, 85.0)
        val west = (minLon - lonPad).coerceIn(-180.0, 180.0)
        val east = (maxLon + lonPad).coerceIn(-180.0, 180.0)

        return LatLngBounds.from(north, east, south, west)
    }

    private fun drawLocationPin(canvas: Canvas, x: Float, y: Float) {
        val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(65, 11, 95, 122)
            style = Paint.Style.FILL
        }
        canvas.drawCircle(x, y, 28f, haloPaint)

        val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(70, 0, 0, 0)
            style = Paint.Style.FILL
        }
        canvas.drawOval(RectF(x - 14f, y - 5f, x + 14f, y + 6f), shadowPaint)

        val pinPath = Path().apply {
            moveTo(x, y)
            cubicTo(x - 22f, y - 22f, x - 24f, y - 46f, x, y - 56f)
            cubicTo(x + 24f, y - 46f, x + 22f, y - 22f, x, y)
            close()
        }
        val pinFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0B5F7A")
            style = Paint.Style.FILL
        }
        val pinStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.STROKE
            strokeWidth = 3.5f
        }
        canvas.drawPath(pinPath, pinFill)
        canvas.drawPath(pinPath, pinStroke)

        val centerDot = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.FILL
        }
        canvas.drawCircle(x, y - 34f, 8.5f, centerDot)
    }

    private fun drawEndpointMarker(canvas: Canvas, x: Float, y: Float, fillColor: Int, label: String) {
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.FILL
        }
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = fillColor
            style = Paint.Style.FILL
        }
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 18f
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.CENTER
        }
        canvas.drawCircle(x, y, 16f, strokePaint)
        canvas.drawCircle(x, y, 13f, fillPaint)
        val yOffset = (textPaint.descent() + textPaint.ascent()) / 2f
        canvas.drawText(label, x, y - yOffset, textPaint)
    }

    private fun drawAttributionBadge(canvas: Canvas, width: Float, height: Float) {
        val text = "© OpenStreetMap contributors · OpenFreeMap"
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1F2933")
            textSize = 20f
            typeface = Typeface.DEFAULT
        }
        val textWidth = textPaint.measureText(text)
        val padH = 14f
        val padV = 8f
        val boxHeight = 32f
        val left = 14f
        val top = height - boxHeight - 14f
        val rect = RectF(left, top, left + textWidth + padH * 2, top + boxHeight)

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(220, 255, 255, 255)
            style = Paint.Style.FILL
        }
        canvas.drawRoundRect(rect, 8f, 8f, bgPaint)
        canvas.drawText(text, left + padH, rect.bottom - padV - 1f, textPaint)
    }
}
