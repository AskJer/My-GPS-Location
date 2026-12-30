package io.github.askjer.mygpslocation.model

import kotlinx.serialization.Serializable
import java.util.Locale
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

@Serializable
data class GeoPoint(
    val latitude: Double,
    val longitude: Double
) {
    fun isValid(): Boolean {
        return latitude.isFinite() &&
            longitude.isFinite() &&
            latitude in -90.0..90.0 &&
            longitude in -180.0..180.0
    }

    fun formatCoordinates(decimals: Int = 5): String {
        val pattern = "%.${decimals}f, %.${decimals}f"
        return String.format(Locale.US, pattern, latitude, longitude)
    }

    fun distanceMetersTo(other: GeoPoint): Double {
        val earthRadiusMeters = 6_371_000.0
        val dLat = Math.toRadians(other.latitude - latitude)
        val dLon = Math.toRadians(other.longitude - longitude)
        val lat1Rad = Math.toRadians(latitude)
        val lat2Rad = Math.toRadians(other.latitude)

        val a = sin(dLat / 2) * sin(dLat / 2) +
            cos(lat1Rad) * cos(lat2Rad) * sin(dLon / 2) * sin(dLon / 2)
        val c = 2 * atan2(sqrt(a), sqrt(1 - a))
        return earthRadiusMeters * c
    }

    companion object {
        private val COORDINATE_REGEX = Regex(
            """^\s*(-?\d+(?:\.\d+)?)\s*[,;\s]\s*(-?\d+(?:\.\d+)?)\s*$"""
        )

        /**
         * Parses direct coordinate strings such as "37.7749, -122.4194" or "48.8566 2.3522".
         */
        fun parseCoordinates(raw: String): GeoPoint? {
            val match = COORDINATE_REGEX.matchEntire(raw) ?: return null
            val lat = match.groupValues[1].toDoubleOrNull() ?: return null
            val lon = match.groupValues[2].toDoubleOrNull() ?: return null
            val candidate = GeoPoint(lat, lon)
            return candidate.takeIf { it.isValid() }
        }
    }
}
