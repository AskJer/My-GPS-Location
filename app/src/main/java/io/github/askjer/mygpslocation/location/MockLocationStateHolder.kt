package io.github.askjer.mygpslocation.location

import io.github.askjer.mygpslocation.model.GeoPoint
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class MockMode {
    STATIC,
    JOYSTICK,
    GPX_ROUTE
}

data class MockLocationState(
    val isMocking: Boolean = false,
    val mode: MockMode = MockMode.STATIC,
    val activeTarget: GeoPoint? = null,
    val activeLabel: String? = null,
    val lastInjectedPoint: GeoPoint? = null,
    val currentSpeedMps: Float = 0f,
    val currentBearingDeg: Float = 0f,
    val lastUpdatedMs: Long? = null,
    val activeProviders: List<String> = emptyList(),
    val gpxRouteName: String? = null,
    val gpxDistanceTraveledMeters: Double = 0.0,
    val gpxTotalDistanceMeters: Double = 0.0,
    val gpxProgress: Float = 0f,
    val gpxIsPaused: Boolean = false,
    val gpxIsLooping: Boolean = false,
    val gpxFinished: Boolean = false,
    val gpxUseOriginalTiming: Boolean = false,
    val gpxElapsedTimeMs: Long = 0L,
    val gpxTotalDurationMs: Long = 0L,
    val gpxTimeScale: Float = 1.0f,
    val errorMessage: String? = null,
    val requiresMockPermission: Boolean = false
)

object MockLocationStateHolder {
    private val _state = MutableStateFlow(MockLocationState())
    val state: StateFlow<MockLocationState> = _state.asStateFlow()

    fun update(transform: (MockLocationState) -> MockLocationState) {
        _state.update(transform)
    }

    fun clearError() {
        _state.update { it.copy(errorMessage = null, requiresMockPermission = false) }
    }

    fun resetInactive(
        errorMessage: String? = null,
        requiresMockPermission: Boolean = false
    ) {
        _state.value = MockLocationState(
            isMocking = false,
            errorMessage = errorMessage,
            requiresMockPermission = requiresMockPermission
        )
    }
}
