package io.github.askjer.mygpslocation.model

import kotlinx.serialization.Serializable
import java.net.URLEncoder
import java.util.Locale
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.sqrt

enum class CoordinateFormat(
    val id: String,
    val displayName: String
) {
    DECIMAL("decimal", "Decimal (DD)"),
    DMS("dms", "Degrees (DMS)");

    companion object {
        fun fromId(id: String?): CoordinateFormat {
            return entries.firstOrNull { it.id == id } ?: DECIMAL
        }
    }
}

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

    fun formatDms(): String {
        return "${toDms(latitude, posHemisphere = 'N', negHemisphere = 'S')}, ${toDms(longitude, posHemisphere = 'E', negHemisphere = 'W')}"
    }

    fun format(format: CoordinateFormat, decimals: Int = 5): String {
        return when (format) {
            CoordinateFormat.DECIMAL -> formatCoordinates(decimals)
            CoordinateFormat.DMS -> formatDms()
        }
    }

    fun toGeoUri(label: String? = null): String {
        val latStr = String.format(Locale.US, "%.6f", latitude)
        val lonStr = String.format(Locale.US, "%.6f", longitude)
        val cleanedLabel = label?.trim()?.takeIf { it.isNotEmpty() }
        return if (cleanedLabel != null) {
            val encoded = URLEncoder.encode(cleanedLabel, "UTF-8")
            "geo:$latStr,$lonStr?q=$latStr,$lonStr($encoded)"
        } else {
            "geo:$latStr,$lonStr?q=$latStr,$lonStr"
        }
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

    private fun toDms(value: Double, posHemisphere: Char, negHemisphere: Char): String {
        val hemisphere = if (value >= 0.0) posHemisphere else negHemisphere
        val absVal = abs(value)
        val degrees = floor(absVal).toInt()
        val minutesFull = (absVal - degrees) * 60.0
        val minutes = floor(minutesFull).toInt()
        val seconds = (minutesFull - minutes) * 60.0
        return String.format(Locale.US, "%d°%02d'%04.1f\"%c", degrees, minutes, seconds, hemisphere)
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
