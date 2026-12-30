package io.github.askjer.mygpslocation.location

import io.github.askjer.mygpslocation.model.GeoPoint
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Generates realistic, bounded GPS coordinate jitter around a target coordinate.
 */
object GpsJitterGenerator {
    private const val METERS_PER_DEGREE_LAT = 111_320.0

    fun applyJitter(
        base: GeoPoint,
        jitterRadiusMeters: Float,
        random: Random = Random.Default
    ): GeoPoint {
        if (jitterRadiusMeters <= 0f || !jitterRadiusMeters.isFinite()) {
            return base
        }

        // Uniform random distribution across a disk of radius jitterRadiusMeters
        val distanceMeters = jitterRadiusMeters.toDouble() * sqrt(random.nextDouble())
        val angleRad = 2.0 * PI * random.nextDouble()

        val deltaNorthMeters = distanceMeters * cos(angleRad)
        val deltaEastMeters = distanceMeters * sin(angleRad)

        val deltaLat = deltaNorthMeters / METERS_PER_DEGREE_LAT
        val cosLat = cos(Math.toRadians(base.latitude)).coerceAtLeast(0.01)
        val deltaLon = deltaEastMeters / (METERS_PER_DEGREE_LAT * cosLat)

        val newLat = (base.latitude + deltaLat).coerceIn(-90.0, 90.0)
        val newLon = normalizeLongitude(base.longitude + deltaLon)

        return GeoPoint(latitude = newLat, longitude = newLon)
    }

    fun applyAltitudeJitter(
        baseAltitudeMeters: Double,
        jitterRadiusMeters: Float,
        random: Random = Random.Default
    ): Double {
        if (jitterRadiusMeters <= 0f || !jitterRadiusMeters.isFinite()) {
            return baseAltitudeMeters
        }
        val maxAltitudeDrift = (jitterRadiusMeters.toDouble() * 0.15).coerceIn(0.1, 1.5)
        val delta = (random.nextDouble() * 2.0 - 1.0) * maxAltitudeDrift
        return baseAltitudeMeters + delta
    }

    private fun normalizeLongitude(lon: Double): Double {
        var normalized = lon
        while (normalized > 180.0) normalized -= 360.0
        while (normalized < -180.0) normalized += 360.0
        return normalized
    }
}
