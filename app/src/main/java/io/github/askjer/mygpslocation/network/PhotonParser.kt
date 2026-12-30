package io.github.askjer.mygpslocation.network

import io.github.askjer.mygpslocation.model.GeoPoint
import io.github.askjer.mygpslocation.model.GeocodingResult
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
internal data class PhotonFeatureCollection(
    val features: List<PhotonFeature> = emptyList()
)

@Serializable
internal data class PhotonFeature(
    val geometry: PhotonGeometry? = null,
    val properties: PhotonProperties? = null
)

@Serializable
internal data class PhotonGeometry(
    val coordinates: List<Double> = emptyList()
)

@Serializable
internal data class PhotonProperties(
    val name: String? = null,
    val housenumber: String? = null,
    val street: String? = null,
    val district: String? = null,
    val locality: String? = null,
    val city: String? = null,
    val county: String? = null,
    val state: String? = null,
    val postcode: String? = null,
    val country: String? = null,
    @SerialName("osm_value")
    val osmValue: String? = null
)

object PhotonParser {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    fun parseFeatureCollection(rawJson: String): List<GeocodingResult> {
        if (rawJson.isBlank()) return emptyList()
        val collection = json.decodeFromString(PhotonFeatureCollection.serializer(), rawJson)
        val seen = linkedSetOf<String>()

        return collection.features.mapNotNull { feature ->
            val coords = feature.geometry?.coordinates ?: return@mapNotNull null
            if (coords.size < 2) return@mapNotNull null
            // GeoJSON coordinates are [longitude, latitude]
            val point = GeoPoint(latitude = coords[1], longitude = coords[0])
            if (!point.isValid()) return@mapNotNull null

            val props = feature.properties ?: PhotonProperties()
            val formatted = formatResult(props, point)
            val dedupeKey = "${formatted.displayName.lowercase()}|${formatted.subtitle.lowercase()}"
            if (seen.add(dedupeKey)) formatted else null
        }
    }

    internal fun formatResult(props: PhotonProperties, point: GeoPoint): GeocodingResult {
        val streetLine = listOfNotNull(
            props.housenumber?.trim()?.takeIf { it.isNotEmpty() },
            props.street?.trim()?.takeIf { it.isNotEmpty() }
        ).joinToString(" ").takeIf { it.isNotEmpty() }

        val placeName = props.name?.trim()?.takeIf { it.isNotEmpty() }
        val localityPart = props.city?.trim()?.takeIf { it.isNotEmpty() }
            ?: props.locality?.trim()?.takeIf { it.isNotEmpty() }
            ?: props.district?.trim()?.takeIf { it.isNotEmpty() }
            ?: props.county?.trim()?.takeIf { it.isNotEmpty() }

        val primaryTitle = when {
            placeName != null && streetLine != null && !placeName.equals(streetLine, ignoreCase = true) ->
                placeName
            streetLine != null -> streetLine
            placeName != null -> placeName
            localityPart != null -> localityPart
            !props.state.isNullOrBlank() -> props.state.trim()
            !props.country.isNullOrBlank() -> props.country.trim()
            else -> point.formatCoordinates(5)
        }

        val subtitleParts = linkedSetOf<String>()
        if (streetLine != null && !streetLine.equals(primaryTitle, ignoreCase = true)) {
            subtitleParts.add(streetLine)
        }
        listOfNotNull(
            localityPart,
            props.state?.trim()?.takeIf { it.isNotEmpty() },
            props.postcode?.trim()?.takeIf { it.isNotEmpty() },
            props.country?.trim()?.takeIf { it.isNotEmpty() }
        ).forEach { part ->
            if (!part.equals(primaryTitle, ignoreCase = true) &&
                subtitleParts.none { it.equals(part, ignoreCase = true) }
            ) {
                subtitleParts.add(part)
            }
        }

        val subtitle = subtitleParts.joinToString(", ")
        val fullAddress = if (subtitle.isNotEmpty()) {
            "$primaryTitle, $subtitle"
        } else {
            primaryTitle
        }

        return GeocodingResult(
            displayName = primaryTitle,
            subtitle = subtitle,
            point = point,
            fullAddress = fullAddress
        )
    }
}
