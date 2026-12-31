package io.github.askjer.mygpslocation.gpx

import io.github.askjer.mygpslocation.model.GeoPoint

data class GpxWaypoint(
    val point: GeoPoint,
    val elevationMeters: Double? = null,
    val timestampMs: Long? = null
)

data class GpxRoute(
    val name: String,
    val waypoints: List<GpxWaypoint>,
    val totalDistanceMeters: Double
) {
    val startPoint: GeoPoint
        get() = waypoints.first().point

    val endPoint: GeoPoint
        get() = waypoints.last().point

    val totalDurationMs: Long
        get() {
            if (waypoints.size < 2) return 0L
            val first = waypoints.first().timestampMs ?: return 0L
            val last = waypoints.last().timestampMs ?: return 0L
            return if (last > first && waypoints.all { it.timestampMs != null }) {
                last - first
            } else {
                0L
            }
        }

    val hasOriginalTiming: Boolean
        get() = totalDurationMs > 0L
}

data class RouteSample(
    val point: GeoPoint,
    val elevationMeters: Double?,
    val bearingDegrees: Float,
    val distanceTraveledMeters: Double,
    val progressFraction: Float,
    val isFinished: Boolean,
    val speedMps: Float? = null,
    val elapsedTimeMs: Long? = null
)
