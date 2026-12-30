package io.github.askjer.mygpslocation.network

import io.github.askjer.mygpslocation.model.GeoPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.Locale

@Serializable
internal data class OsrmRouteResponse(
    val code: String = "",
    val routes: List<OsrmRouteEntry> = emptyList()
)

@Serializable
internal data class OsrmRouteEntry(
    val geometry: OsrmGeometry? = null
)

@Serializable
internal data class OsrmGeometry(
    val coordinates: List<List<Double>> = emptyList()
)

/**
 * 100% FOSS OSRM road-snapping client for snapping user-drawn map waypoints onto
 * OpenStreetMap street networks.
 */
class OsrmRouteClient(
    private val okHttpClient: OkHttpClient
) {
    suspend fun snapToRoads(
        waypoints: List<GeoPoint>,
        profile: String = "driving",
        baseUrl: String = DEFAULT_OSRM_BASE_URL
    ): Result<List<GeoPoint>> = withContext(Dispatchers.IO) {
        if (waypoints.size < 2) {
            return@withContext Result.success(waypoints)
        }
        val coordsParam = waypoints.joinToString(";") { pt ->
            String.format(Locale.US, "%.6f,%.6f", pt.longitude, pt.latitude)
        }
        val safeProfile = when (profile.lowercase(Locale.US)) {
            "walking", "foot" -> "foot"
            "cycling", "bike" -> "bike"
            else -> "driving"
        }
        val url = "${baseUrl.trimEnd('/')}/route/v1/$safeProfile/$coordsParam?overview=full&geometries=geojson"
        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/json")
            .get()
            .build()

        try {
            okHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext Result.failure(
                        IOException("OSRM router returned HTTP ${response.code}")
                    )
                }
                val body = response.body.string()
                val snapped = parseRouteGeoJson(body)
                if (snapped.size >= 2) {
                    Result.success(snapped)
                } else {
                    Result.failure(IOException("No road route found between selected points."))
                }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    companion object {
        const val DEFAULT_OSRM_BASE_URL = "https://router.project-osrm.org"

        private val json = Json {
            ignoreUnknownKeys = true
            isLenient = true
        }

        fun parseRouteGeoJson(rawJson: String): List<GeoPoint> {
            if (rawJson.isBlank()) return emptyList()
            val parsed = json.decodeFromString(OsrmRouteResponse.serializer(), rawJson)
            if (!parsed.code.equals("Ok", ignoreCase = true)) return emptyList()
            val coords = parsed.routes.firstOrNull()?.geometry?.coordinates ?: return emptyList()
            return coords.mapNotNull { pair ->
                if (pair.size < 2) return@mapNotNull null
                GeoPoint(latitude = pair[1], longitude = pair[0]).takeIf { it.isValid() }
            }
        }
    }
}
