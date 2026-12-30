package io.github.askjer.mygpslocation.location

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import io.github.askjer.mygpslocation.MainActivity
import io.github.askjer.mygpslocation.MyGpsLocationApp
import io.github.askjer.mygpslocation.R
import io.github.askjer.mygpslocation.data.MediaStorageHelper
import io.github.askjer.mygpslocation.map.MapSnapshotGenerator
import io.github.askjer.mygpslocation.model.MapStyleOption
import io.github.askjer.mygpslocation.model.TrackPoint
import io.github.askjer.mygpslocation.model.TrackingLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

/**
 * Foreground location service that records GPS travel into a [TrackingLog],
 * supporting live pause/resume and mid-track waypoints/photos.
 */
class GpsTrackingService : Service() {

    private lateinit var locationManager: LocationManager
    private lateinit var notificationManager: NotificationManager

    private val recordedPoints = mutableListOf<TrackPoint>()
    private var totalDistanceMeters = 0.0
    private var startedAtMs = 0L
    private var pausedAtMs: Long? = null
    private var accumulatedPausedMs = 0L
    private var isRecording = false
    private var isPaused = false
    private var lastNotificationRefreshElapsedMs = 0L
    private var finalized = false

    private val locationListener = object : LocationListener {
        override fun onLocationChanged(location: Location) {
            handleIncomingLocation(location)
        }

        @Deprecated("Deprecated in API 29")
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
        override fun onProviderEnabled(provider: String) = Unit
        override fun onProviderDisabled(provider: String) = Unit
    }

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
                finishAndStopSelf()
                return START_NOT_STICKY
            }

            ACTION_PAUSE -> {
                if (isRecording && !isPaused) {
                    isPaused = true
                    pausedAtMs = System.currentTimeMillis()
                    GpsTrackingStateHolder.update { it.copy(isPaused = true) }
                    refreshNotificationNow()
                }
                return START_STICKY
            }

            ACTION_RESUME -> {
                if (isRecording && isPaused) {
                    val pausedSince = pausedAtMs
                    if (pausedSince != null) {
                        accumulatedPausedMs += (System.currentTimeMillis() - pausedSince).coerceAtLeast(0L)
                    }
                    pausedAtMs = null
                    isPaused = false
                    GpsTrackingStateHolder.update { it.copy(isPaused = false) }
                    refreshNotificationNow()
                }
                return START_STICKY
            }

            ACTION_START -> {
                if (isRecording) {
                    return START_STICKY
                }
                if (!DeviceLocationReader.hasLocationPermission(this)) {
                    GpsTrackingStateHolder.update {
                        it.copy(
                            isTracking = false,
                            errorMessage = "Location permission is required to record a GPS track."
                        )
                    }
                    stopSelf()
                    return START_NOT_STICKY
                }

                recordedPoints.clear()
                totalDistanceMeters = 0.0
                startedAtMs = System.currentTimeMillis()
                pausedAtMs = null
                accumulatedPausedMs = 0L
                finalized = false
                isRecording = true
                isPaused = false

                try {
                    startAsLocationForeground(buildNotification(0.0, 0, paused = false))
                    lastNotificationRefreshElapsedMs = SystemClock.elapsedRealtime()
                } catch (_: SecurityException) {
                    isRecording = false
                    GpsTrackingStateHolder.update {
                        it.copy(
                            isTracking = false,
                            errorMessage = "Location permission is required to start GPS tracking."
                        )
                    }
                    stopSelf()
                    return START_NOT_STICKY
                }

                GpsTrackingStateHolder.update {
                    it.copy(
                        isTracking = true,
                        isPaused = false,
                        startedAtMs = startedAtMs,
                        points = emptyList(),
                        waypoints = emptyList(),
                        totalDistanceMeters = 0.0,
                        lastPoint = null,
                        errorMessage = null
                    )
                }

                seedInitialPointIfFresh()
                registerLocationListeners()
                return START_STICKY
            }

            else -> {
                if (!isRecording) stopSelf()
                return START_NOT_STICKY
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun seedInitialPointIfFresh() {
        val providers = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add(LocationManager.FUSED_PROVIDER)
            }
            add(LocationManager.GPS_PROVIDER)
            add(LocationManager.NETWORK_PROVIDER)
        }
        val now = System.currentTimeMillis()
        for (provider in providers) {
            val loc = try {
                locationManager.getLastKnownLocation(provider)
            } catch (_: Exception) {
                null
            } ?: continue
            if (now - loc.time <= 60_000L) {
                handleIncomingLocation(loc)
                break
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun registerLocationListeners() {
        val providers = buildList {
            add(LocationManager.GPS_PROVIDER)
            add(LocationManager.NETWORK_PROVIDER)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add(LocationManager.FUSED_PROVIDER)
            }
        }

        var registeredAny = false
        for (provider in providers) {
            try {
                if (locationManager.allProviders.contains(provider)) {
                    locationManager.requestLocationUpdates(
                        provider,
                        MIN_TIME_MS,
                        MIN_DISTANCE_METERS,
                        locationListener,
                        Looper.getMainLooper()
                    )
                    registeredAny = true
                }
            } catch (_: Exception) {
            }
        }

        if (!registeredAny) {
            GpsTrackingStateHolder.update {
                it.copy(errorMessage = "No location providers available for GPS tracking.")
            }
            finishAndStopSelf()
        }
    }

    private fun handleIncomingLocation(location: Location) {
        if (!isRecording || isPaused) return
        val candidate = TrackPoint(
            latitude = location.latitude,
            longitude = location.longitude,
            altitudeMeters = if (location.hasAltitude()) location.altitude else null,
            accuracyMeters = if (location.hasAccuracy()) location.accuracy else null,
            speedMps = if (location.hasSpeed()) location.speed else null,
            timestampMs = if (location.time > 0L) location.time else System.currentTimeMillis()
        )
        if (!candidate.toGeoPoint().isValid()) return

        val previous = recordedPoints.lastOrNull()
        if (!shouldAcceptPoint(previous, candidate)) return

        if (previous != null) {
            totalDistanceMeters += previous.toGeoPoint().distanceMetersTo(candidate.toGeoPoint())
        }
        recordedPoints.add(candidate)

        val snapshotList = recordedPoints.toList()
        GpsTrackingStateHolder.update {
            it.copy(
                isTracking = true,
                points = snapshotList,
                totalDistanceMeters = totalDistanceMeters,
                lastPoint = candidate
            )
        }

        val nowElapsed = SystemClock.elapsedRealtime()
        if (nowElapsed - lastNotificationRefreshElapsedMs >= NOTIFICATION_REFRESH_MS) {
            lastNotificationRefreshElapsedMs = nowElapsed
            refreshNotificationNow()
        }
    }

    private fun refreshNotificationNow() {
        try {
            notificationManager.notify(
                NOTIFICATION_ID,
                buildNotification(totalDistanceMeters, recordedPoints.size, paused = isPaused)
            )
        } catch (_: Exception) {
        }
    }

    private fun finishAndStopSelf() {
        finalizeRecording()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun finalizeRecording() {
        if (finalized) return
        finalized = true
        isRecording = false

        val pausedSince = pausedAtMs
        if (pausedSince != null) {
            accumulatedPausedMs += (System.currentTimeMillis() - pausedSince).coerceAtLeast(0L)
            pausedAtMs = null
        }
        isPaused = false

        try {
            locationManager.removeUpdates(locationListener)
        } catch (_: Exception) {
        }

        val pointsCopy = recordedPoints.toList()
        val waypointsCopy = GpsTrackingStateHolder.state.value.waypoints
        val endedAt = System.currentTimeMillis()

        if (pointsCopy.isEmpty()) {
            GpsTrackingStateHolder.update {
                it.copy(
                    isTracking = false,
                    isPaused = false,
                    points = emptyList(),
                    waypoints = emptyList(),
                    totalDistanceMeters = 0.0,
                    lastPoint = null,
                    errorMessage = "No GPS points were recorded before stopping."
                )
            }
            return
        }

        val app = application as MyGpsLocationApp
        val titleFormatter = SimpleDateFormat("MMM d, yyyy HH:mm", Locale.getDefault())
        val log = TrackingLog(
            id = UUID.randomUUID().toString(),
            title = "Track · ${titleFormatter.format(Date(startedAtMs))}",
            startedAtMs = startedAtMs,
            endedAtMs = endedAt.coerceAtLeast(startedAtMs),
            pausedDurationMs = accumulatedPausedMs,
            points = pointsCopy,
            waypoints = waypointsCopy,
            totalDistanceMeters = totalDistanceMeters
        )

        runBlocking {
            app.recordsRepository.upsertTrackingLog(log)
        }

        GpsTrackingStateHolder.update {
            it.copy(
                isTracking = false,
                isPaused = false,
                points = emptyList(),
                waypoints = emptyList(),
                totalDistanceMeters = 0.0,
                lastPoint = null,
                completedLogEvent = log
            )
        }

        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            val styleUri = try {
                app.preferencesRepository.configFlow.first().mapStyle.styleUri
            } catch (_: Exception) {
                MapStyleOption.LIBERTY.styleUri
            }
            val bitmap = MapSnapshotGenerator.captureTrackingLogSnapshot(
                context = app,
                points = pointsCopy,
                waypoints = waypointsCopy,
                styleUri = styleUri
            )
            if (bitmap != null) {
                val fileName = "track_${log.id}.png"
                MediaStorageHelper.saveMapSnapshot(app, fileName, bitmap)
                bitmap.recycle()
                app.recordsRepository.updateTrackingLogSnapshot(log.id, fileName)
            }
        }
    }

    override fun onDestroy() {
        finalizeRecording()
        super.onDestroy()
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

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                NOTIFICATION_CHANNEL_ID,
                getString(R.string.tracking_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.tracking_channel_description)
                setShowBadge(false)
            }
            notificationManager.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(distanceMeters: Double, pointCount: Int, paused: Boolean): Notification {
        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openAppPendingIntent = PendingIntent.getActivity(
            this,
            10,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val pauseResumeIntent = Intent(this, GpsTrackingService::class.java).apply {
            action = if (paused) ACTION_RESUME else ACTION_PAUSE
        }
        val pauseResumePendingIntent = PendingIntent.getService(
            this,
            12,
            pauseResumeIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, GpsTrackingService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPendingIntent = PendingIntent.getService(
            this,
            11,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val statusPrefix = if (paused) "Paused · " else ""
        val contentText = "$statusPrefix${GeoMovementMath.formatDistance(distanceMeters)} · $pointCount points"

        return NotificationCompat.Builder(this, NOTIFICATION_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_gps)
            .setContentTitle(
                if (paused) "GPS Track Paused" else getString(R.string.tracking_notification_title)
            )
            .setContentText(contentText)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setContentIntent(openAppPendingIntent)
            .addAction(
                0,
                if (paused) getString(R.string.tracking_action_resume)
                else getString(R.string.tracking_action_pause),
                pauseResumePendingIntent
            )
            .addAction(
                0,
                getString(R.string.tracking_action_stop),
                stopPendingIntent
            )
            .build()
    }

    companion object {
        const val ACTION_START = "io.github.askjer.mygpslocation.action.TRACKING_START"
        const val ACTION_PAUSE = "io.github.askjer.mygpslocation.action.TRACKING_PAUSE"
        const val ACTION_RESUME = "io.github.askjer.mygpslocation.action.TRACKING_RESUME"
        const val ACTION_STOP = "io.github.askjer.mygpslocation.action.TRACKING_STOP"

        private const val NOTIFICATION_CHANNEL_ID = "gps_tracking_channel"
        private const val NOTIFICATION_ID = 1002
        private const val MIN_TIME_MS = 1_500L
        private const val MIN_DISTANCE_METERS = 1.5f
        private const val NOTIFICATION_REFRESH_MS = 2_000L

        internal fun shouldAcceptPoint(previous: TrackPoint?, candidate: TrackPoint): Boolean {
            if (!candidate.toGeoPoint().isValid()) return false
            if (previous == null) return true

            val accuracy = candidate.accuracyMeters
            if (accuracy != null && accuracy > 65f) {
                return false
            }

            val distance = previous.toGeoPoint().distanceMetersTo(candidate.toGeoPoint())
            val elapsedMs = (candidate.timestampMs - previous.timestampMs).coerceAtLeast(0L)
            return distance >= 2.0 || (distance >= 1.0 && elapsedMs >= 5_000L)
        }

        fun start(context: Context) {
            val intent = Intent(context, GpsTrackingService::class.java).apply {
                action = ACTION_START
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun pause(context: Context) {
            val intent = Intent(context, GpsTrackingService::class.java).apply {
                action = ACTION_PAUSE
            }
            context.startService(intent)
        }

        fun resume(context: Context) {
            val intent = Intent(context, GpsTrackingService::class.java).apply {
                action = ACTION_RESUME
            }
            context.startService(intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, GpsTrackingService::class.java)
            context.stopService(intent)
        }
    }
}
