package io.github.askjer.mygpslocation.ui

import android.app.Application
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.askjer.mygpslocation.MyGpsLocationApp
import io.github.askjer.mygpslocation.data.AppPreferencesRepository
import io.github.askjer.mygpslocation.gpx.GpxParser
import io.github.askjer.mygpslocation.gpx.GpxRoute
import io.github.askjer.mygpslocation.location.DeviceLocationReader
import io.github.askjer.mygpslocation.location.GeoMovementMath
import io.github.askjer.mygpslocation.location.MockLocationChecker
import io.github.askjer.mygpslocation.location.MockLocationService
import io.github.askjer.mygpslocation.location.MockLocationState
import io.github.askjer.mygpslocation.location.MockLocationStateHolder
import io.github.askjer.mygpslocation.location.MockMode
import io.github.askjer.mygpslocation.location.MockMotionController
import io.github.askjer.mygpslocation.location.MockSetupStatus
import io.github.askjer.mygpslocation.location.MovementSpeedPreset
import io.github.askjer.mygpslocation.model.GeoPoint
import io.github.askjer.mygpslocation.model.GeocodingResult
import io.github.askjer.mygpslocation.model.MockConfig
import io.github.askjer.mygpslocation.model.SavedLocation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class CameraMoveRequest(
    val requestId: Long,
    val target: GeoPoint,
    val zoom: Double? = null,
    val animate: Boolean = true,
    val durationMs: Int = 650
)

data class MainUiState(
    val selectedPoint: GeoPoint = GeoPoint(0.0, 0.0),
    val hasPositionedMap: Boolean = false,
    val selectedLabel: String = "Pan or search to choose a location",
    val selectedSubtitle: String = "",
    val isReverseGeocoding: Boolean = false,
    val realDeviceLocation: GeoPoint? = null,
    val isLocatingDevice: Boolean = false,
    val hasLocationPermission: Boolean = false,
    val setupStatus: MockSetupStatus = MockSetupStatus.MOCK_APP_NOT_SELECTED,
    val mockState: MockLocationState = MockLocationState(),
    val config: MockConfig = MockConfig(),
    val favorites: List<SavedLocation> = emptyList(),
    val recents: List<SavedLocation> = emptyList(),
    val searchQuery: String = "",
    val searchResults: List<GeocodingResult> = emptyList(),
    val isSearching: Boolean = false,
    val searchError: String? = null,
    val cameraMoveEvent: CameraMoveRequest? = null,
    val isJoystickVisible: Boolean = false,
    val joystickSpeedMps: Float = MovementSpeedPreset.WALK.speedMps,
    val loadedGpxRoute: GpxRoute? = null,
    val gpxSpeedMps: Float = MovementSpeedPreset.WALK.speedMps,
    val gpxLooping: Boolean = false,
    val showDevOptionsDialog: Boolean = false,
    val showSavedLocationsSheet: Boolean = false,
    val showSettingsSheet: Boolean = false,
    val showGpxSheet: Boolean = false,
    val showLicensesDialog: Boolean = false,
    val showSaveFavoriteDialog: Boolean = false,
    val photonTestStatus: String? = null,
    val isTestingPhoton: Boolean = false,
    val snackbarMessage: String? = null
) {
    val isCurrentSelectionFavorite: Boolean
        get() = hasPositionedMap && favorites.any {
            it.point.distanceMetersTo(selectedPoint) < AppPreferencesRepository.DEDUPE_DISTANCE_METERS
        }
}

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as MyGpsLocationApp
    private val repository = app.preferencesRepository
    private val photonClient = app.photonClient

    private val _uiState = MutableStateFlow(
        MainUiState(
            hasLocationPermission = DeviceLocationReader.hasLocationPermission(application),
            setupStatus = MockLocationChecker.getSetupStatus(application),
            loadedGpxRoute = MockMotionController.getGpxControl().route
        )
    )
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    private var cameraRequestCounter = 0L
    private var userManuallyPositioned = false
    private var lastAutoFollowedPoint: GeoPoint? = null
    private var searchJob: Job? = null
    private var reverseJob: Job? = null
    private var locateJob: Job? = null

    init {
        observeFlows()
        initializeDefaultMapCenter()
    }

    private fun observeFlows() {
        viewModelScope.launch {
            repository.configFlow.collect { config ->
                _uiState.update { it.copy(config = config) }
            }
        }
        viewModelScope.launch {
            repository.favoritesFlow.collect { favorites ->
                _uiState.update { it.copy(favorites = favorites) }
            }
        }
        viewModelScope.launch {
            repository.recentsFlow.collect { recents ->
                _uiState.update { it.copy(recents = recents) }
            }
        }
        viewModelScope.launch {
            MockLocationStateHolder.state.collect { mockState ->
                val activePoint = mockState.activeTarget
                val followPoint = if (mockState.isMocking &&
                    activePoint != null &&
                    (mockState.mode == MockMode.JOYSTICK ||
                        (mockState.mode == MockMode.GPX_ROUTE && !mockState.gpxIsPaused && !mockState.gpxFinished)) &&
                    (lastAutoFollowedPoint == null || lastAutoFollowedPoint!!.distanceMetersTo(activePoint) > 0.5)
                ) {
                    lastAutoFollowedPoint = activePoint
                    activePoint
                } else {
                    null
                }

                _uiState.update { current ->
                    current.copy(
                        mockState = mockState,
                        selectedPoint = followPoint ?: current.selectedPoint,
                        hasPositionedMap = current.hasPositionedMap || activePoint != null,
                        cameraMoveEvent = if (followPoint != null) {
                            nextCameraMove(
                                target = followPoint,
                                zoom = null,
                                animate = true,
                                durationMs = 220
                            )
                        } else {
                            current.cameraMoveEvent
                        },
                        isJoystickVisible = if (!mockState.isMocking) false else current.isJoystickVisible,
                        showDevOptionsDialog = current.showDevOptionsDialog || mockState.requiresMockPermission,
                        snackbarMessage = mockState.errorMessage ?: current.snackbarMessage
                    )
                }
                if (mockState.errorMessage != null || mockState.requiresMockPermission) {
                    MockLocationStateHolder.clearError()
                }
            }
        }
    }

    private fun initializeDefaultMapCenter() {
        val activeState = MockLocationStateHolder.state.value
        val activeTarget = activeState.activeTarget
        if (activeState.isMocking && activeTarget != null) {
            userManuallyPositioned = true
            _uiState.update {
                it.copy(
                    selectedPoint = activeTarget,
                    hasPositionedMap = true,
                    selectedLabel = activeState.activeLabel ?: activeTarget.formatCoordinates(5),
                    selectedSubtitle = "",
                    cameraMoveEvent = nextCameraMove(activeTarget, zoom = 15.5, animate = false)
                )
            }
            if (activeState.activeLabel.isNullOrBlank()) {
                scheduleReverseGeocode(activeTarget, debounceMs = 100L)
            }
        } else if (DeviceLocationReader.hasLocationPermission(app)) {
            centerOnRealDeviceLocation(userTriggered = false)
        }
    }

    fun refreshSystemStatus() {
        val hasPerm = DeviceLocationReader.hasLocationPermission(app)
        val status = MockLocationChecker.getSetupStatus(app)
        val previouslyHadPerm = _uiState.value.hasLocationPermission

        _uiState.update { current ->
            current.copy(
                hasLocationPermission = hasPerm,
                setupStatus = status,
                showDevOptionsDialog = if (status == MockSetupStatus.READY) false else current.showDevOptionsDialog
            )
        }

        if (hasPerm && !previouslyHadPerm && !userManuallyPositioned && !MockLocationStateHolder.state.value.isMocking) {
            centerOnRealDeviceLocation(userTriggered = false)
        }
    }

    fun onLocationPermissionResult(granted: Boolean) {
        _uiState.update { it.copy(hasLocationPermission = granted) }
        if (granted) {
            if (!MockLocationStateHolder.state.value.isMocking && !userManuallyPositioned) {
                centerOnRealDeviceLocation(userTriggered = false)
            }
        } else {
            showSnackbar("Location permission was denied. Grant it to center on your real location or emulate GPS.")
        }
    }

    fun centerOnRealDeviceLocation(userTriggered: Boolean) {
        if (MockLocationStateHolder.state.value.isMocking) {
            val activeTarget = MockLocationStateHolder.state.value.activeTarget
            if (activeTarget != null) {
                _uiState.update {
                    it.copy(
                        selectedPoint = activeTarget,
                        hasPositionedMap = true,
                        cameraMoveEvent = nextCameraMove(activeTarget, zoom = 15.5, animate = true)
                    )
                }
            }
            return
        }

        if (!DeviceLocationReader.hasLocationPermission(app)) {
            if (userTriggered) {
                showSnackbar("Grant location permission to center on your current device location.")
            }
            return
        }

        locateJob?.cancel()
        locateJob = viewModelScope.launch {
            _uiState.update { it.copy(isLocatingDevice = true) }

            val lastKnown = DeviceLocationReader.getBestLastKnownLocation(app)
            if (lastKnown != null && (userTriggered || !userManuallyPositioned)) {
                applyDeviceLocationFix(lastKnown, animate = userTriggered)
            }

            val fresh = DeviceLocationReader.requestFreshLocation(app)
            _uiState.update { it.copy(isLocatingDevice = false) }

            if (fresh != null) {
                _uiState.update { it.copy(realDeviceLocation = fresh) }
                if (userTriggered || !userManuallyPositioned) {
                    val movedNoticeably = lastKnown == null || lastKnown.distanceMetersTo(fresh) > 20.0
                    if (movedNoticeably || userTriggered) {
                        applyDeviceLocationFix(fresh, animate = true)
                    }
                }
            } else if (lastKnown == null && userTriggered) {
                showSnackbar("Could not get a GPS fix right now. Ensure device Location is turned on.")
            }
        }
    }

    private fun applyDeviceLocationFix(point: GeoPoint, animate: Boolean) {
        _uiState.update {
            it.copy(
                realDeviceLocation = point,
                selectedPoint = point,
                hasPositionedMap = true,
                cameraMoveEvent = nextCameraMove(point, zoom = 15.5, animate = animate)
            )
        }
        scheduleReverseGeocode(point, debounceMs = 150L)
    }

    fun onMapCameraSettled(point: GeoPoint, userGesture: Boolean) {
        if (!userGesture) return
        userManuallyPositioned = true
        _uiState.update {
            it.copy(
                selectedPoint = point,
                hasPositionedMap = true,
                searchResults = emptyList(),
                searchError = null
            )
        }
        scheduleReverseGeocode(point, debounceMs = 550L)
    }

    fun onMapTapped(point: GeoPoint) {
        userManuallyPositioned = true
        _uiState.update {
            it.copy(
                selectedPoint = point,
                hasPositionedMap = true,
                searchResults = emptyList(),
                searchError = null,
                cameraMoveEvent = nextCameraMove(point, zoom = null, animate = true)
            )
        }
        scheduleReverseGeocode(point, debounceMs = 250L)
    }

    fun onSearchQueryChanged(query: String) {
        _uiState.update { it.copy(searchQuery = query, searchError = null) }
        searchJob?.cancel()

        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            _uiState.update { it.copy(searchResults = emptyList(), isSearching = false, searchError = null) }
            return
        }

        val isDirectCoord = GeoPoint.parseCoordinates(trimmed) != null
        if (!isDirectCoord && trimmed.length < 3) {
            _uiState.update { it.copy(searchResults = emptyList(), isSearching = false) }
            return
        }

        searchJob = viewModelScope.launch {
            if (!isDirectCoord) {
                delay(450L)
            }
            executeSearch(trimmed)
        }
    }

    fun onSubmitSearch() {
        val trimmed = _uiState.value.searchQuery.trim()
        if (trimmed.isEmpty()) return
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            executeSearch(trimmed)
        }
    }

    fun clearSearch() {
        searchJob?.cancel()
        _uiState.update {
            it.copy(
                searchQuery = "",
                searchResults = emptyList(),
                isSearching = false,
                searchError = null
            )
        }
    }

    private suspend fun executeSearch(query: String) {
        _uiState.update { it.copy(isSearching = true, searchError = null) }
        val state = _uiState.value
        val bias = if (state.hasPositionedMap) state.selectedPoint else state.realDeviceLocation
        val result = photonClient.search(
            query = query,
            baseUrl = state.config.normalizedPhotonBaseUrl(),
            biasCenter = bias,
            limit = 6
        )

        result.fold(
            onSuccess = { matches ->
                _uiState.update {
                    it.copy(
                        searchResults = matches,
                        isSearching = false,
                        searchError = if (matches.isEmpty()) "No places found for \"$query\"" else null
                    )
                }
            },
            onFailure = { error ->
                _uiState.update {
                    it.copy(
                        searchResults = emptyList(),
                        isSearching = false,
                        searchError = error.message ?: "Search failed. Check your internet connection."
                    )
                }
            }
        )
    }

    fun onSearchResultSelected(result: GeocodingResult) {
        userManuallyPositioned = true
        reverseJob?.cancel()
        _uiState.update {
            it.copy(
                selectedPoint = result.point,
                hasPositionedMap = true,
                selectedLabel = result.displayName,
                selectedSubtitle = result.subtitle,
                isReverseGeocoding = false,
                searchQuery = result.displayName,
                searchResults = emptyList(),
                searchError = null,
                cameraMoveEvent = nextCameraMove(result.point, zoom = 16.0, animate = true)
            )
        }
        viewModelScope.launch {
            repository.addRecent(result.displayName, result.subtitle, result.point)
        }
    }

    fun onSavedLocationSelected(saved: SavedLocation) {
        userManuallyPositioned = true
        reverseJob?.cancel()
        _uiState.update {
            it.copy(
                selectedPoint = saved.point,
                hasPositionedMap = true,
                selectedLabel = saved.label,
                selectedSubtitle = saved.subtitle,
                isReverseGeocoding = false,
                searchResults = emptyList(),
                cameraMoveEvent = nextCameraMove(saved.point, zoom = 16.0, animate = true)
            )
        }
    }

    private fun scheduleReverseGeocode(point: GeoPoint, debounceMs: Long) {
        reverseJob?.cancel()
        reverseJob = viewModelScope.launch {
            delay(debounceMs)
            _uiState.update { it.copy(isReverseGeocoding = true) }
            val result = photonClient.reverse(
                point = point,
                baseUrl = _uiState.value.config.normalizedPhotonBaseUrl()
            )
            result.fold(
                onSuccess = { geocoded ->
                    _uiState.update { current ->
                        if (geocoded != null) {
                            current.copy(
                                selectedLabel = geocoded.displayName,
                                selectedSubtitle = geocoded.subtitle,
                                isReverseGeocoding = false
                            )
                        } else {
                            current.copy(
                                selectedLabel = point.formatCoordinates(5),
                                selectedSubtitle = "",
                                isReverseGeocoding = false
                            )
                        }
                    }
                },
                onFailure = {
                    _uiState.update { current ->
                        current.copy(
                            selectedLabel = point.formatCoordinates(5),
                            selectedSubtitle = "",
                            isReverseGeocoding = false
                        )
                    }
                }
            )
        }
    }

    fun startOrUpdateMocking(): Boolean {
        val state = _uiState.value
        val status = MockLocationChecker.getSetupStatus(app)
        _uiState.update { it.copy(setupStatus = status) }

        if (status != MockSetupStatus.READY) {
            _uiState.update { it.copy(showDevOptionsDialog = true) }
            return false
        }

        if (!DeviceLocationReader.hasLocationPermission(app)) {
            showSnackbar("Location permission is required by Android to run the GPS emulation service.")
            return false
        }

        val target = state.selectedPoint
        if (!target.isValid()) {
            showSnackbar("Select a valid location on the map first.")
            return false
        }

        // Switching to a manual pin cancels active GPX playback while keeping the loaded route.
        MockMotionController.stopRoutePlayback(keepLoadedRoute = true)

        val label = state.selectedLabel.takeIf {
            it.isNotBlank() && it != "Pan or search to choose a location"
        } ?: target.formatCoordinates(5)

        MockLocationService.startOrUpdate(
            context = app,
            target = target,
            label = label,
            config = state.config
        )

        viewModelScope.launch {
            repository.addRecent(label, state.selectedSubtitle, target)
        }
        return true
    }

    fun stopMocking() {
        lastAutoFollowedPoint = null
        _uiState.update { it.copy(isJoystickVisible = false) }
        MockLocationService.stop(app)
        showSnackbar("GPS emulation stopped. Device GPS restored.")
    }

    // --- Virtual Joystick ---

    fun toggleJoystickOverlay() {
        val current = _uiState.value
        if (current.isJoystickVisible) {
            MockMotionController.resetJoystick()
            _uiState.update { it.copy(isJoystickVisible = false) }
            return
        }

        // If not mocking yet, start mocking at the currently selected spot automatically.
        if (!current.mockState.isMocking) {
            val started = startOrUpdateMocking()
            if (!started) return
        } else if (current.mockState.mode == MockMode.GPX_ROUTE) {
            MockMotionController.stopRoutePlayback(keepLoadedRoute = true)
        }

        _uiState.update { it.copy(isJoystickVisible = true) }
    }

    fun onJoystickMoved(east: Float, north: Float) {
        val speed = _uiState.value.joystickSpeedMps
        MockMotionController.updateJoystick(east = east, north = north, maxSpeedMps = speed)
        if (east == 0f && north == 0f) {
            val active = MockLocationStateHolder.state.value.activeTarget
            if (active != null && active.isValid()) {
                scheduleReverseGeocode(active, debounceMs = 450L)
            }
        }
    }

    fun setJoystickSpeed(speedMps: Float) {
        val clamped = speedMps.coerceIn(0.5f, 40f)
        _uiState.update { it.copy(joystickSpeedMps = clamped) }
        val input = MockMotionController.getJoystickInput()
        MockMotionController.updateJoystick(input.east, input.north, clamped)
    }

    // --- GPX Route Import & Playback ---

    fun importGpxFromUri(uri: Uri) {
        viewModelScope.launch {
            val parsedResult = withContext(Dispatchers.IO) {
                runCatching {
                    val fileName = resolveDisplayName(uri) ?: "Imported GPX Route"
                    app.contentResolver.openInputStream(uri)?.use { stream ->
                        GpxParser.parse(stream, fallbackName = fileName.removeSuffix(".gpx"))
                    } ?: error("Could not read selected file.")
                }
            }

            parsedResult.fold(
                onSuccess = { route ->
                    applyLoadedRoute(route)
                    showSnackbar("Loaded \"${route.name}\" (${route.waypoints.size} points, ${GeoMovementMath.formatDistance(route.totalDistanceMeters)})")
                },
                onFailure = { error ->
                    showSnackbar("GPX import failed: ${error.message ?: "Invalid GPX file"}")
                }
            )
        }
    }

    fun createDemoRouteAtCurrentCenter() {
        val state = _uiState.value
        val center = if (state.hasPositionedMap && state.selectedPoint.isValid()) {
            state.selectedPoint
        } else {
            state.realDeviceLocation ?: GeoPoint(37.7749, -122.4194)
        }
        val demo = GpxParser.createDemoLoopRoute(
            center = center,
            radiusMeters = 220.0,
            altitudeMeters = state.config.altitudeMeters
        )
        applyLoadedRoute(demo)
        showSnackbar("Created demo GPX loop around current map view")
    }

    private fun applyLoadedRoute(route: GpxRoute) {
        userManuallyPositioned = true
        MockMotionController.setLoadedRoute(route)
        _uiState.update {
            it.copy(
                loadedGpxRoute = route,
                selectedPoint = route.startPoint,
                hasPositionedMap = true,
                selectedLabel = route.name,
                selectedSubtitle = "${route.waypoints.size} waypoints · ${GeoMovementMath.formatDistance(route.totalDistanceMeters)}",
                cameraMoveEvent = nextCameraMove(route.startPoint, zoom = 15.0, animate = true)
            )
        }
    }

    fun startOrResumeGpxPlayback() {
        val state = _uiState.value
        val route = state.loadedGpxRoute ?: return

        val status = MockLocationChecker.getSetupStatus(app)
        _uiState.update { it.copy(setupStatus = status) }
        if (status != MockSetupStatus.READY) {
            _uiState.update { it.copy(showGpxSheet = false, showDevOptionsDialog = true) }
            return
        }

        if (!DeviceLocationReader.hasLocationPermission(app)) {
            showSnackbar("Location permission is required to run GPX route playback.")
            return
        }

        val mock = state.mockState
        if (mock.isMocking && mock.mode == MockMode.GPX_ROUTE && mock.gpxIsPaused) {
            MockMotionController.setRoutePaused(false)
            return
        }

        val shouldReset = mock.gpxFinished || mock.mode != MockMode.GPX_ROUTE
        _uiState.update { it.copy(isJoystickVisible = false) }
        MockMotionController.startRoutePlayback(
            route = route,
            speedMps = state.gpxSpeedMps,
            looping = state.gpxLooping,
            resetDistance = shouldReset
        )
        MockLocationService.startOrUpdate(
            context = app,
            target = route.startPoint,
            label = route.name,
            config = state.config
        )
    }

    fun pauseGpxPlayback() {
        MockMotionController.setRoutePaused(true)
    }

    fun toggleGpxPauseResume() {
        val mock = _uiState.value.mockState
        if (mock.gpxFinished) {
            restartGpxPlayback()
        } else if (mock.gpxIsPaused) {
            MockMotionController.setRoutePaused(false)
        } else {
            MockMotionController.setRoutePaused(true)
        }
    }

    fun restartGpxPlayback() {
        val state = _uiState.value
        val route = state.loadedGpxRoute ?: return
        MockMotionController.startRoutePlayback(
            route = route,
            speedMps = state.gpxSpeedMps,
            looping = state.gpxLooping,
            resetDistance = true
        )
        if (!state.mockState.isMocking) {
            startOrResumeGpxPlayback()
        }
    }

    fun setGpxSpeed(speedMps: Float) {
        val clamped = speedMps.coerceIn(0.5f, 40f)
        _uiState.update { it.copy(gpxSpeedMps = clamped) }
        MockMotionController.setRouteSpeed(clamped)
    }

    fun setGpxLooping(looping: Boolean) {
        _uiState.update { it.copy(gpxLooping = looping) }
        MockMotionController.setRouteLooping(looping)
    }

    fun clearLoadedGpxRoute() {
        MockMotionController.stopRoutePlayback(keepLoadedRoute = false)
        _uiState.update { it.copy(loadedGpxRoute = null) }
    }

    private fun resolveDisplayName(uri: Uri): String? {
        return try {
            app.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (index >= 0) cursor.getString(index) else null
                    } else {
                        null
                    }
                }
        } catch (_: Exception) {
            null
        }
    }

    // --- Favorites, Recents & Settings ---

    fun onToggleFavoriteClicked() {
        val state = _uiState.value
        if (!state.hasPositionedMap) return
        if (state.isCurrentSelectionFavorite) {
            viewModelScope.launch {
                repository.removeFavoriteNear(state.selectedPoint)
                showSnackbar("Removed from favorites")
            }
        } else {
            _uiState.update { it.copy(showSaveFavoriteDialog = true) }
        }
    }

    fun saveCurrentAsFavorite(customLabel: String) {
        val state = _uiState.value
        _uiState.update { it.copy(showSaveFavoriteDialog = false) }
        viewModelScope.launch {
            repository.addFavorite(
                label = customLabel,
                subtitle = state.selectedSubtitle,
                point = state.selectedPoint
            )
            showSnackbar("Saved \"$customLabel\" to favorites")
        }
    }

    fun deleteFavorite(id: String) {
        viewModelScope.launch { repository.removeFavorite(id) }
    }

    fun deleteRecent(id: String) {
        viewModelScope.launch { repository.removeRecent(id) }
    }

    fun clearRecents() {
        viewModelScope.launch { repository.clearRecents() }
    }

    fun saveConfig(updated: MockConfig) {
        viewModelScope.launch {
            repository.updateConfig(updated)
            val mockState = MockLocationStateHolder.state.value
            val activeTarget = mockState.activeTarget
            if (mockState.isMocking && activeTarget != null) {
                MockLocationService.startOrUpdate(
                    context = app,
                    target = activeTarget,
                    label = mockState.activeLabel,
                    config = updated
                )
            }
            showSnackbar("Settings saved")
        }
    }

    fun testPhotonServer(url: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isTestingPhoton = true, photonTestStatus = null) }
            val result = photonClient.testEndpoint(url)
            _uiState.update {
                it.copy(
                    isTestingPhoton = false,
                    photonTestStatus = result.fold(
                        onSuccess = { msg -> msg },
                        onFailure = { err -> "Failed: ${err.message ?: "Unable to reach server"}" }
                    )
                )
            }
        }
    }

    fun openDeveloperOptions() {
        MockLocationChecker.openDeveloperOptionsOrSettings(app)
    }

    fun setShowDevOptionsDialog(show: Boolean) {
        if (show) {
            _uiState.update {
                it.copy(
                    setupStatus = MockLocationChecker.getSetupStatus(app),
                    showDevOptionsDialog = true
                )
            }
        } else {
            _uiState.update { it.copy(showDevOptionsDialog = false) }
        }
    }

    fun setShowSavedLocationsSheet(show: Boolean) {
        _uiState.update { it.copy(showSavedLocationsSheet = show) }
    }

    fun setShowSettingsSheet(show: Boolean) {
        _uiState.update {
            it.copy(
                showSettingsSheet = show,
                photonTestStatus = if (show) null else it.photonTestStatus
            )
        }
    }

    fun setShowGpxSheet(show: Boolean) {
        _uiState.update { it.copy(showGpxSheet = show) }
    }

    fun setShowLicensesDialog(show: Boolean) {
        _uiState.update { it.copy(showLicensesDialog = show) }
    }

    fun setShowSaveFavoriteDialog(show: Boolean) {
        _uiState.update { it.copy(showSaveFavoriteDialog = show) }
    }

    fun consumeSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    private fun showSnackbar(message: String) {
        _uiState.update { it.copy(snackbarMessage = message) }
    }

    private fun nextCameraMove(
        target: GeoPoint,
        zoom: Double?,
        animate: Boolean,
        durationMs: Int = 650
    ): CameraMoveRequest {
        cameraRequestCounter += 1
        return CameraMoveRequest(
            requestId = cameraRequestCounter,
            target = target,
            zoom = zoom,
            animate = animate,
            durationMs = durationMs
        )
    }
}
