package io.github.askjer.mygpslocation.model

import kotlinx.serialization.Serializable

@Serializable
data class SavedLocation(
    val id: String,
    val label: String,
    val subtitle: String = "",
    val point: GeoPoint,
    val timestampMs: Long
)
