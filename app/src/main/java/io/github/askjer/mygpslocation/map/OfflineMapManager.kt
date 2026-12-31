package io.github.askjer.mygpslocation.map

import android.content.Context
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.offline.OfflineManager
import org.maplibre.android.offline.OfflineRegion
import org.maplibre.android.offline.OfflineRegionError
import org.maplibre.android.offline.OfflineRegionStatus
import org.maplibre.android.offline.OfflineTilePyramidRegionDefinition
import kotlin.coroutines.resume
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.tan

data class ViewportBounds(
    val north: Double,
    val south: Double,
    val east: Double,
    val west: Double
) {
    fun toLatLngBounds(): LatLngBounds {
        return LatLngBounds.from(
            north.coerceIn(-85.0, 85.0),
            east.coerceIn(-180.0, 180.0),
            south.coerceIn(-85.0, 85.0),
            west.coerceIn(-180.0, 180.0)
        )
    }
}

data class OfflineRegionSummary(
    val id: Long,
    val name: String,
    val styleUrl: String,
    val minZoom: Double,
    val maxZoom: Double,
    val completedResources: Long,
    val requiredResources: Long,
    val sizeBytes: Long,
    val isComplete: Boolean
)

/**
 * Manages MapLibre Native offline map packs while enforcing OpenFreeMap's mobile
 * fair-use guideline (<= 3,000 tiles per download).
 */
object OfflineMapManager {

    const val OPENFREEMAP_MAX_TILES_PER_DOWNLOAD = 3_000L

    /**
     * Estimates Web Mercator vector tile count across [minZoom]..[maxZoom] for [bounds].
     */
    fun estimateTileCount(
        bounds: ViewportBounds,
        minZoom: Int,
        maxZoom: Int
    ): Long {
        val lo = minZoom.coerceIn(0, 18)
        val hi = maxZoom.coerceIn(lo, 18)
        val north = bounds.north.coerceIn(-85.05, 85.05)
        val south = bounds.south.coerceIn(-85.05, 85.05)
        val west = bounds.west.coerceIn(-180.0, 180.0)
        val east = bounds.east.coerceIn(-180.0, 180.0)

        var total = 0L
        for (z in lo..hi) {
            val n = 2.0.pow(z)
            val xMin = lonToTileX(west, n)
            val xMax = lonToTileX(east, n)
            val yMin = latToTileY(north, n)
            val yMax = latToTileY(south, n)
            val dx = (xMax - xMin + 1L).coerceAtLeast(1L)
            val dy = (yMax - yMin + 1L).coerceAtLeast(1L)
            total += dx * dy
            if (total > 100_000L) return total
        }
        return total
    }

    suspend fun listRegions(context: Context): List<OfflineRegionSummary> =
        withContext(Dispatchers.Main.immediate) {
            if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.N_MR1) {
                return@withContext emptyList()
            }
            val manager = OfflineManager.getInstance(context.applicationContext)
            val regions = suspendCancellableCoroutine<Array<OfflineRegion>> { cont ->
                manager.listOfflineRegions(object : OfflineManager.ListOfflineRegionsCallback {
                    override fun onList(offlineRegions: Array<OfflineRegion>?) {
                        if (cont.isActive) cont.resume(offlineRegions ?: emptyArray())
                    }

                    override fun onError(error: String) {
                        if (cont.isActive) cont.resume(emptyArray())
                    }
                })
            }

            regions.map { region ->
                val status = getRegionStatus(region)
                val def = region.definition as? OfflineTilePyramidRegionDefinition
                OfflineRegionSummary(
                    id = region.id,
                    name = decodeRegionName(region.metadata),
                    styleUrl = def?.styleURL.orEmpty(),
                    minZoom = def?.minZoom ?: 0.0,
                    maxZoom = def?.maxZoom ?: 0.0,
                    completedResources = status?.completedResourceCount ?: 0L,
                    requiredResources = status?.requiredResourceCount ?: 0L,
                    sizeBytes = status?.completedResourceSize ?: 0L,
                    isComplete = status?.isComplete ?: false
                )
            }
        }

    fun startDownload(
        context: Context,
        name: String,
        bounds: ViewportBounds,
        styleUri: String,
        minZoom: Int,
        maxZoom: Int,
        onProgress: (completed: Long, required: Long) -> Unit,
        onComplete: () -> Unit,
        onError: (String) -> Unit
    ) {
        if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.N_MR1) {
            onError("Offline vector packs require Android 8.0 or newer; Android 7 automatically caches viewed street tiles.")
            return
        }
        val estimated = estimateTileCount(bounds, minZoom, maxZoom)
        if (estimated > OPENFREEMAP_MAX_TILES_PER_DOWNLOAD) {
            onError(
                "Estimated $estimated tiles exceeds OpenFreeMap's $OPENFREEMAP_MAX_TILES_PER_DOWNLOAD-tile limit. Zoom in closer or lower Max Zoom."
            )
            return
        }

        val appCtx = context.applicationContext
        val manager = OfflineManager.getInstance(appCtx)
        val definition = OfflineTilePyramidRegionDefinition(
            styleUri,
            bounds.toLatLngBounds(),
            minZoom.toDouble(),
            maxZoom.toDouble(),
            appCtx.resources.displayMetrics.density
        )
        val metadata = JSONObject().apply {
            put("name", name.trim().ifEmpty { "Offline Region" })
        }.toString().toByteArray(Charsets.UTF_8)

        manager.createOfflineRegion(
            definition,
            metadata,
            object : OfflineManager.CreateOfflineRegionCallback {
                override fun onCreate(offlineRegion: OfflineRegion) {
                    offlineRegion.setObserver(object : OfflineRegion.OfflineRegionObserver {
                        override fun onStatusChanged(status: OfflineRegionStatus) {
                            onProgress(status.completedResourceCount, status.requiredResourceCount)
                            if (status.isComplete) {
                                offlineRegion.setDownloadState(OfflineRegion.STATE_INACTIVE)
                                onComplete()
                            }
                        }

                        override fun onError(error: OfflineRegionError) {
                            offlineRegion.setDownloadState(OfflineRegion.STATE_INACTIVE)
                            onError(error.message.ifBlank { error.reason })
                        }

                        override fun mapboxTileCountLimitExceeded(limit: Long) {
                            offlineRegion.setDownloadState(OfflineRegion.STATE_INACTIVE)
                            onError("Tile limit exceeded ($limit tiles).")
                        }
                    })
                    offlineRegion.setDownloadState(OfflineRegion.STATE_ACTIVE)
                }

                override fun onError(error: String) {
                    onError(error)
                }
            }
        )
    }

    suspend fun deleteRegion(context: Context, regionId: Long): Boolean =
        withContext(Dispatchers.Main.immediate) {
            if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.N_MR1) {
                return@withContext false
            }
            val manager = OfflineManager.getInstance(context.applicationContext)
            val regions = suspendCancellableCoroutine<Array<OfflineRegion>> { cont ->
                manager.listOfflineRegions(object : OfflineManager.ListOfflineRegionsCallback {
                    override fun onList(offlineRegions: Array<OfflineRegion>?) {
                        if (cont.isActive) cont.resume(offlineRegions ?: emptyArray())
                    }

                    override fun onError(error: String) {
                        if (cont.isActive) cont.resume(emptyArray())
                    }
                })
            }
            val target = regions.firstOrNull { it.id == regionId } ?: return@withContext false
            suspendCancellableCoroutine { cont ->
                target.delete(object : OfflineRegion.OfflineRegionDeleteCallback {
                    override fun onDelete() {
                        if (cont.isActive) cont.resume(true)
                    }

                    override fun onError(error: String) {
                        if (cont.isActive) cont.resume(false)
                    }
                })
            }
        }

    private suspend fun getRegionStatus(region: OfflineRegion): OfflineRegionStatus? =
        suspendCancellableCoroutine { cont ->
            region.getStatus(object : OfflineRegion.OfflineRegionStatusCallback {
                override fun onStatus(status: OfflineRegionStatus?) {
                    if (cont.isActive) cont.resume(status)
                }

                override fun onError(error: String?) {
                    if (cont.isActive) cont.resume(null)
                }
            })
        }

    private fun decodeRegionName(metadata: ByteArray?): String {
        if (metadata == null || metadata.isEmpty()) return "Offline Region"
        return try {
            val obj = JSONObject(String(metadata, Charsets.UTF_8))
            obj.optString("name", "Offline Region").ifBlank { "Offline Region" }
        } catch (_: Exception) {
            "Offline Region"
        }
    }

    private fun lonToTileX(lon: Double, n: Double): Long {
        return floor((lon + 180.0) / 360.0 * n).toLong().coerceIn(0L, n.toLong() - 1L)
    }

    private fun latToTileY(lat: Double, n: Double): Long {
        val rad = Math.toRadians(lat)
        val y = (1.0 - ln(tan(rad) + 1.0 / cos(rad)) / PI) / 2.0 * n
        return floor(y).toLong().coerceIn(0L, n.toLong() - 1L)
    }
}
