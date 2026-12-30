package io.github.askjer.mygpslocation.gpx

import io.github.askjer.mygpslocation.model.GeoPoint

data class GpxWaypoint(
    val point: GeoPoint,
    val elevationMeters: Double? = null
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
}

data class RouteSample(
    val point: GeoPoint,
    val elevationMeters: Double?,
    val bearingDegrees: Float,
    val distanceTraveledMeters: Double,
    val progressFraction: Float,
    val isFinished: Boolean
)
