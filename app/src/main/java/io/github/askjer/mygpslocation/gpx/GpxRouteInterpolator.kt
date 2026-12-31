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
    private val relativeTimesMs: LongArray?
    private val segmentBearings: FloatArray

    init {
        val count = route.waypoints.size
        cumulativeDistances = DoubleArray(count)
        var running = 0.0
        for (i in 1 until count) {
            running += route.waypoints[i - 1].point.distanceMetersTo(route.waypoints[i].point)
            cumulativeDistances[i] = running
        }

        // Preserve non-zero forward bearing across stationary pause segments.
        segmentBearings = FloatArray(maxOf(0, count - 1))
        var lastBearing = 0f
        for (i in 0 until count - 1) {
            val start = route.waypoints[i].point
            val end = route.waypoints[i + 1].point
            if (start.distanceMetersTo(end) >= 0.1) {
                lastBearing = GeoMovementMath.bearingBetween(start, end)
            }
            segmentBearings[i] = lastBearing
        }
        // Backfill leading stationary segments with the first real movement bearing.
        val firstMovingBearing = segmentBearings.indices
            .firstOrNull { i ->
                route.waypoints[i].point.distanceMetersTo(route.waypoints[i + 1].point) >= 0.1
            }
            ?.let { segmentBearings[it] } ?: 0f
        for (i in 0 until count - 1) {
            if (route.waypoints[i].point.distanceMetersTo(route.waypoints[i + 1].point) >= 0.1) break
            segmentBearings[i] = firstMovingBearing
        }

        relativeTimesMs = if (route.hasOriginalTiming) {
            val startMs = route.waypoints.first().timestampMs!!
            val arr = LongArray(count)
            var lastRel = 0L
            for (i in 0 until count) {
                val rel = (route.waypoints[i].timestampMs!! - startMs).coerceAtLeast(lastRel)
                arr[i] = rel
                lastRel = rel
            }
            if (arr.last() > 0L) arr else null
        } else {
            null
        }
    }

    val totalDistanceMeters: Double
        get() = cumulativeDistances.lastOrNull() ?: 0.0

    val hasOriginalTiming: Boolean
        get() = relativeTimesMs != null

    val totalDurationMs: Long
        get() = relativeTimesMs?.lastOrNull() ?: 0L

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
        val elapsedMs = relativeTimesMs?.let { times ->
            val segStartTime = times[segmentIndex]
            val segEndTime = times[segmentIndex + 1]
            segStartTime + ((segEndTime - segStartTime) * fraction).toLong()
        }

        return interpolateSegment(
            segmentIndex = segmentIndex,
            startWp = startWp,
            endWp = endWp,
            fraction = fraction,
            distanceTraveledMeters = effectiveDistance,
            progressFraction = (effectiveDistance / total).toFloat().coerceIn(0f, 1f),
            isFinished = finished,
            speedMps = null,
            elapsedTimeMs = elapsedMs
        )
    }

    /**
     * Samples position, elevation, bearing, and segment speed at [elapsedMs] using
     * original recorded timestamp deltas (preserving stops and variable speeds).
     * Falls back to distance sampling if the route lacks timestamps.
     */
    fun sampleAtElapsedMs(elapsedMs: Long, loop: Boolean): RouteSample {
        val times = relativeTimesMs ?: return sampleAt(0.0, loop = loop)
        val waypoints = route.waypoints
        val totalMs = times.last()
        if (waypoints.size < 2 || totalMs <= 0L) {
            val first = waypoints.first()
            return RouteSample(
                point = first.point,
                elevationMeters = first.elevationMeters,
                bearingDegrees = 0f,
                distanceTraveledMeters = 0.0,
                progressFraction = 1f,
                isFinished = !loop,
                speedMps = 0f,
                elapsedTimeMs = 0L
            )
        }

        val effectiveElapsedMs: Long
        val finished: Boolean
        if (loop) {
            val wrapped = elapsedMs % totalMs
            effectiveElapsedMs = if (wrapped < 0L) wrapped + totalMs else wrapped
            finished = false
        } else {
            effectiveElapsedMs = elapsedMs.coerceIn(0L, totalMs)
            finished = elapsedMs >= totalMs
        }

        var low = 0
        var high = times.lastIndex - 1
        var segmentIndex = 0
        while (low <= high) {
            val mid = (low + high) ushr 1
            if (times[mid] <= effectiveElapsedMs) {
                segmentIndex = mid
                low = mid + 1
            } else {
                high = mid - 1
            }
        }

        val startWp = waypoints[segmentIndex]
        val endWp = waypoints[segmentIndex + 1]
        val segStartTime = times[segmentIndex]
        val segEndTime = times[segmentIndex + 1]
        val segDtMs = segEndTime - segStartTime
        val fraction = if (segDtMs <= 0L) {
            1.0
        } else {
            ((effectiveElapsedMs - segStartTime).toDouble() / segDtMs.toDouble()).coerceIn(0.0, 1.0)
        }

        val segStartDist = cumulativeDistances[segmentIndex]
        val segLength = (cumulativeDistances[segmentIndex + 1] - segStartDist).coerceAtLeast(0.0)
        val distanceTraveled = segStartDist + segLength * fraction
        val segSpeedMps = if (finished || segDtMs <= 0L || segLength < 0.1) {
            0f
        } else {
            (segLength / (segDtMs / 1000.0)).toFloat().coerceAtLeast(0f)
        }

        return interpolateSegment(
            segmentIndex = segmentIndex,
            startWp = startWp,
            endWp = endWp,
            fraction = fraction,
            distanceTraveledMeters = distanceTraveled,
            progressFraction = (effectiveElapsedMs.toDouble() / totalMs.toDouble()).toFloat().coerceIn(0f, 1f),
            isFinished = finished,
            speedMps = segSpeedMps,
            elapsedTimeMs = effectiveElapsedMs
        )
    }

    /**
     * Estimates the elapsed timestamp corresponding to [distanceMeters] so toggling
     * from Constant Speed to Original Timing mid-route continues near the same position.
     */
    fun estimateElapsedMsForDistance(distanceMeters: Double): Long {
        val times = relativeTimesMs ?: return 0L
        val totalDist = totalDistanceMeters
        if (totalDist <= 0.0 || times.size < 2) return 0L
        val clamped = distanceMeters.coerceIn(0.0, totalDist)
        var low = 0
        var high = cumulativeDistances.lastIndex - 1
        var segmentIndex = 0
        while (low <= high) {
            val mid = (low + high) ushr 1
            if (cumulativeDistances[mid] <= clamped) {
                segmentIndex = mid
                low = mid + 1
            } else {
                high = mid - 1
            }
        }
        val segStartDist = cumulativeDistances[segmentIndex]
        val segLength = cumulativeDistances[segmentIndex + 1] - segStartDist
        val fraction = if (segLength <= 1e-6) 0.0 else ((clamped - segStartDist) / segLength).coerceIn(0.0, 1.0)
        val startTime = times[segmentIndex]
        val endTime = times[segmentIndex + 1]
        return startTime + ((endTime - startTime) * fraction).toLong()
    }

    private fun interpolateSegment(
        segmentIndex: Int,
        startWp: GpxWaypoint,
        endWp: GpxWaypoint,
        fraction: Double,
        distanceTraveledMeters: Double,
        progressFraction: Float,
        isFinished: Boolean,
        speedMps: Float?,
        elapsedTimeMs: Long?
    ): RouteSample {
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
            bearingDegrees = segmentBearings.getOrElse(segmentIndex) { 0f },
            distanceTraveledMeters = distanceTraveledMeters,
            progressFraction = progressFraction,
            isFinished = isFinished,
            speedMps = speedMps,
            elapsedTimeMs = elapsedTimeMs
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
