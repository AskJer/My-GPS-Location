package io.github.askjer.mygpslocation.model

import kotlinx.serialization.Serializable

@Serializable
data class TrackPoint(
    val latitude: Double,
    val longitude: Double,
    val altitudeMeters: Double? = null,
    val accuracyMeters: Float? = null,
    val speedMps: Float? = null,
    val timestampMs: Long
) {
    fun toGeoPoint(): GeoPoint = GeoPoint(latitude = latitude, longitude = longitude)
}

@Serializable
data class TrackWaypoint(
    val id: String,
    val title: String,
    val notes: String = "",
    val point: GeoPoint,
    val altitudeMeters: Double? = null,
    val photoFileName: String? = null,
    val timestampMs: Long
)

@Serializable
data class TrackingLog(
    val id: String,
    val title: String,
    val notes: String = "",
    val startedAtMs: Long,
    val endedAtMs: Long,
    val pausedDurationMs: Long = 0L,
    val points: List<TrackPoint>,
    val waypoints: List<TrackWaypoint> = emptyList(),
    val totalDistanceMeters: Double,
    val mapSnapshotFileName: String? = null
) {
    val durationMs: Long
        get() = (endedAtMs - startedAtMs - pausedDurationMs).coerceAtLeast(0L)

    val averageSpeedMps: Float
        get() {
            val seconds = durationMs / 1000.0
            return if (seconds > 0.5 && totalDistanceMeters > 0.0) {
                (totalDistanceMeters / seconds).toFloat()
            } else {
                0f
            }
        }

    val maxSpeedMps: Float
        get() = points.mapNotNull { it.speedMps }.maxOrNull() ?: 0f

    val minAltitudeMeters: Double?
        get() = points.mapNotNull { it.altitudeMeters }.minOrNull()

    val maxAltitudeMeters: Double?
        get() = points.mapNotNull { it.altitudeMeters }.maxOrNull()
}

@Serializable
data class LocationTagPhoto(
    val id: String,
    val fileName: String,
    val caption: String = "",
    val capturedAtMs: Long
)

@Serializable
data class LocationTagRecord(
    val id: String,
    val title: String,
    val addressSubtitle: String = "",
    val notes: String = "",
    val point: GeoPoint,
    val altitudeMeters: Double? = null,
    val accuracyMeters: Float? = null,
    val mapZoomLevel: Double = DEFAULT_TAG_ZOOM,
    val mapStyleId: String = MapStyleOption.LIBERTY.id,
    val photos: List<LocationTagPhoto> = emptyList(),
    val mapSnapshotFileName: String? = null,
    val createdAtMs: Long,
    val updatedAtMs: Long
) {
    companion object {
        const val MIN_TAG_ZOOM = 2.0
        const val MAX_TAG_ZOOM = 19.0
        const val DEFAULT_TAG_ZOOM = 16.0
    }
}
