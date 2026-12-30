package io.github.askjer.mygpslocation.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import io.github.askjer.mygpslocation.model.CoordinateFormat
import io.github.askjer.mygpslocation.model.GeoPoint
import io.github.askjer.mygpslocation.model.MapStyleOption
import io.github.askjer.mygpslocation.model.MockConfig
import io.github.askjer.mygpslocation.model.SavedLocation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.util.UUID

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(
    name = "my_gps_location_prefs"
)

data class LastMockedTarget(
    val point: GeoPoint,
    val label: String
)

class AppPreferencesRepository(
    private val context: Context
) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val listSerializer = ListSerializer(SavedLocation.serializer())

    val configFlow: Flow<MockConfig> = context.dataStore.data.map { prefs ->
        MockConfig(
            altitudeMeters = prefs[KEY_ALTITUDE] ?: MockConfig.DEFAULT_ALTITUDE_METERS,
            accuracyMeters = (prefs[KEY_ACCURACY] ?: MockConfig.DEFAULT_ACCURACY_METERS)
                .coerceIn(MockConfig.MIN_ACCURACY_METERS, MockConfig.MAX_ACCURACY_METERS),
            updateIntervalMs = (prefs[KEY_INTERVAL_MS] ?: MockConfig.DEFAULT_UPDATE_INTERVAL_MS)
                .coerceIn(MockConfig.MIN_UPDATE_INTERVAL_MS, MockConfig.MAX_UPDATE_INTERVAL_MS),
            jitterRadiusMeters = (prefs[KEY_JITTER_METERS] ?: MockConfig.DEFAULT_JITTER_RADIUS_METERS)
                .coerceIn(0f, MockConfig.MAX_JITTER_RADIUS_METERS),
            mockNetworkProvider = prefs[KEY_MOCK_NETWORK] ?: true,
            photonBaseUrl = prefs[KEY_PHOTON_URL] ?: MockConfig.DEFAULT_PHOTON_BASE_URL,
            mapStyleId = prefs[KEY_MAP_STYLE] ?: MapStyleOption.LIBERTY.id,
            autoDarkMap = prefs[KEY_AUTO_DARK_MAP] ?: false,
            coordinateFormatId = prefs[KEY_COORD_FORMAT] ?: CoordinateFormat.DECIMAL.id
        )
    }

    val favoritesFlow: Flow<List<SavedLocation>> = context.dataStore.data.map { prefs ->
        decodeLocations(prefs[KEY_FAVORITES_JSON])
    }

    val recentsFlow: Flow<List<SavedLocation>> = context.dataStore.data.map { prefs ->
        decodeLocations(prefs[KEY_RECENTS_JSON])
    }

    val lastMockedTargetFlow: Flow<LastMockedTarget?> = context.dataStore.data.map { prefs ->
        val lat = prefs[KEY_LAST_MOCK_LAT]
        val lon = prefs[KEY_LAST_MOCK_LON]
        if (lat != null && lon != null) {
            val point = GeoPoint(lat, lon)
            if (point.isValid()) {
                LastMockedTarget(
                    point = point,
                    label = prefs[KEY_LAST_MOCK_LABEL].orEmpty().ifBlank { point.formatCoordinates(5) }
                )
            } else {
                null
            }
        } else {
            null
        }
    }

    suspend fun getLastMockedTarget(): LastMockedTarget? = lastMockedTargetFlow.first()

    suspend fun saveLastMockedTarget(point: GeoPoint, label: String) {
        if (!point.isValid()) return
        context.dataStore.edit { prefs ->
            prefs[KEY_LAST_MOCK_LAT] = point.latitude
            prefs[KEY_LAST_MOCK_LON] = point.longitude
            prefs[KEY_LAST_MOCK_LABEL] = label.trim().ifEmpty { point.formatCoordinates(5) }
        }
    }

    suspend fun updateConfig(config: MockConfig) {
        context.dataStore.edit { prefs ->
            prefs[KEY_ALTITUDE] = config.altitudeMeters
            prefs[KEY_ACCURACY] = config.accuracyMeters
                .coerceIn(MockConfig.MIN_ACCURACY_METERS, MockConfig.MAX_ACCURACY_METERS)
            prefs[KEY_INTERVAL_MS] = config.updateIntervalMs
                .coerceIn(MockConfig.MIN_UPDATE_INTERVAL_MS, MockConfig.MAX_UPDATE_INTERVAL_MS)
            prefs[KEY_JITTER_METERS] = config.jitterRadiusMeters
                .coerceIn(0f, MockConfig.MAX_JITTER_RADIUS_METERS)
            prefs[KEY_MOCK_NETWORK] = config.mockNetworkProvider
            prefs[KEY_PHOTON_URL] = config.normalizedPhotonBaseUrl()
            prefs[KEY_MAP_STYLE] = config.mapStyle.id
            prefs[KEY_AUTO_DARK_MAP] = config.autoDarkMap
            prefs[KEY_COORD_FORMAT] = config.coordinateFormat.id
        }
    }

    suspend fun replaceFavoritesAndRecents(
        favorites: List<SavedLocation>,
        recents: List<SavedLocation>
    ) {
        context.dataStore.edit { prefs ->
            prefs[KEY_FAVORITES_JSON] = encodeLocations(favorites)
            prefs[KEY_RECENTS_JSON] = encodeLocations(recents.take(MAX_RECENTS))
        }
    }

    suspend fun addFavorite(label: String, subtitle: String, point: GeoPoint) {
        context.dataStore.edit { prefs ->
            val current = decodeLocations(prefs[KEY_FAVORITES_JSON]).toMutableList()
            val cleanedLabel = label.trim().ifEmpty { point.formatCoordinates(5) }
            val existingIndex = current.indexOfFirst {
                it.point.distanceMetersTo(point) < DEDUPE_DISTANCE_METERS
            }
            val item = SavedLocation(
                id = if (existingIndex >= 0) current[existingIndex].id else UUID.randomUUID().toString(),
                label = cleanedLabel,
                subtitle = subtitle.trim(),
                point = point,
                timestampMs = System.currentTimeMillis()
            )
            if (existingIndex >= 0) {
                current.removeAt(existingIndex)
            }
            current.add(0, item)
            prefs[KEY_FAVORITES_JSON] = encodeLocations(current)
        }
    }

    suspend fun removeFavorite(id: String) {
        context.dataStore.edit { prefs ->
            val updated = decodeLocations(prefs[KEY_FAVORITES_JSON]).filterNot { it.id == id }
            prefs[KEY_FAVORITES_JSON] = encodeLocations(updated)
        }
    }

    suspend fun removeFavoriteNear(point: GeoPoint) {
        context.dataStore.edit { prefs ->
            val updated = decodeLocations(prefs[KEY_FAVORITES_JSON]).filterNot {
                it.point.distanceMetersTo(point) < DEDUPE_DISTANCE_METERS
            }
            prefs[KEY_FAVORITES_JSON] = encodeLocations(updated)
        }
    }

    suspend fun addRecent(label: String, subtitle: String, point: GeoPoint) {
        context.dataStore.edit { prefs ->
            val current = decodeLocations(prefs[KEY_RECENTS_JSON])
                .filterNot { it.point.distanceMetersTo(point) < DEDUPE_DISTANCE_METERS }
                .toMutableList()

            val cleanedLabel = label.trim().ifEmpty { point.formatCoordinates(5) }
            current.add(
                0,
                SavedLocation(
                    id = UUID.randomUUID().toString(),
                    label = cleanedLabel,
                    subtitle = subtitle.trim(),
                    point = point,
                    timestampMs = System.currentTimeMillis()
                )
            )
            prefs[KEY_RECENTS_JSON] = encodeLocations(current.take(MAX_RECENTS))
        }
    }

    suspend fun removeRecent(id: String) {
        context.dataStore.edit { prefs ->
            val updated = decodeLocations(prefs[KEY_RECENTS_JSON]).filterNot { it.id == id }
            prefs[KEY_RECENTS_JSON] = encodeLocations(updated)
        }
    }

    suspend fun clearRecents() {
        context.dataStore.edit { prefs ->
            prefs[KEY_RECENTS_JSON] = "[]"
        }
    }

    private fun decodeLocations(raw: String?): List<SavedLocation> {
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            json.decodeFromString(listSerializer, raw)
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun encodeLocations(items: List<SavedLocation>): String {
        return json.encodeToString(listSerializer, items)
    }

    companion object {
        private val KEY_ALTITUDE = doublePreferencesKey("mock_altitude_meters")
        private val KEY_ACCURACY = floatPreferencesKey("mock_accuracy_meters")
        private val KEY_INTERVAL_MS = longPreferencesKey("mock_update_interval_ms")
        private val KEY_JITTER_METERS = floatPreferencesKey("mock_jitter_radius_meters")
        private val KEY_MOCK_NETWORK = booleanPreferencesKey("mock_network_provider")
        private val KEY_PHOTON_URL = stringPreferencesKey("photon_base_url")
        private val KEY_MAP_STYLE = stringPreferencesKey("map_style_id")
        private val KEY_AUTO_DARK_MAP = booleanPreferencesKey("auto_dark_map")
        private val KEY_COORD_FORMAT = stringPreferencesKey("coordinate_format_id")
        private val KEY_FAVORITES_JSON = stringPreferencesKey("favorites_json")
        private val KEY_RECENTS_JSON = stringPreferencesKey("recents_json")
        private val KEY_LAST_MOCK_LAT = doublePreferencesKey("last_mock_lat")
        private val KEY_LAST_MOCK_LON = doublePreferencesKey("last_mock_lon")
        private val KEY_LAST_MOCK_LABEL = stringPreferencesKey("last_mock_label")

        const val DEDUPE_DISTANCE_METERS = 35.0
        private const val MAX_RECENTS = 25
    }
}
