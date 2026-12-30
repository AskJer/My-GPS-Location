package io.github.askjer.mygpslocation.location

import io.github.askjer.mygpslocation.model.GeoPoint
import java.util.Locale
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

enum class MovementSpeedPreset(
    val label: String,
    val speedMps: Float
) {
    WALK("Walk", 1.4f),
    RUN("Run", 3.5f),
    BIKE("Bike", 6.0f),
    DRIVE("Drive", 15.0f)
}

/**
 * Pure spherical geometry helpers for virtual joystick movement and GPX route playback.
 */
object GeoMovementMath {
    private const val EARTH_RADIUS_METERS = 6_371_000.0

    /**
     * Moves [origin] along a great-circle path by [distanceMeters] in direction [bearingDegrees]
     * (0 = North, 90 = East, 180 = South, 270 = West).
     */
    fun moveByMeters(
        origin: GeoPoint,
        distanceMeters: Double,
        bearingDegrees: Double
    ): GeoPoint {
        if (distanceMeters <= 0.0 || !distanceMeters.isFinite() || !origin.isValid()) {
            return origin
        }

        val angularDistance = distanceMeters / EARTH_RADIUS_METERS
        val bearingRad = Math.toRadians(bearingDegrees)
        val lat1 = Math.toRadians(origin.latitude)
        val lon1 = Math.toRadians(origin.longitude)

        val sinLat1 = sin(lat1)
        val cosLat1 = cos(lat1)
        val sinAd = sin(angularDistance)
        val cosAd = cos(angularDistance)

        val sinLat2 = (sinLat1 * cosAd + cosLat1 * sinAd * cos(bearingRad)).coerceIn(-1.0, 1.0)
        val lat2 = asin(sinLat2)
        val lon2 = lon1 + atan2(
            sin(bearingRad) * sinAd * cosLat1,
            cosAd - sinLat1 * sinLat2
        )

        val newLat = Math.toDegrees(lat2).coerceIn(-90.0, 90.0)
        val newLon = normalizeLongitude(Math.toDegrees(lon2))
        return GeoPoint(latitude = newLat, longitude = newLon)
    }

    /**
     * Computes initial forward azimuth in degrees [0, 360) from [from] to [to].
     */
    fun bearingBetween(from: GeoPoint, to: GeoPoint): Float {
        if (from == to) return 0f
        val lat1 = Math.toRadians(from.latitude)
        val lat2 = Math.toRadians(to.latitude)
        val dLon = Math.toRadians(to.longitude - from.longitude)

        val y = sin(dLon) * cos(lat2)
        val x = cos(lat1) * sin(lat2) - sin(lat1) * cos(lat2) * cos(dLon)
        return normalizeBearing(Math.toDegrees(atan2(y, x)))
    }

    /**
     * Converts normalized joystick axes ([east] in [-1, 1], [north] in [-1, 1])
     * into compass bearing degrees [0, 360) where North = 0 and East = 90.
     */
    fun bearingFromJoystick(east: Float, north: Float): Float {
        if (hypot(east.toDouble(), north.toDouble()) < 1e-5) return 0f
        val angleRad = atan2(east.toDouble(), north.toDouble())
        return normalizeBearing(Math.toDegrees(angleRad))
    }

    fun normalizeBearing(degrees: Double): Float {
        val mod = ((degrees % 360.0) + 360.0) % 360.0
        return mod.toFloat()
    }

    fun cardinalDirection(bearingDegrees: Float): String {
        val dirs = arrayOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")
        val index = (((bearingDegrees % 360f) + 360f) % 360f / 45f).roundToInt() % 8
        return dirs[index]
    }

    fun formatDistance(meters: Double): String {
        return if (meters >= 1000.0) {
            String.format(Locale.US, "%.2f km", meters / 1000.0)
        } else {
            String.format(Locale.US, "%.0f m", meters)
        }
    }

    fun formatSpeed(speedMps: Float): String {
        val kmh = speedMps * 3.6f
        return String.format(Locale.US, "%.1f m/s (%.0f km/h)", speedMps, kmh)
    }

    private fun normalizeLongitude(lon: Double): Double {
        var result = lon
        while (result > 180.0) result -= 360.0
        while (result < -180.0) result += 360.0
        return result
    }
}
