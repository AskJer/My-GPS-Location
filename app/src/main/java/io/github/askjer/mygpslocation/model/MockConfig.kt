package io.github.askjer.mygpslocation.model

import kotlinx.serialization.Serializable

enum class MapStyleOption(
    val id: String,
    val displayName: String,
    val description: String,
    val styleUri: String,
    val isDark: Boolean = false
) {
    LIBERTY(
        id = "liberty",
        displayName = "Liberty",
        description = "Full-detail street map",
        styleUri = "https://tiles.openfreemap.org/styles/liberty",
        isDark = false
    ),
    BRIGHT(
        id = "bright",
        displayName = "Bright",
        description = "High-contrast clear labels",
        styleUri = "https://tiles.openfreemap.org/styles/bright",
        isDark = false
    ),
    POSITRON(
        id = "positron",
        displayName = "Positron",
        description = "Clean minimal light map",
        styleUri = "https://tiles.openfreemap.org/styles/positron",
        isDark = false
    ),
    DARK(
        id = "dark",
        displayName = "Dark",
        description = "Night-friendly dark basemap",
        styleUri = "https://tiles.openfreemap.org/styles/dark",
        isDark = true
    ),
    FIORD(
        id = "fiord",
        displayName = "Fiord",
        description = "Deep blue-slate dark map",
        styleUri = "https://tiles.openfreemap.org/styles/fiord",
        isDark = true
    );

    companion object {
        fun fromId(id: String?): MapStyleOption {
            return entries.firstOrNull { it.id == id } ?: LIBERTY
        }
    }
}

@Serializable
data class MockConfig(
    val altitudeMeters: Double = DEFAULT_ALTITUDE_METERS,
    val accuracyMeters: Float = DEFAULT_ACCURACY_METERS,
    val updateIntervalMs: Long = DEFAULT_UPDATE_INTERVAL_MS,
    val jitterRadiusMeters: Float = DEFAULT_JITTER_RADIUS_METERS,
    val mockNetworkProvider: Boolean = true,
    val photonBaseUrl: String = DEFAULT_PHOTON_BASE_URL,
    val mapStyleId: String = MapStyleOption.LIBERTY.id,
    val autoDarkMap: Boolean = false,
    val coordinateFormatId: String = CoordinateFormat.DECIMAL.id
) {
    val mapStyle: MapStyleOption
        get() = MapStyleOption.fromId(mapStyleId)

    val coordinateFormat: CoordinateFormat
        get() = CoordinateFormat.fromId(coordinateFormatId)

    fun resolveEffectiveMapStyle(isSystemDarkTheme: Boolean): MapStyleOption {
        val chosen = mapStyle
        return if (autoDarkMap && isSystemDarkTheme && !chosen.isDark) {
            MapStyleOption.DARK
        } else {
            chosen
        }
    }

    fun normalizedPhotonBaseUrl(): String {
        val trimmed = photonBaseUrl.trim().trimEnd('/')
        return if (isValidPhotonUrl(trimmed)) trimmed else DEFAULT_PHOTON_BASE_URL
    }

    companion object {
        const val DEFAULT_ALTITUDE_METERS = 15.0
        const val DEFAULT_ACCURACY_METERS = 3.5f
        const val DEFAULT_UPDATE_INTERVAL_MS = 1000L
        const val DEFAULT_JITTER_RADIUS_METERS = 0f
        const val DEFAULT_PHOTON_BASE_URL = "https://photon.komoot.io"

        const val MIN_ACCURACY_METERS = 1.0f
        const val MAX_ACCURACY_METERS = 100.0f
        const val MIN_UPDATE_INTERVAL_MS = 250L
        const val MAX_UPDATE_INTERVAL_MS = 10_000L
        const val MAX_JITTER_RADIUS_METERS = 25.0f

        fun isValidPhotonUrl(url: String): Boolean {
            val cleaned = url.trim()
            if (cleaned.isEmpty()) return false
            val lower = cleaned.lowercase()
            val hasValidScheme = lower.startsWith("https://") ||
                lower.startsWith("http://localhost") ||
                lower.startsWith("http://127.0.0.1") ||
                lower.startsWith("http://10.0.2.2")
            if (!hasValidScheme) return false
            val hostPart = cleaned.substringAfter("://").substringBefore('/')
            return hostPart.isNotBlank() && !hostPart.contains(' ')
        }
    }
}
