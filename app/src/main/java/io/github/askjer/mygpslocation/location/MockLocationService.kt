package io.github.askjer.mygpslocation.location

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.location.Location
import android.location.LocationManager
import android.location.provider.ProviderProperties
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import io.github.askjer.mygpslocation.MainActivity
import io.github.askjer.mygpslocation.R
import io.github.askjer.mygpslocation.model.GeoPoint
import io.github.askjer.mygpslocation.model.MockConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.roundToLong

/**
 * Foreground service that registers Android LocationManager test providers and
 * continuously injects emulated GPS (and optionally network/fused) coordinates,
 * supporting static pinning, live virtual joystick movement, and GPX route playback.
 *
 * Test providers are registered only while actively mocking and removed immediately
 * when stopped so the device seamlessly resumes real GPS fixes.
 */
class MockLocationService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private lateinit var locationManager: LocationManager
    private lateinit var notificationManager: NotificationManager

    private val registeredProviders = linkedSetOf<String>()
    private var mockLoopJob: Job? = null

    @Volatile
    private var currentTarget: GeoPoint? = null

    @Volatile
    private var currentLabel: String? = null

    @Volatile
    private var currentConfig: MockConfig = MockConfig()

    @Volatile
    private var lastBearingDeg: Float = 0f

    @Volatile
    private var lastNotificationUpdateElapsedMs: Long = 0L

    override fun onCreate() {
        super.onCreate()
        locationManager = getSystemService(Context.LOCATION_SERVICE) as LocationManager
        notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        ensureNotificationChannel()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopMockingAndSelf()
                return START_NOT_STICKY
            }

            ACTION_START_OR_UPDATE -> {
                val lat = intent.getDoubleExtra(EXTRA_LATITUDE, Double.NaN)
                val lon = intent.getDoubleExtra(EXTRA_LONGITUDE, Double.NaN)
                val target = GeoPoint(lat, lon)
                if (!target.isValid()) {
                    stopMockingAndSelf(errorMessage = "Invalid coordinates provided.")
                    return START_NOT_STICKY
                }

                val label = intent.getStringExtra(EXTRA_LABEL)?.takeIf { it.isNotBlank() }
                val config = MockConfig(
                    altitudeMeters = intent.getDoubleExtra(
                        EXTRA_ALTITUDE,
                        MockConfig.DEFAULT_ALTITUDE_METERS
                    ),
                    accuracyMeters = intent.getFloatExtra(
                        EXTRA_ACCURACY,
                        MockConfig.DEFAULT_ACCURACY_METERS
                    ).coerceIn(MockConfig.MIN_ACCURACY_METERS, MockConfig.MAX_ACCURACY_METERS),
                    updateIntervalMs = intent.getLongExtra(
                        EXTRA_INTERVAL_MS,
                        MockConfig.DEFAULT_UPDATE_INTERVAL_MS
                    ).coerceIn(MockConfig.MIN_UPDATE_INTERVAL_MS, MockConfig.MAX_UPDATE_INTERVAL_MS),
                    jitterRadiusMeters = intent.getFloatExtra(
                        EXTRA_JITTER_METERS,
                        MockConfig.DEFAULT_JITTER_RADIUS_METERS
                    ).coerceIn(0f, MockConfig.MAX_JITTER_RADIUS_METERS),
                    mockNetworkProvider = intent.getBooleanExtra(EXTRA_MOCK_NETWORK, true)
                )

                currentTarget = target
                currentLabel = label
                currentConfig = config

                val notification = buildNotification(target, label, modeSummary = null)
                try {
                    startAsLocationForeground(notification)
                    lastNotificationUpdateElapsedMs = SystemClock.elapsedRealtime()
                } catch (_: SecurityException) {
                    stopMockingAndSelf(
                        errorMessage = "Location permission is required to run the GPS emulation service."
                    )
                    return START_NOT_STICKY
                }

                if (!configureTestProviders(config.mockNetworkProvider)) {
                    stopMockingAndSelf(
                        errorMessage = "Allow \"My GPS Location\" under Developer options -> Select mock location app.",
                        requiresMockPermission = true
                    )
                    return START_NOT_STICKY
                }

                MockLocationStateHolder.update {
                    it.copy(
                        isMocking = true,
                        activeTarget = target,
                        activeLabel = label,
                        activeProviders = registeredProviders.toList(),
                        errorMessage = null,
                        requiresMockPermission = false
                    )
                }
                QuickMockTileService.requestSync(this)

                if (mockLoopJob?.isActive != true) {
                    startInjectionLoop()
                }
                return START_STICKY
            }

            else -> {
                if (currentTarget == null) {
                    stopSelf()
                }
                return START_NOT_STICKY
            }
        }
    }

    private fun startAsLocationForeground(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun configureTestProviders(includeNetwork: Boolean): Boolean {
        if (!ensureProviderRegistered(LocationManager.GPS_PROVIDER, isGps = true)) {
            cleanupProviders()
            return false
        }

        if (includeNetwork) {
            ensureProviderRegistered(LocationManager.NETWORK_PROVIDER, isGps = false)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                ensureProviderRegistered(LocationManager.FUSED_PROVIDER, isGps = false)
            }
        } else {
            removeProviderQuietly(LocationManager.NETWORK_PROVIDER)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                removeProviderQuietly(LocationManager.FUSED_PROVIDER)
            }
        }

        return registeredProviders.isNotEmpty()
    }

    private fun ensureProviderRegistered(providerName: String, isGps: Boolean): Boolean {
        if (registeredProviders.contains(providerName)) {
            return true
        }
        return try {
            try {
                locationManager.removeTestProvider(providerName)
            } catch (_: IllegalArgumentException) {
            } catch (_: SecurityException) {
                return false
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val properties = ProviderProperties.Builder()
                    .setHasNetworkRequirement(!isGps)
                    .setHasSatelliteRequirement(isGps)
                    .setHasCellRequirement(!isGps)
                    .setHasMonetaryCost(false)
                    .setHasAltitudeSupport(true)
                    .setHasSpeedSupport(true)
                    .setHasBearingSupport(true)
                    .setPowerUsage(
                        if (isGps) ProviderProperties.POWER_USAGE_HIGH
                        else ProviderProperties.POWER_USAGE_LOW
                    )
                    .setAccuracy(ProviderProperties.ACCURACY_FINE)
                    .build()
                locationManager.addTestProvider(providerName, properties)
            } else {
                @Suppress("DEPRECATION")
                locationManager.addTestProvider(
                    providerName,
                    !isGps,
                    isGps,
                    !isGps,
                    false,
                    true,
                    true,
                    true,
                    if (isGps) android.location.Criteria.POWER_HIGH else android.location.Criteria.POWER_LOW,
                    android.location.Criteria.ACCURACY_FINE
                )
            }

            locationManager.setTestProviderEnabled(providerName, true)
            registeredProviders.add(providerName)
            true
        } catch (_: SecurityException) {
            false
        } catch (_: IllegalArgumentException) {
            false
        } catch (_: Exception) {
            false
        }
    }

    private fun startInjectionLoop() {
        mockLoopJob?.cancel()
        mockLoopJob = serviceScope.launch {
            var lastTickElapsedMs = SystemClock.elapsedRealtime()

            while (isActive) {
                val nowElapsedMs = SystemClock.elapsedRealtime()
                val dtSeconds = ((nowElapsedMs - lastTickElapsedMs).coerceIn(0L, 5_000L)) / 1000.0
                lastTickElapsedMs = nowElapsedMs

                val config = currentConfig
                val gpx = MockMotionController.getGpxControl()
                val joystick = MockMotionController.getJoystickInput()

                var activeMode = MockMode.STATIC
                var basePoint = currentTarget ?: break
                var baseAltitude = config.altitudeMeters
                var speedMps = 0f
                var bearingDeg = lastBearingDeg

                var gpxRouteName: String? = null
                var gpxDistTraveled = 0.0
                var gpxTotalDist = 0.0
                var gpxProgress = 0f
                var gpxPaused = false
                var gpxLooping = false
                var gpxFinished = false
                var gpxUseOriginalTiming = false
                var gpxElapsedTimeMs = 0L
                var gpxTotalDurationMs = 0L
                var gpxTimeScale = 1.0f

                if (gpx.isPlaying && gpx.route != null && gpx.interpolator != null) {
                    activeMode = MockMode.GPX_ROUTE
                    gpxRouteName = gpx.route.name
                    gpxTotalDist = gpx.interpolator.totalDistanceMeters
                    gpxPaused = gpx.isPaused
                    gpxLooping = gpx.isLooping
                    gpxTimeScale = gpx.timeScale

                    val sample = if (gpx.useOriginalTiming && gpx.interpolator.hasOriginalTiming) {
                        gpxUseOriginalTiming = true
                        gpxTotalDurationMs = gpx.interpolator.totalDurationMs
                        val nextElapsedMs = if (!gpx.isPaused) {
                            gpx.elapsedTimeMs + (dtSeconds * 1000.0 * gpx.timeScale).roundToLong()
                        } else {
                            gpx.elapsedTimeMs
                        }
                        val timedSample = gpx.interpolator.sampleAtElapsedMs(
                            elapsedMs = nextElapsedMs,
                            loop = gpx.isLooping
                        )
                        val sampledElapsed = timedSample.elapsedTimeMs ?: nextElapsedMs
                        MockMotionController.setRouteElapsedAndDistance(
                            elapsedTimeMs = sampledElapsed,
                            distanceMeters = timedSample.distanceTraveledMeters
                        )
                        gpxElapsedTimeMs = sampledElapsed
                        timedSample
                    } else {
                        val nextDist = if (!gpx.isPaused) {
                            gpx.distanceTraveledMeters + (gpx.speedMps.toDouble() * dtSeconds)
                        } else {
                            gpx.distanceTraveledMeters
                        }
                        val distSample = gpx.interpolator.sampleAt(nextDist, loop = gpx.isLooping)
                        MockMotionController.setRouteDistance(distSample.distanceTraveledMeters)
                        distSample
                    }

                    basePoint = sample.point
                    currentTarget = basePoint
                    currentLabel = gpx.route.name
                    baseAltitude = sample.elevationMeters ?: config.altitudeMeters
                    bearingDeg = sample.bearingDegrees
                    lastBearingDeg = bearingDeg
                    speedMps = if (gpx.isPaused || sample.isFinished) {
                        0f
                    } else if (gpxUseOriginalTiming) {
                        sample.speedMps ?: 0f
                    } else {
                        gpx.speedMps
                    }
                    gpxDistTraveled = sample.distanceTraveledMeters
                    gpxProgress = sample.progressFraction
                    gpxFinished = sample.isFinished
                } else if (joystick.isActive) {
                    activeMode = MockMode.JOYSTICK
                    bearingDeg = GeoMovementMath.bearingFromJoystick(joystick.east, joystick.north)
                    lastBearingDeg = bearingDeg
                    speedMps = joystick.maxSpeedMps * joystick.magnitude
                    val stepMeters = speedMps.toDouble() * dtSeconds
                    if (stepMeters > 0.0) {
                        basePoint = GeoMovementMath.moveByMeters(
                            origin = basePoint,
                            distanceMeters = stepMeters,
                            bearingDegrees = bearingDeg.toDouble()
                        )
                        currentTarget = basePoint
                        currentLabel = null
                    }
                }

                val injectedPoint = GpsJitterGenerator.applyJitter(
                    base = basePoint,
                    jitterRadiusMeters = config.jitterRadiusMeters
                )
                val injectedAltitude = GpsJitterGenerator.applyAltitudeJitter(
                    baseAltitudeMeters = baseAltitude,
                    jitterRadiusMeters = config.jitterRadiusMeters
                )

                val nowMillis = System.currentTimeMillis()
                val elapsedNanos = SystemClock.elapsedRealtimeNanos()
                var pushedAny = false
                var securityFailed = false

                for (provider in registeredProviders.toList()) {
                    val mockLocation = buildMockLocation(
                        provider = provider,
                        point = injectedPoint,
                        altitudeMeters = injectedAltitude,
                        accuracyMeters = config.accuracyMeters,
                        speedMps = speedMps,
                        bearingDeg = bearingDeg,
                        timeMillis = nowMillis,
                        elapsedNanos = elapsedNanos
                    )
                    try {
                        locationManager.setTestProviderLocation(provider, mockLocation)
                        pushedAny = true
                    } catch (_: SecurityException) {
                        securityFailed = true
                    } catch (_: IllegalArgumentException) {
                        registeredProviders.remove(provider)
                    } catch (_: Exception) {
                    }
                }

                if (securityFailed && !pushedAny) {
                    stopMockingAndSelf(
                        errorMessage = "Mock location permission was revoked in Developer options.",
                        requiresMockPermission = true
                    )
                    break
                }

                if (pushedAny) {
                    MockLocationStateHolder.update {
                        it.copy(
                            isMocking = true,
                            mode = activeMode,
                            activeTarget = basePoint,
                            activeLabel = currentLabel,
                            lastInjectedPoint = injectedPoint,
                            currentSpeedMps = speedMps,
                            currentBearingDeg = bearingDeg,
                            lastUpdatedMs = nowMillis,
                            activeProviders = registeredProviders.toList(),
                            gpxRouteName = gpxRouteName,
                            gpxDistanceTraveledMeters = gpxDistTraveled,
                            gpxTotalDistanceMeters = gpxTotalDist,
                            gpxProgress = gpxProgress,
                            gpxIsPaused = gpxPaused,
                            gpxIsLooping = gpxLooping,
                            gpxFinished = gpxFinished,
                            gpxUseOriginalTiming = gpxUseOriginalTiming,
                            gpxElapsedTimeMs = gpxElapsedTimeMs,
                            gpxTotalDurationMs = gpxTotalDurationMs,
                            gpxTimeScale = gpxTimeScale
                        )
                    }

                    if (nowElapsedMs - lastNotificationUpdateElapsedMs >= NOTIFICATION_REFRESH_MS &&
                        (activeMode != MockMode.STATIC || speedMps > 0f)
                    ) {
                        lastNotificationUpdateElapsedMs = nowElapsedMs
                        val summary = when (activeMode) {
                            MockMode.GPX_ROUTE -> {
                                val pct = (gpxProgress * 100f).toInt()
                                if (gpxUseOriginalTiming) {
                                    "${gpxRouteName ?: "GPX Replay"} · ${formatScale(gpxTimeScale)} · $pct%"
                                } else {
                                    "${gpxRouteName ?: "GPX Route"} · $pct%"
                                }
                            }
                            MockMode.JOYSTICK -> "Joystick · ${GeoMovementMath.formatSpeed(speedMps)}"
                            MockMode.STATIC -> null
                        }
                        try {
                            notificationManager.notify(
                                NOTIFICATION_ID,
                                buildNotification(basePoint, currentLabel, summary)
                            )
                        } catch (_: Exception) {
                        }
                    }
                }

                val isActivelyMoving = (activeMode == MockMode.JOYSTICK && speedMps > 0f) ||
                    (activeMode == MockMode.GPX_ROUTE && !gpxPaused && !gpxFinished)
                val nextDelayMs = if (isActivelyMoving) {
                    minOf(config.updateIntervalMs, MOVING_TICK_MS)
                } else {
                    config.updateIntervalMs
                }
                delay(nextDelayMs)
            }
        }
    }

    private fun buildMockLocation(
        provider: String,
        point: GeoPoint,
        altitudeMeters: Double,
        accuracyMeters: Float,
        speedMps: Float,
        bearingDeg: Float,
        timeMillis: Long,
        elapsedNanos: Long
    ): Location {
        return Location(provider).apply {
            latitude = point.latitude
            longitude = point.longitude
            altitude = altitudeMeters
            accuracy = accuracyMeters.coerceAtLeast(1.0f)
            time = timeMillis
            elapsedRealtimeNanos = elapsedNanos
            speed = speedMps.coerceAtLeast(0f)
            bearing = bearingDeg
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                verticalAccuracyMeters = accuracyMeters.coerceAtLeast(1.0f)
                speedAccuracyMetersPerSecond = 0.5f
                bearingAccuracyDegrees = 1.0f
            }
        }
    }

    private fun removeProviderQuietly(providerName: String) {
        if (!registeredProviders.remove(providerName)) return
        try {
            locationManager.setTestProviderEnabled(providerName, false)
        } catch (_: Exception) {
        }
        try {
            locationManager.removeTestProvider(providerName)
        } catch (_: Exception) {
        }
    }

    private fun cleanupProviders() {
        for (provider in registeredProviders.toList()) {
            removeProviderQuietly(provider)
        }
        registeredProviders.clear()
    }

    private fun stopMockingAndSelf(
        errorMessage: String? = null,
        requiresMockPermission: Boolean = false
    ) {
        mockLoopJob?.cancel()
        mockLoopJob = null
        MockMotionController.stopAllMotion(keepLoadedRoute = true)
        cleanupProviders()
        MockLocationStateHolder.resetInactive(
            errorMessage = errorMessage,
            requiresMockPermission = requiresMockPermission
        )
        FloatingJoystickService.stop(this)
        QuickMockTileService.requestSync(this)
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        mockLoopJob?.cancel()
        MockMotionController.stopAllMotion(keepLoadedRoute = true)
        cleanupProviders()
        if (MockLocationStateHolder.state.value.isMocking) {
            MockLocationStateHolder.resetInactive()
        }
        FloatingJoystickService.stop(this)
        QuickMockTileService.requestSync(this)
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                NOTIFICATION_CHANNEL_ID,
                getString(R.string.notification_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.notification_channel_description)
                setShowBadge(false)
            }
            notificationManager.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(
        target: GeoPoint,
        label: String?,
        modeSummary: String?
    ): Notification {
        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openAppPendingIntent = PendingIntent.getActivity(
            this,
            0,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, MockLocationService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPendingIntent = PendingIntent.getService(
            this,
            1,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val coordsText = target.formatCoordinates(5)
        val contentText = when {
            !modeSummary.isNullOrBlank() -> "$modeSummary ($coordsText)"
            !label.isNullOrBlank() -> "$label ($coordsText)"
            else -> coordsText
        }

        return NotificationCompat.Builder(this, NOTIFICATION_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_gps)
            .setContentTitle(getString(R.string.notification_title_active))
            .setContentText(contentText)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setContentIntent(openAppPendingIntent)
            .addAction(
                0,
                getString(R.string.notification_action_stop),
                stopPendingIntent
            )
            .build()
    }

    private fun formatScale(scale: Float): String {
        return if (scale == scale.toInt().toFloat()) {
            "${scale.toInt()}×"
        } else {
            "${scale}×"
        }
    }

    companion object {
        const val ACTION_START_OR_UPDATE = "io.github.askjer.mygpslocation.action.START_OR_UPDATE"
        const val ACTION_STOP = "io.github.askjer.mygpslocation.action.STOP"

        private const val EXTRA_LATITUDE = "extra_latitude"
        private const val EXTRA_LONGITUDE = "extra_longitude"
        private const val EXTRA_LABEL = "extra_label"
        private const val EXTRA_ALTITUDE = "extra_altitude"
        private const val EXTRA_ACCURACY = "extra_accuracy"
        private const val EXTRA_INTERVAL_MS = "extra_interval_ms"
        private const val EXTRA_JITTER_METERS = "extra_jitter_meters"
        private const val EXTRA_MOCK_NETWORK = "extra_mock_network"

        private const val NOTIFICATION_CHANNEL_ID = "mock_gps_channel"
        private const val NOTIFICATION_ID = 1001
        private const val MOVING_TICK_MS = 250L
        private const val NOTIFICATION_REFRESH_MS = 2_000L

        fun startOrUpdate(
            context: Context,
            target: GeoPoint,
            label: String?,
            config: MockConfig
        ) {
            val intent = Intent(context, MockLocationService::class.java).apply {
                action = ACTION_START_OR_UPDATE
                putExtra(EXTRA_LATITUDE, target.latitude)
                putExtra(EXTRA_LONGITUDE, target.longitude)
                putExtra(EXTRA_LABEL, label)
                putExtra(EXTRA_ALTITUDE, config.altitudeMeters)
                putExtra(EXTRA_ACCURACY, config.accuracyMeters)
                putExtra(EXTRA_INTERVAL_MS, config.updateIntervalMs)
                putExtra(EXTRA_JITTER_METERS, config.jitterRadiusMeters)
                putExtra(EXTRA_MOCK_NETWORK, config.mockNetworkProvider)
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            MockMotionController.stopAllMotion(keepLoadedRoute = true)
            val intent = Intent(context, MockLocationService::class.java)
            context.stopService(intent)
            MockLocationStateHolder.resetInactive()
        }
    }
}
