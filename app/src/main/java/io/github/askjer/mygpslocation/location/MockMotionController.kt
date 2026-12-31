package io.github.askjer.mygpslocation.location

import io.github.askjer.mygpslocation.gpx.GpxRoute
import io.github.askjer.mygpslocation.gpx.GpxRouteInterpolator
import kotlin.math.hypot

data class JoystickInput(
    val east: Float = 0f,
    val north: Float = 0f,
    val maxSpeedMps: Float = MovementSpeedPreset.WALK.speedMps
) {
    val magnitude: Float
        get() = hypot(east.toDouble(), north.toDouble()).toFloat().coerceIn(0f, 1f)

    val isActive: Boolean
        get() = magnitude > 0.05f
}

data class GpxPlaybackControl(
    val route: GpxRoute? = null,
    val interpolator: GpxRouteInterpolator? = null,
    val isPlaying: Boolean = false,
    val isPaused: Boolean = false,
    val isLooping: Boolean = false,
    val speedMps: Float = MovementSpeedPreset.WALK.speedMps,
    val distanceTraveledMeters: Double = 0.0,
    val useOriginalTiming: Boolean = false,
    val timeScale: Float = 1.0f,
    val elapsedTimeMs: Long = 0L
)

/**
 * In-process controller shared between UI and [MockLocationService] for zero-overhead
 * joystick dragging and large GPX route playback without Binder Intent size limits.
 */
object MockMotionController {
    private val lock = Any()

    @Volatile
    private var joystickInput: JoystickInput = JoystickInput()

    @Volatile
    private var gpxControl: GpxPlaybackControl = GpxPlaybackControl()

    fun getJoystickInput(): JoystickInput = joystickInput

    fun updateJoystick(east: Float, north: Float, maxSpeedMps: Float) {
        joystickInput = JoystickInput(
            east = east.coerceIn(-1f, 1f),
            north = north.coerceIn(-1f, 1f),
            maxSpeedMps = maxSpeedMps.coerceIn(0.2f, 100f)
        )
    }

    fun resetJoystick() {
        joystickInput = joystickInput.copy(east = 0f, north = 0f)
    }

    fun getGpxControl(): GpxPlaybackControl = gpxControl

    fun setLoadedRoute(route: GpxRoute?) {
        synchronized(lock) {
            gpxControl = if (route == null) {
                GpxPlaybackControl()
            } else {
                gpxControl.copy(
                    route = route,
                    interpolator = GpxRouteInterpolator(route),
                    isPlaying = false,
                    isPaused = false,
                    distanceTraveledMeters = 0.0,
                    elapsedTimeMs = 0L
                )
            }
        }
    }

    fun startRoutePlayback(
        route: GpxRoute,
        speedMps: Float,
        looping: Boolean,
        useOriginalTiming: Boolean = false,
        timeScale: Float = 1.0f,
        resetDistance: Boolean = false
    ) {
        synchronized(lock) {
            val sameRoute = gpxControl.route === route
            val interpolator = if (sameRoute && gpxControl.interpolator != null) {
                gpxControl.interpolator
            } else {
                GpxRouteInterpolator(route)
            }
            val effectiveOriginalTiming = useOriginalTiming && (interpolator?.hasOriginalTiming == true)
            val startDist = if (resetDistance || !sameRoute) 0.0 else gpxControl.distanceTraveledMeters
            val startElapsed = if (resetDistance || !sameRoute) 0L else gpxControl.elapsedTimeMs
            gpxControl = GpxPlaybackControl(
                route = route,
                interpolator = interpolator,
                isPlaying = true,
                isPaused = false,
                isLooping = looping,
                speedMps = speedMps.coerceIn(0.2f, 100f),
                distanceTraveledMeters = startDist,
                useOriginalTiming = effectiveOriginalTiming,
                timeScale = timeScale.coerceIn(0.25f, 20f),
                elapsedTimeMs = startElapsed
            )
            resetJoystick()
        }
    }

    fun setRoutePaused(paused: Boolean) {
        synchronized(lock) {
            if (gpxControl.isPlaying) {
                gpxControl = gpxControl.copy(isPaused = paused)
            }
        }
    }

    fun setRouteSpeed(speedMps: Float) {
        synchronized(lock) {
            gpxControl = gpxControl.copy(speedMps = speedMps.coerceIn(0.2f, 100f))
        }
    }

    fun setRouteTimingMode(useOriginalTiming: Boolean) {
        synchronized(lock) {
            val interp = gpxControl.interpolator
            val allowed = useOriginalTiming && (interp?.hasOriginalTiming == true)
            val newElapsed = if (allowed && !gpxControl.useOriginalTiming && interp != null) {
                interp.estimateElapsedMsForDistance(gpxControl.distanceTraveledMeters)
            } else {
                gpxControl.elapsedTimeMs
            }
            gpxControl = gpxControl.copy(
                useOriginalTiming = allowed,
                elapsedTimeMs = newElapsed
            )
        }
    }

    fun setRouteTimeScale(scale: Float) {
        synchronized(lock) {
            gpxControl = gpxControl.copy(timeScale = scale.coerceIn(0.25f, 20f))
        }
    }

    fun setRouteLooping(looping: Boolean) {
        synchronized(lock) {
            gpxControl = gpxControl.copy(isLooping = looping)
        }
    }

    fun setRouteDistance(distanceMeters: Double) {
        synchronized(lock) {
            gpxControl = gpxControl.copy(distanceTraveledMeters = distanceMeters.coerceAtLeast(0.0))
        }
    }

    fun setRouteElapsedAndDistance(elapsedTimeMs: Long, distanceMeters: Double) {
        synchronized(lock) {
            gpxControl = gpxControl.copy(
                elapsedTimeMs = elapsedTimeMs.coerceAtLeast(0L),
                distanceTraveledMeters = distanceMeters.coerceAtLeast(0.0)
            )
        }
    }

    fun stopRoutePlayback(keepLoadedRoute: Boolean = true) {
        synchronized(lock) {
            gpxControl = if (keepLoadedRoute) {
                gpxControl.copy(
                    isPlaying = false,
                    isPaused = false,
                    distanceTraveledMeters = 0.0,
                    elapsedTimeMs = 0L
                )
            } else {
                GpxPlaybackControl()
            }
        }
    }

    fun stopAllMotion(keepLoadedRoute: Boolean = true) {
        resetJoystick()
        stopRoutePlayback(keepLoadedRoute = keepLoadedRoute)
    }
}
