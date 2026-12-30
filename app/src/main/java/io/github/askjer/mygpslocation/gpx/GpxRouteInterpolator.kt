package io.github.askjer.mygpslocation.gpx

import io.github.askjer.mygpslocation.location.GeoMovementMath
import io.github.askjer.mygpslocation.model.GeoPoint

/**
 * Samples smoothly interpolated coordinates, elevation, and forward bearing along a [GpxRoute].
 */
class GpxRouteInterpolator(
    val route: GpxRoute
) {
    private val cumulativeDistances: DoubleArray

    init {
        val count = route.waypoints.size
        cumulativeDistances = DoubleArray(count)
        var running = 0.0
        for (i in 1 until count) {
            running += route.waypoints[i - 1].point.distanceMetersTo(route.waypoints[i].point)
            cumulativeDistances[i] = running
        }
    }

    val totalDistanceMeters: Double
        get() = cumulativeDistances.lastOrNull() ?: 0.0

    fun sampleAt(distanceMeters: Double, loop: Boolean): RouteSample {
        val waypoints = route.waypoints
        val total = totalDistanceMeters
        if (waypoints.size < 2 || total <= 0.0) {
            val first = waypoints.first()
            return RouteSample(
                point = first.point,
                elevationMeters = first.elevationMeters,
                bearingDegrees = 0f,
                distanceTraveledMeters = 0.0,
                progressFraction = 1f,
                isFinished = !loop
            )
        }

        val effectiveDistance: Double
        val finished: Boolean
        if (loop) {
            val wrapped = distanceMeters % total
            effectiveDistance = if (wrapped < 0.0) wrapped + total else wrapped
            finished = false
        } else {
            effectiveDistance = distanceMeters.coerceIn(0.0, total)
            finished = distanceMeters >= total
        }

        // Locate segment index i such that cumulativeDistances[i] <= effectiveDistance <= cumulativeDistances[i+1]
        var low = 0
        var high = cumulativeDistances.lastIndex - 1
        var segmentIndex = 0
        while (low <= high) {
            val mid = (low + high) ushr 1
            if (cumulativeDistances[mid] <= effectiveDistance) {
                segmentIndex = mid
                low = mid + 1
            } else {
                high = mid - 1
            }
        }

        val startWp = waypoints[segmentIndex]
        val endWp = waypoints[segmentIndex + 1]
        val segStartDist = cumulativeDistances[segmentIndex]
        val segLength = (cumulativeDistances[segmentIndex + 1] - segStartDist).coerceAtLeast(1e-6)
        val fraction = ((effectiveDistance - segStartDist) / segLength).coerceIn(0.0, 1.0)

        val bearing = GeoMovementMath.bearingBetween(startWp.point, endWp.point)
        val interpolatedPoint = GeoPoint(
            latitude = startWp.point.latitude + (endWp.point.latitude - startWp.point.latitude) * fraction,
            longitude = interpolateLongitude(startWp.point.longitude, endWp.point.longitude, fraction)
        )

        val interpolatedElevation = when {
            startWp.elevationMeters != null && endWp.elevationMeters != null ->
                startWp.elevationMeters + (endWp.elevationMeters - startWp.elevationMeters) * fraction
            startWp.elevationMeters != null -> startWp.elevationMeters
            else -> endWp.elevationMeters
        }

        return RouteSample(
            point = interpolatedPoint,
            elevationMeters = interpolatedElevation,
            bearingDegrees = bearing,
            distanceTraveledMeters = effectiveDistance,
            progressFraction = (effectiveDistance / total).toFloat().coerceIn(0f, 1f),
            isFinished = finished
        )
    }

    private fun interpolateLongitude(lon1: Double, lon2: Double, fraction: Double): Double {
        var delta = lon2 - lon1
        if (delta > 180.0) delta -= 360.0
        if (delta < -180.0) delta += 360.0
        var result = lon1 + delta * fraction
        while (result > 180.0) result -= 360.0
        while (result < -180.0) result += 360.0
        return result
    }
}
