package io.github.askjer.mygpslocation.model

data class GeocodingResult(
    val displayName: String,
    val subtitle: String,
    val point: GeoPoint,
    val fullAddress: String
)
