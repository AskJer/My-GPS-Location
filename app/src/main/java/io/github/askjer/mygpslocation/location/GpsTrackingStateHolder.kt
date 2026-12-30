package io.github.askjer.mygpslocation.location

import io.github.askjer.mygpslocation.model.TrackPoint
import io.github.askjer.mygpslocation.model.TrackingLog
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class GpsTrackingState(
    val isTracking: Boolean = false,
    val startedAtMs: Long = 0L,
    val points: List<TrackPoint> = emptyList(),
    val totalDistanceMeters: Double = 0.0,
    val lastPoint: TrackPoint? = null,
    val completedLogEvent: TrackingLog? = null,
    val errorMessage: String? = null
)

object GpsTrackingStateHolder {
    private val _state = MutableStateFlow(GpsTrackingState())
    val state: StateFlow<GpsTrackingState> = _state.asStateFlow()

    fun update(transform: (GpsTrackingState) -> GpsTrackingState) {
        _state.update(transform)
    }

    fun consumeCompletedLog() {
        _state.update { it.copy(completedLogEvent = null) }
    }

    fun clearError() {
        _state.update { it.copy(errorMessage = null) }
    }
}
