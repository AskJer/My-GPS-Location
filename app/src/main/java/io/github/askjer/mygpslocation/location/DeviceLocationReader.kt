package io.github.askjer.mygpslocation.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.Looper
import androidx.core.content.ContextCompat
import io.github.askjer.mygpslocation.model.GeoPoint
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

data class DeviceLocationFix(
    val point: GeoPoint,
    val altitudeMeters: Double? = null,
    val accuracyMeters: Float? = null
)

/**
 * Reads the Android device's real location using standard AOSP LocationManager
 * (100% FOSS, zero Google Play Services dependencies).
 */
object DeviceLocationReader {

    fun hasLocationPermission(context: Context): Boolean {
        val fine = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    @SuppressLint("MissingPermission")
    fun getBestLastKnownLocation(context: Context): GeoPoint? =
        getBestLastKnownFix(context)?.point

    @SuppressLint("MissingPermission")
    fun getBestLastKnownFix(context: Context): DeviceLocationFix? {
        if (!hasLocationPermission(context)) return null
        val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            ?: return null

        val providers = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add(LocationManager.FUSED_PROVIDER)
            }
            add(LocationManager.GPS_PROVIDER)
            add(LocationManager.NETWORK_PROVIDER)
            add(LocationManager.PASSIVE_PROVIDER)
        }

        var best: Location? = null
        for (provider in providers) {
            val location = try {
                locationManager.getLastKnownLocation(provider)
            } catch (_: SecurityException) {
                null
            } catch (_: IllegalArgumentException) {
                null
            } ?: continue

            if (isLocationMocked(location)) continue

            if (best == null || isBetterLocation(location, best)) {
                best = location
            }
        }

        return best?.toDeviceFix()
    }

    @SuppressLint("MissingPermission")
    suspend fun requestFreshLocation(
        context: Context,
        timeoutMs: Long = 8_000L
    ): GeoPoint? = requestFreshFix(context, timeoutMs)?.point

    @SuppressLint("MissingPermission")
    suspend fun requestFreshFix(
        context: Context,
        timeoutMs: Long = 8_000L
    ): DeviceLocationFix? {
        if (!hasLocationPermission(context)) return null
        val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            ?: return null

        val candidateProviders = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                isProviderAvailable(locationManager, LocationManager.FUSED_PROVIDER)
            ) {
                add(LocationManager.FUSED_PROVIDER)
            }
            if (isProviderAvailable(locationManager, LocationManager.GPS_PROVIDER)) {
                add(LocationManager.GPS_PROVIDER)
            }
            if (isProviderAvailable(locationManager, LocationManager.NETWORK_PROVIDER)) {
                add(LocationManager.NETWORK_PROVIDER)
            }
        }

        if (candidateProviders.isEmpty()) return null

        return withTimeoutOrNull(timeoutMs) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                requestFreshLocationApi30(context, locationManager, candidateProviders)
            } else {
                requestFreshLocationLegacy(locationManager, candidateProviders)
            }
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun requestFreshLocationApi30(
        context: Context,
        locationManager: LocationManager,
        providers: List<String>
    ): DeviceLocationFix? = suspendCancellableCoroutine { continuation ->
        val signals = mutableListOf<CancellationSignal>()
        var remaining = providers.size

        fun cancelAll() {
            signals.forEach { signal ->
                try {
                    signal.cancel()
                } catch (_: Exception) {
                }
            }
        }

        continuation.invokeOnCancellation { cancelAll() }

        for (provider in providers) {
            val signal = CancellationSignal()
            signals.add(signal)
            try {
                locationManager.getCurrentLocation(
                    provider,
                    signal,
                    ContextCompat.getMainExecutor(context)
                ) { location ->
                    if (!continuation.isActive) return@getCurrentLocation
                    if (location != null && !isLocationMocked(location)) {
                        cancelAll()
                        continuation.resume(location.toDeviceFix())
                    } else {
                        remaining -= 1
                        if (remaining <= 0 && continuation.isActive) {
                            continuation.resume(null)
                        }
                    }
                }
            } catch (_: Exception) {
                remaining -= 1
                if (remaining <= 0 && continuation.isActive) {
                    continuation.resume(null)
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun requestFreshLocationLegacy(
        locationManager: LocationManager,
        providers: List<String>
    ): DeviceLocationFix? = suspendCancellableCoroutine { continuation ->
        val listener = object : LocationListener {
            override fun onLocationChanged(location: Location) {
                if (!continuation.isActive) return
                if (!isLocationMocked(location)) {
                    locationManager.removeUpdates(this)
                    continuation.resume(location.toDeviceFix())
                }
            }

            @Deprecated("Deprecated in API 29")
            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
            override fun onProviderEnabled(provider: String) = Unit
            override fun onProviderDisabled(provider: String) = Unit
        }

        continuation.invokeOnCancellation {
            try {
                locationManager.removeUpdates(listener)
            } catch (_: Exception) {
            }
        }

        var registeredAny = false
        for (provider in providers) {
            try {
                locationManager.requestLocationUpdates(
                    provider,
                    500L,
                    0f,
                    listener,
                    Looper.getMainLooper()
                )
                registeredAny = true
            } catch (_: Exception) {
            }
        }

        if (!registeredAny && continuation.isActive) {
            continuation.resume(null)
        }
    }

    private fun isProviderAvailable(locationManager: LocationManager, provider: String): Boolean {
        return try {
            locationManager.allProviders.contains(provider) &&
                locationManager.isProviderEnabled(provider)
        } catch (_: Exception) {
            false
        }
    }

    private fun isLocationMocked(location: Location): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            location.isMock
        } else {
            @Suppress("DEPRECATION")
            location.isFromMockProvider
        }
    }

    private fun isBetterLocation(candidate: Location, currentBest: Location): Boolean {
        val timeDelta = candidate.time - currentBest.time
        val isSignificantlyNewer = timeDelta > 120_000L
        val isSignificantlyOlder = timeDelta < -120_000L

        if (isSignificantlyNewer) return true
        if (isSignificantlyOlder) return false

        val accuracyDelta = candidate.accuracy - currentBest.accuracy
        return when {
            accuracyDelta < 0f -> true
            timeDelta > 0 && accuracyDelta <= 50f -> true
            else -> false
        }
    }

    private fun Location.toDeviceFix(): DeviceLocationFix? {
        val point = GeoPoint(latitude = latitude, longitude = longitude)
        if (!point.isValid()) return null
        return DeviceLocationFix(
            point = point,
            altitudeMeters = if (hasAltitude()) altitude else null,
            accuracyMeters = if (hasAccuracy()) accuracy else null
        )
    }
}
