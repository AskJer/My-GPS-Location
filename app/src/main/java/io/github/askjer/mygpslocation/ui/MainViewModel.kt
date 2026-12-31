package io.github.askjer.mygpslocation.ui

import android.app.Application
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.askjer.mygpslocation.MyGpsLocationApp
import io.github.askjer.mygpslocation.data.AppPreferencesRepository
import io.github.askjer.mygpslocation.data.MediaStorageHelper
import io.github.askjer.mygpslocation.data.PhotoExifHelper
import io.github.askjer.mygpslocation.export.BackupArchiveManager
import io.github.askjer.mygpslocation.export.GeoFormatExporter
import io.github.askjer.mygpslocation.export.HtmlReportExporter
import io.github.askjer.mygpslocation.gpx.GpxParser
import io.github.askjer.mygpslocation.gpx.GpxRoute
import io.github.askjer.mygpslocation.gpx.GpxWaypoint
import io.github.askjer.mygpslocation.location.DeviceLocationReader
import io.github.askjer.mygpslocation.location.FloatingJoystickService
import io.github.askjer.mygpslocation.location.GeoMovementMath
import io.github.askjer.mygpslocation.location.GpsTrackingService
import io.github.askjer.mygpslocation.location.GpsTrackingState
import io.github.askjer.mygpslocation.location.GpsTrackingStateHolder
import io.github.askjer.mygpslocation.location.MockLocationChecker
import io.github.askjer.mygpslocation.location.MockLocationService
import io.github.askjer.mygpslocation.location.MockLocationState
import io.github.askjer.mygpslocation.location.MockLocationStateHolder
import io.github.askjer.mygpslocation.location.MockMode
import io.github.askjer.mygpslocation.location.MockMotionController
import io.github.askjer.mygpslocation.location.MockSetupStatus
import io.github.askjer.mygpslocation.location.MovementSpeedPreset
import io.github.askjer.mygpslocation.map.MapSnapshotGenerator
import io.github.askjer.mygpslocation.map.OfflineMapManager
import io.github.askjer.mygpslocation.map.OfflineRegionSummary
import io.github.askjer.mygpslocation.map.ViewportBounds
import io.github.askjer.mygpslocation.model.GeoPoint
import io.github.askjer.mygpslocation.model.GeocodingResult
import io.github.askjer.mygpslocation.model.LocationTagRecord
import io.github.askjer.mygpslocation.model.MapStyleOption
import io.github.askjer.mygpslocation.model.MockConfig
import io.github.askjer.mygpslocation.model.SavedLocation
import io.github.askjer.mygpslocation.model.TrackWaypoint
import io.github.askjer.mygpslocation.model.TrackingLog
import io.github.askjer.mygpslocation.ui.components.LocationTagDraft
import io.github.askjer.mygpslocation.ui.components.TrackWaypointDraft
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

data class CameraMoveRequest(
    val requestId: Long,
    val target: GeoPoint,
    val zoom: Double? = null,
    val animate: Boolean = true,
    val durationMs: Int = 650
)

data class PendingTextExport(
    val suggestedFileName: String,
    val mimeType: String,
    val content: String
)

data class MainUiState(
    val selectedPoint: GeoPoint = GeoPoint(0.0, 0.0),
    val currentMapZoom: Double = LocationTagRecord.DEFAULT_TAG_ZOOM,
    val visibleViewportBounds: ViewportBounds? = null,
    val hasPositionedMap: Boolean = false,
    val selectedLabel: String = "Pan or search to choose a location",
    val selectedSubtitle: String = "",
    val isReverseGeocoding: Boolean = false,
    val realDeviceLocation: GeoPoint? = null,
    val isLocatingDevice: Boolean = false,
    val hasLocationPermission: Boolean = false,
    val setupStatus: MockSetupStatus = MockSetupStatus.MOCK_APP_NOT_SELECTED,
    val mockState: MockLocationState = MockLocationState(),
    val trackingState: GpsTrackingState = GpsTrackingState(),
    val config: MockConfig = MockConfig(),
    val favorites: List<SavedLocation> = emptyList(),
    val recents: List<SavedLocation> = emptyList(),
    val locationTags: List<LocationTagRecord> = emptyList(),
    val trackingLogs: List<TrackingLog> = emptyList(),
    val savedTrackOverlayId: String? = null,
    val isDrawingRoute: Boolean = false,
    val drawnRoutePoints: List<GeoPoint> = emptyList(),
    val isSnappingRoads: Boolean = false,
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
    val gpxUseOriginalTiming: Boolean = false,
    val gpxTimeScale: Float = 1.0f,
    val showDevOptionsDialog: Boolean = false,
    val showSavedLocationsSheet: Boolean = false,
    val savedLocationsInitialTab: Int = 0,
    val showSettingsSheet: Boolean = false,
    val showGpxSheet: Boolean = false,
    val showLicensesDialog: Boolean = false,
    val showSaveFavoriteDialog: Boolean = false,
    val showOfflineMapsDialog: Boolean = false,
    val offlineRegions: List<OfflineRegionSummary> = emptyList(),
    val offlineDownloadProgress: Float? = null,
    val offlineDownloadStatus: String? = null,
    val tagDraft: LocationTagDraft? = null,
    val waypointDraft: TrackWaypointDraft? = null,
    val showTagZoomPrompt: Boolean = false,
    val viewingTagId: String? = null,
    val viewingTrackId: String? = null,
    val busyOverlayMessage: String? = null,
    val photonTestStatus: String? = null,
    val isTestingPhoton: Boolean = false,
    val snackbarMessage: String? = null
) {
    val isCurrentSelectionFavorite: Boolean
        get() = hasPositionedMap && favorites.any {
            it.point.distanceMetersTo(selectedPoint) < AppPreferencesRepository.DEDUPE_DISTANCE_METERS
        }

    val viewingTag: LocationTagRecord?
        get() = viewingTagId?.let { id -> locationTags.firstOrNull { it.id == id } }

    val viewingTrack: TrackingLog?
        get() = viewingTrackId?.let { id -> trackingLogs.firstOrNull { it.id == id } }

    val savedTrackOverlayLog: TrackingLog?
        get() = savedTrackOverlayId?.let { id -> trackingLogs.firstOrNull { it.id == id } }

    val drawnRouteDistanceMeters: Double
        get() {
            if (drawnRoutePoints.size < 2) return 0.0
            var total = 0.0
            for (i in 1 until drawnRoutePoints.size) {
                total += drawnRoutePoints[i - 1].distanceMetersTo(drawnRoutePoints[i])
            }
            return total
        }
}

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as MyGpsLocationApp
    private val repository = app.preferencesRepository
    private val recordsRepository = app.recordsRepository
    private val photonClient = app.photonClient
    private val osrmRouteClient = app.osrmRouteClient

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
    private var pendingTextExport: PendingTextExport? = null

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
            recordsRepository.locationTagsFlow.collect { tags ->
                _uiState.update { it.copy(locationTags = tags) }
            }
        }
        viewModelScope.launch {
            recordsRepository.trackingLogsFlow.collect { logs ->
                _uiState.update { current ->
                    val overlayStillExists = current.savedTrackOverlayId != null &&
                        logs.any { it.id == current.savedTrackOverlayId }
                    current.copy(
                        trackingLogs = logs,
                        savedTrackOverlayId = if (overlayStillExists) current.savedTrackOverlayId else null
                    )
                }
            }
        }
        viewModelScope.launch {
            GpsTrackingStateHolder.state.collect { trackState ->
                val completed = trackState.completedLogEvent
                _uiState.update { current ->
                    current.copy(
                        trackingState = trackState,
                        viewingTrackId = completed?.id ?: current.viewingTrackId,
                        snackbarMessage = trackState.errorMessage
                            ?: if (completed != null) {
                                "Saved tracking log (${GeoMovementMath.formatDistance(completed.totalDistanceMeters)})"
                            } else {
                                current.snackbarMessage
                            }
                    )
                }
                if (completed != null) {
                    GpsTrackingStateHolder.consumeCompletedLog()
                }
                if (trackState.errorMessage != null) {
                    GpsTrackingStateHolder.clearError()
                }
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
            showSnackbar("Location permission was denied. Grant it to center on your real location, track GPS, or emulate GPS.")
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

    fun onMapCameraSettled(
        point: GeoPoint,
        zoom: Double,
        bounds: ViewportBounds?,
        userGesture: Boolean
    ) {
        _uiState.update {
            it.copy(
                currentMapZoom = zoom.coerceIn(
                    LocationTagRecord.MIN_TAG_ZOOM,
                    LocationTagRecord.MAX_TAG_ZOOM
                ),
                visibleViewportBounds = bounds ?: it.visibleViewportBounds
            )
        }
        if (!userGesture || _uiState.value.isDrawingRoute) return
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
        if (_uiState.value.isDrawingRoute) {
            addDrawnRoutePoint(point)
            return
        }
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

    fun onTagPinTapped(tagId: String) {
        val exists = _uiState.value.locationTags.any { it.id == tagId }
        if (exists) {
            _uiState.update { it.copy(viewingTagId = tagId) }
        }
    }

    // --- GPS Tracking, Pause/Resume, Mid-Track Waypoints & Main Map Overlay ---

    fun toggleGpsTracking() {
        val currentlyTracking = _uiState.value.trackingState.isTracking
        if (currentlyTracking) {
            GpsTrackingService.stop(app)
        } else {
            if (!DeviceLocationReader.hasLocationPermission(app)) {
                showSnackbar("Location permission is required to record a GPS track.")
                return
            }
            GpsTrackingService.start(app)
            showSnackbar("GPS tracking started")
        }
    }

    fun toggleTrackPauseResume() {
        val track = _uiState.value.trackingState
        if (!track.isTracking) return
        if (track.isPaused) {
            GpsTrackingService.resume(app)
            showSnackbar("GPS tracking resumed")
        } else {
            GpsTrackingService.pause(app)
            showSnackbar("GPS tracking paused")
        }
    }

    fun openLiveTrackWaypointDialog() {
        val state = _uiState.value
        val track = state.trackingState
        if (!track.isTracking) return
        val point = track.lastPoint?.toGeoPoint()
            ?: state.realDeviceLocation
            ?: state.selectedPoint.takeIf { state.hasPositionedMap && it.isValid() }
            ?: GeoPoint(0.0, 0.0)
        val altitude = track.lastPoint?.altitudeMeters
        val wpNumber = track.waypoints.size + 1
        _uiState.update {
            it.copy(
                waypointDraft = TrackWaypointDraft(
                    title = "Waypoint $wpNumber",
                    notes = "",
                    point = point,
                    altitudeMeters = altitude,
                    photoFileName = null
                )
            )
        }
    }

    fun updateWaypointDraftTitle(title: String) {
        _uiState.update { state ->
            state.copy(waypointDraft = state.waypointDraft?.copy(title = title))
        }
    }

    fun updateWaypointDraftNotes(notes: String) {
        _uiState.update { state ->
            state.copy(waypointDraft = state.waypointDraft?.copy(notes = notes))
        }
    }

    fun saveLiveTrackWaypoint() {
        val draft = _uiState.value.waypointDraft ?: return
        val now = System.currentTimeMillis()
        val wp = TrackWaypoint(
            id = UUID.randomUUID().toString(),
            title = draft.title.trim().ifEmpty { "Waypoint" },
            notes = draft.notes.trim(),
            point = draft.point,
            altitudeMeters = draft.altitudeMeters,
            timestampMs = now,
            photoFileName = draft.photoFileName
        )
        GpsTrackingStateHolder.addLiveWaypoint(wp)
        _uiState.update { it.copy(waypointDraft = null) }

        wp.photoFileName?.let { fileName ->
            viewModelScope.launch(Dispatchers.IO) {
                PhotoExifHelper.writeTrackWaypointExif(
                    photoFile = MediaStorageHelper.photoFile(app, fileName),
                    waypoint = wp
                )
            }
        }
        showSnackbar("Added waypoint \"${wp.title}\" to live track")
    }

    fun cancelWaypointDraft() {
        val draft = _uiState.value.waypointDraft
        _uiState.update { it.copy(waypointDraft = null) }
        draft?.photoFileName?.let { fileName ->
            viewModelScope.launch(Dispatchers.IO) {
                MediaStorageHelper.deletePhotoFile(app, fileName)
            }
        }
    }

    fun toggleOverlayTrackOnMainMap(log: TrackingLog) {
        val currentId = _uiState.value.savedTrackOverlayId
        if (currentId == log.id) {
            _uiState.update { it.copy(savedTrackOverlayId = null) }
            showSnackbar("Hid track overlay from main map")
        } else {
            val startPt = log.points.firstOrNull()?.toGeoPoint()
            _uiState.update {
                it.copy(
                    savedTrackOverlayId = log.id,
                    viewingTrackId = null,
                    cameraMoveEvent = startPt?.let { pt ->
                        nextCameraMove(pt, zoom = 14.5, animate = true)
                    } ?: it.cameraMoveEvent
                )
            }
            showSnackbar("Showing \"${log.title}\" on main map")
        }
    }

    fun clearSavedTrackOverlay() {
        _uiState.update { it.copy(savedTrackOverlayId = null) }
    }

    fun openTrackingLogDetail(log: TrackingLog) {
        _uiState.update { it.copy(viewingTrackId = log.id) }
    }

    fun closeTrackingLogDetail() {
        _uiState.update { it.copy(viewingTrackId = null) }
    }

    fun updateTrackingLogDetails(log: TrackingLog, title: String, notes: String) {
        viewModelScope.launch {
            recordsRepository.upsertTrackingLog(log.copy(title = title, notes = notes))
            showSnackbar("Tracking log updated")
        }
    }

    fun deleteTrackingLog(id: String) {
        viewModelScope.launch {
            recordsRepository.deleteTrackingLog(id)
            _uiState.update { current ->
                current.copy(
                    viewingTrackId = if (current.viewingTrackId == id) null else current.viewingTrackId,
                    savedTrackOverlayId = if (current.savedTrackOverlayId == id) null else current.savedTrackOverlayId
                )
            }
            showSnackbar("Tracking log deleted")
        }
    }

    fun loadTrackingLogAsGpxRoute(log: TrackingLog) {
        if (log.points.size < 2) {
            showSnackbar("Need at least 2 points to replay as a GPX route.")
            return
        }
        val route = GpxRoute(
            name = log.title,
            waypoints = log.points.map {
                GpxWaypoint(
                    point = it.toGeoPoint(),
                    elevationMeters = it.altitudeMeters,
                    timestampMs = it.timestampMs
                )
            },
            totalDistanceMeters = log.totalDistanceMeters
        )
        applyLoadedRoute(route, preferOriginalTiming = route.hasOriginalTiming)
        _uiState.update { it.copy(viewingTrackId = null, showGpxSheet = true) }
    }

    // --- Custom Tap-to-Draw Route & Optional OSRM Road Snapping ---

    fun startDrawRouteMode() {
        _uiState.update {
            it.copy(
                showGpxSheet = false,
                isJoystickVisible = false,
                isDrawingRoute = true,
                drawnRoutePoints = emptyList(),
                isSnappingRoads = false
            )
        }
        showSnackbar("Tap anywhere on the map to place route points")
    }

    fun addDrawnRoutePoint(point: GeoPoint) {
        if (!point.isValid()) return
        _uiState.update { state ->
            state.copy(drawnRoutePoints = state.drawnRoutePoints + point)
        }
    }

    fun undoDrawnRoutePoint() {
        _uiState.update { state ->
            if (state.drawnRoutePoints.isEmpty()) state
            else state.copy(drawnRoutePoints = state.drawnRoutePoints.dropLast(1))
        }
    }

    fun cancelDrawRouteMode() {
        _uiState.update {
            it.copy(
                isDrawingRoute = false,
                drawnRoutePoints = emptyList(),
                isSnappingRoads = false
            )
        }
    }

    fun snapDrawnRouteToRoads() {
        val points = _uiState.value.drawnRoutePoints
        if (points.size < 2) {
            showSnackbar("Tap at least 2 points on the map before snapping to roads.")
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isSnappingRoads = true) }
            val result = osrmRouteClient.snapToRoads(points)
            result.fold(
                onSuccess = { snapped ->
                    _uiState.update {
                        it.copy(
                            drawnRoutePoints = snapped,
                            isSnappingRoads = false
                        )
                    }
                    showSnackbar("Snapped route to roads (${snapped.size} points via OSRM)")
                },
                onFailure = { err ->
                    _uiState.update { it.copy(isSnappingRoads = false) }
                    showSnackbar("Road snap failed: ${err.message ?: "Check connection"}")
                }
            )
        }
    }

    fun finishDrawRoute() {
        val points = _uiState.value.drawnRoutePoints
        if (points.size < 2) {
            showSnackbar("Add at least 2 points to build a route.")
            return
        }
        val alt = _uiState.value.config.altitudeMeters
        var totalMeters = 0.0
        for (i in 1 until points.size) {
            totalMeters += points[i - 1].distanceMetersTo(points[i])
        }
        val stamp = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
        val route = GpxRoute(
            name = "Custom Route · $stamp",
            waypoints = points.map { GpxWaypoint(it, alt) },
            totalDistanceMeters = totalMeters
        )
        _uiState.update {
            it.copy(
                isDrawingRoute = false,
                drawnRoutePoints = emptyList(),
                isSnappingRoads = false,
                showGpxSheet = true
            )
        }
        applyLoadedRoute(route)
        showSnackbar("Created custom route (${points.size} pts · ${GeoMovementMath.formatDistance(totalMeters)})")
    }

    // --- Offline Street Maps (MapLibre OfflineManager) ---

    fun openOfflineMapsDialog() {
        _uiState.update { it.copy(showOfflineMapsDialog = true) }
        refreshOfflineRegions()
    }

    fun closeOfflineMapsDialog() {
        _uiState.update { it.copy(showOfflineMapsDialog = false) }
    }

    fun refreshOfflineRegions() {
        viewModelScope.launch {
            val regions = OfflineMapManager.listRegions(app)
            _uiState.update { it.copy(offlineRegions = regions) }
        }
    }

    fun downloadCurrentViewportOffline(
        name: String,
        maxZoom: Int,
        effectiveStyleUri: String
    ) {
        val bounds = _uiState.value.visibleViewportBounds
        if (bounds == null) {
            showSnackbar("Wait for the map to finish loading before downloading an offline area.")
            return
        }
        _uiState.update {
            it.copy(
                offlineDownloadProgress = 0.02f,
                offlineDownloadStatus = "Starting offline tile download…"
            )
        }
        OfflineMapManager.startDownload(
            context = app,
            name = name,
            bounds = bounds,
            styleUri = effectiveStyleUri,
            minZoom = 10,
            maxZoom = maxZoom,
            onProgress = { completed, required ->
                val frac = if (required > 0L) (completed.toFloat() / required.toFloat()) else 0.05f
                _uiState.update {
                    it.copy(
                        offlineDownloadProgress = frac.coerceIn(0f, 1f),
                        offlineDownloadStatus = "Downloading tiles: $completed / $required"
                    )
                }
            },
            onComplete = {
                _uiState.update {
                    it.copy(
                        offlineDownloadProgress = null,
                        offlineDownloadStatus = null
                    )
                }
                showSnackbar("Offline map \"$name\" downloaded")
                refreshOfflineRegions()
            },
            onError = { errMsg ->
                _uiState.update {
                    it.copy(
                        offlineDownloadProgress = null,
                        offlineDownloadStatus = null
                    )
                }
                showSnackbar("Offline download failed: $errMsg")
            }
        )
    }

    fun deleteOfflineRegion(regionId: Long) {
        viewModelScope.launch {
            val deleted = OfflineMapManager.deleteRegion(app, regionId)
            if (deleted) {
                showSnackbar("Deleted offline map region")
                refreshOfflineRegions()
            } else {
                showSnackbar("Could not delete offline map region")
            }
        }
    }

    // --- Location Tagging (Notes, Photos & Save-Time Map Zoom Prompt) ---

    fun openNewLocationTagEditor() {
        val state = _uiState.value
        val point = when {
            state.hasPositionedMap && state.selectedPoint.isValid() -> state.selectedPoint
            state.realDeviceLocation != null -> state.realDeviceLocation
            else -> GeoPoint(0.0, 0.0)
        }
        val defaultTitle = state.selectedLabel.takeIf {
            it.isNotBlank() && it != "Pan or search to choose a location"
        } ?: point.formatCoordinates(5)

        val lastRealFix = if (!state.mockState.isMocking) {
            DeviceLocationReader.getBestLastKnownFix(app)
        } else {
            null
        }
        val useRealFixMeta = lastRealFix != null && lastRealFix.point.distanceMetersTo(point) < 50.0

        _uiState.update {
            it.copy(
                tagDraft = LocationTagDraft(
                    title = defaultTitle,
                    addressSubtitle = state.selectedSubtitle,
                    point = point,
                    altitudeMeters = when {
                        state.mockState.isMocking -> state.config.altitudeMeters
                        useRealFixMeta -> lastRealFix.altitudeMeters
                        else -> null
                    },
                    accuracyMeters = when {
                        state.mockState.isMocking -> state.config.accuracyMeters
                        useRealFixMeta -> lastRealFix.accuracyMeters
                        else -> null
                    },
                    mapZoomLevel = state.currentMapZoom.coerceIn(
                        LocationTagRecord.MIN_TAG_ZOOM,
                        LocationTagRecord.MAX_TAG_ZOOM
                    )
                ),
                showTagZoomPrompt = false
            )
        }
    }

    fun openEditLocationTag(record: LocationTagRecord) {
        _uiState.update {
            it.copy(
                viewingTagId = null,
                tagDraft = LocationTagDraft(
                    editingId = record.id,
                    title = record.title,
                    addressSubtitle = record.addressSubtitle,
                    notes = record.notes,
                    point = record.point,
                    altitudeMeters = record.altitudeMeters,
                    accuracyMeters = record.accuracyMeters,
                    mapZoomLevel = record.mapZoomLevel,
                    photos = record.photos,
                    createdAtMs = record.createdAtMs
                ),
                showTagZoomPrompt = false
            )
        }
    }

    fun updateTagDraftTitle(title: String) {
        _uiState.update { state ->
            state.copy(tagDraft = state.tagDraft?.copy(title = title))
        }
    }

    fun updateTagDraftNotes(notes: String) {
        _uiState.update { state ->
            state.copy(tagDraft = state.tagDraft?.copy(notes = notes))
        }
    }

    fun snapTagDraftToCurrentGps() {
        viewModelScope.launch {
            val activeMock = MockLocationStateHolder.state.value
            val gpsFix = if (activeMock.isMocking && activeMock.activeTarget != null) {
                io.github.askjer.mygpslocation.location.DeviceLocationFix(
                    point = activeMock.activeTarget,
                    altitudeMeters = _uiState.value.config.altitudeMeters,
                    accuracyMeters = _uiState.value.config.accuracyMeters
                )
            } else {
                DeviceLocationReader.requestFreshFix(app, timeoutMs = 6_000L)
                    ?: DeviceLocationReader.getBestLastKnownFix(app)
            }

            if (gpsFix == null) {
                showSnackbar("Could not get a current GPS fix right now.")
                return@launch
            }

            _uiState.update { state ->
                state.copy(
                    tagDraft = state.tagDraft?.copy(
                        point = gpsFix.point,
                        altitudeMeters = gpsFix.altitudeMeters,
                        accuracyMeters = gpsFix.accuracyMeters
                    )
                )
            }

            val reverse = photonClient.reverse(gpsFix.point, _uiState.value.config.normalizedPhotonBaseUrl())
            reverse.getOrNull()?.let { geocoded ->
                _uiState.update { state ->
                    val draft = state.tagDraft ?: return@update state
                    state.copy(
                        tagDraft = draft.copy(
                            title = if (draft.title.isBlank() || GeoPoint.parseCoordinates(draft.title) != null) {
                                geocoded.displayName
                            } else {
                                draft.title
                            },
                            addressSubtitle = geocoded.subtitle
                        )
                    )
                }
            }
            showSnackbar("Updated coordinates to current GPS position")
        }
    }

    fun attachPhotoFromUri(uri: Uri, cleanupFile: File? = null) {
        viewModelScope.launch {
            val imported = withContext(Dispatchers.IO) {
                try {
                    MediaStorageHelper.importPhotoFromUri(app, uri)
                } finally {
                    try {
                        cleanupFile?.delete()
                    } catch (_: Exception) {
                    }
                }
            }
            if (imported != null) {
                val replacingWaypointPhoto = _uiState.value.waypointDraft?.photoFileName
                if (_uiState.value.waypointDraft != null) {
                    _uiState.update { state ->
                        val wpDraft = state.waypointDraft ?: return@update state
                        state.copy(waypointDraft = wpDraft.copy(photoFileName = imported.fileName))
                    }
                    if (!replacingWaypointPhoto.isNullOrBlank()) {
                        withContext(Dispatchers.IO) {
                            MediaStorageHelper.deletePhotoFile(app, replacingWaypointPhoto)
                        }
                    }
                } else {
                    _uiState.update { state ->
                        val draft = state.tagDraft ?: return@update state
                        state.copy(tagDraft = draft.copy(photos = draft.photos + imported))
                    }
                }
            } else {
                showSnackbar("Could not read selected photo.")
            }
        }
    }

    fun removePhotoFromTagDraft(photoId: String) {
        val draft = _uiState.value.tagDraft ?: return
        val removed = draft.photos.firstOrNull { it.id == photoId }
        _uiState.update { state ->
            state.copy(
                tagDraft = state.tagDraft?.copy(
                    photos = state.tagDraft.photos.filterNot { it.id == photoId }
                )
            )
        }
        if (removed != null && draft.editingId == null) {
            viewModelScope.launch(Dispatchers.IO) {
                MediaStorageHelper.deletePhotoFile(app, removed.fileName)
            }
        }
    }

    fun proceedToTagZoomPrompt() {
        val draft = _uiState.value.tagDraft ?: return
        if (!draft.point.isValid()) {
            showSnackbar("Choose a valid location before saving.")
            return
        }
        _uiState.update { it.copy(showTagZoomPrompt = true) }
    }

    fun backFromTagZoomPrompt() {
        _uiState.update { it.copy(showTagZoomPrompt = false) }
    }

    fun cancelTagEditor() {
        val draft = _uiState.value.tagDraft
        _uiState.update { it.copy(tagDraft = null, showTagZoomPrompt = false) }
        if (draft != null && draft.editingId == null && draft.photos.isNotEmpty()) {
            viewModelScope.launch(Dispatchers.IO) {
                draft.photos.forEach { MediaStorageHelper.deletePhotoFile(app, it.fileName) }
            }
        }
    }

    fun confirmSaveLocationTag(
        chosenZoomLevel: Double,
        effectiveMapStyle: MapStyleOption
    ) {
        val draft = _uiState.value.tagDraft ?: return
        val clampedZoom = chosenZoomLevel.coerceIn(
            LocationTagRecord.MIN_TAG_ZOOM,
            LocationTagRecord.MAX_TAG_ZOOM
        )
        val now = System.currentTimeMillis()
        val id = draft.editingId ?: UUID.randomUUID().toString()
        val record = LocationTagRecord(
            id = id,
            title = draft.title.trim().ifEmpty { draft.point.formatCoordinates(5) },
            addressSubtitle = draft.addressSubtitle.trim(),
            notes = draft.notes.trim(),
            point = draft.point,
            altitudeMeters = draft.altitudeMeters,
            accuracyMeters = draft.accuracyMeters,
            mapZoomLevel = clampedZoom,
            mapStyleId = effectiveMapStyle.id,
            photos = draft.photos,
            createdAtMs = draft.createdAtMs,
            updatedAtMs = now
        )

        _uiState.update {
            it.copy(
                tagDraft = null,
                showTagZoomPrompt = false,
                viewingTagId = record.id
            )
        }

        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                MediaStorageHelper.applyRecordExifToAllPhotos(app, record)
            }
            recordsRepository.upsertLocationTag(record)
            showSnackbar("Saved location record \"${record.title}\" (Zoom ${String.format(Locale.US, "%.1f", clampedZoom)})")

            val bitmap = MapSnapshotGenerator.captureLocationTagSnapshot(
                context = app,
                point = record.point,
                zoomLevel = clampedZoom,
                styleUri = effectiveMapStyle.styleUri
            )
            if (bitmap != null) {
                val fileName = "tag_${record.id}.png"
                withContext(Dispatchers.IO) {
                    MediaStorageHelper.saveMapSnapshot(app, fileName, bitmap)
                }
                bitmap.recycle()
                recordsRepository.updateLocationTagSnapshot(record.id, fileName)
            }
        }
    }

    fun openLocationTagDetail(record: LocationTagRecord) {
        _uiState.update { it.copy(viewingTagId = record.id) }
    }

    fun closeLocationTagDetail() {
        _uiState.update { it.copy(viewingTagId = null) }
    }

    fun jumpToLocationTagOnMap(record: LocationTagRecord) {
        userManuallyPositioned = true
        reverseJob?.cancel()
        _uiState.update {
            it.copy(
                viewingTagId = null,
                selectedPoint = record.point,
                hasPositionedMap = true,
                selectedLabel = record.title,
                selectedSubtitle = record.addressSubtitle,
                isReverseGeocoding = false,
                cameraMoveEvent = nextCameraMove(
                    target = record.point,
                    zoom = record.mapZoomLevel,
                    animate = true
                )
            )
        }
    }

    fun deleteLocationTag(id: String) {
        viewModelScope.launch {
            recordsRepository.deleteLocationTag(id)
            _uiState.update { current ->
                current.copy(viewingTagId = if (current.viewingTagId == id) null else current.viewingTagId)
            }
            showSnackbar("Location record deleted")
        }
    }

    // --- Single-File HTML, GPX, KML, GeoJSON Exports & Local ZIP Backup/Restore ---

    fun prepareLocationTagHtmlExport(
        record: LocationTagRecord,
        onReadyForSaveFile: ((suggestedFileName: String, mimeType: String) -> Unit)? = null,
        onReadyForShareUri: ((uri: Uri, subject: String) -> Unit)? = null
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(busyOverlayMessage = "Building self-contained HTML…") }
            val styleUri = MapStyleOption.fromId(record.mapStyleId).styleUri

            var snapshotFile = record.mapSnapshotFileName?.let {
                MediaStorageHelper.snapshotFile(app, it)
            }
            if (snapshotFile == null || !snapshotFile.isFile) {
                val bitmap = MapSnapshotGenerator.captureLocationTagSnapshot(
                    context = app,
                    point = record.point,
                    zoomLevel = record.mapZoomLevel,
                    styleUri = styleUri
                )
                if (bitmap != null) {
                    val fileName = "tag_${record.id}.png"
                    snapshotFile = withContext(Dispatchers.IO) {
                        MediaStorageHelper.saveMapSnapshot(app, fileName, bitmap)
                    }
                    bitmap.recycle()
                    recordsRepository.updateLocationTagSnapshot(record.id, fileName)
                }
            }

            val html = withContext(Dispatchers.IO) {
                MediaStorageHelper.applyRecordExifToAllPhotos(app, record)
                val mapDataUri = MediaStorageHelper.fileToDataUri(snapshotFile, "image/png")
                val embeddedPhotos = record.photos.mapNotNull { photo ->
                    val dataUri = MediaStorageHelper.fileToDataUri(
                        MediaStorageHelper.photoFile(app, photo.fileName),
                        "image/jpeg"
                    )
                    if (dataUri != null) photo to dataUri else null
                }
                HtmlReportExporter.buildLocationRecordHtml(
                    record = record,
                    mapSnapshotDataUri = mapDataUri,
                    photosWithDataUris = embeddedPhotos
                )
            }

            val baseName = MediaStorageHelper.sanitizeFileName(record.title, "location_record")
            _uiState.update { it.copy(busyOverlayMessage = null) }

            if (onReadyForSaveFile != null) {
                val fileName = "$baseName.html"
                pendingTextExport = PendingTextExport(fileName, MIME_HTML, html)
                onReadyForSaveFile(fileName, MIME_HTML)
            } else if (onReadyForShareUri != null) {
                val shareUri = withContext(Dispatchers.IO) {
                    MediaStorageHelper.writeExportHtmlForSharing(app, baseName, html)
                }
                onReadyForShareUri(shareUri, record.title)
            }
        }
    }

    fun prepareTrackingLogHtmlExport(
        log: TrackingLog,
        effectiveStyleUri: String,
        onReadyForSaveFile: ((suggestedFileName: String, mimeType: String) -> Unit)? = null,
        onReadyForShareUri: ((uri: Uri, subject: String) -> Unit)? = null
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(busyOverlayMessage = "Building self-contained HTML…") }

            var snapshotFile = log.mapSnapshotFileName?.let {
                MediaStorageHelper.snapshotFile(app, it)
            }
            if (snapshotFile == null || !snapshotFile.isFile) {
                val bitmap = MapSnapshotGenerator.captureTrackingLogSnapshot(
                    context = app,
                    points = log.points,
                    waypoints = log.waypoints,
                    styleUri = effectiveStyleUri
                )
                if (bitmap != null) {
                    val fileName = "track_${log.id}.png"
                    snapshotFile = withContext(Dispatchers.IO) {
                        MediaStorageHelper.saveMapSnapshot(app, fileName, bitmap)
                    }
                    bitmap.recycle()
                    recordsRepository.updateTrackingLogSnapshot(log.id, fileName)
                }
            }

            val html = withContext(Dispatchers.IO) {
                val mapDataUri = MediaStorageHelper.fileToDataUri(snapshotFile, "image/png")
                val embeddedWaypoints = log.waypoints.map { wp ->
                    val photoFile = wp.photoFileName?.let { MediaStorageHelper.photoFile(app, it) }
                    if (photoFile != null && photoFile.isFile) {
                        PhotoExifHelper.writeTrackWaypointExif(
                            photoFile = photoFile,
                            waypoint = wp,
                            trackTitle = log.title
                        )
                    }
                    val photoUri = MediaStorageHelper.fileToDataUri(photoFile, "image/jpeg")
                    wp to photoUri
                }
                HtmlReportExporter.buildTrackingLogHtml(
                    log = log,
                    mapSnapshotDataUri = mapDataUri,
                    waypointsWithPhotoDataUris = embeddedWaypoints
                )
            }

            val baseName = MediaStorageHelper.sanitizeFileName(log.title, "gps_tracking_log")
            _uiState.update { it.copy(busyOverlayMessage = null) }

            if (onReadyForSaveFile != null) {
                val fileName = "$baseName.html"
                pendingTextExport = PendingTextExport(fileName, MIME_HTML, html)
                onReadyForSaveFile(fileName, MIME_HTML)
            } else if (onReadyForShareUri != null) {
                val shareUri = withContext(Dispatchers.IO) {
                    MediaStorageHelper.writeExportHtmlForSharing(app, baseName, html)
                }
                onReadyForShareUri(shareUri, log.title)
            }
        }
    }

    fun prepareLocationTagKmlExport(
        record: LocationTagRecord,
        onReadyForSaveFile: (suggestedFileName: String, mimeType: String) -> Unit
    ) {
        val baseName = MediaStorageHelper.sanitizeFileName(record.title, "location_record")
        val fileName = "$baseName.kml"
        pendingTextExport = PendingTextExport(fileName, MIME_KML, GeoFormatExporter.locationTagToKml(record))
        onReadyForSaveFile(fileName, MIME_KML)
    }

    fun prepareLocationTagGeoJsonExport(
        record: LocationTagRecord,
        onReadyForSaveFile: (suggestedFileName: String, mimeType: String) -> Unit
    ) {
        val baseName = MediaStorageHelper.sanitizeFileName(record.title, "location_record")
        val fileName = "$baseName.geojson"
        pendingTextExport = PendingTextExport(fileName, MIME_GEOJSON, GeoFormatExporter.locationTagToGeoJson(record))
        onReadyForSaveFile(fileName, MIME_GEOJSON)
    }

    fun prepareTrackingLogGpxExport(
        log: TrackingLog,
        onReadyForSaveFile: (suggestedFileName: String, mimeType: String) -> Unit
    ) {
        val baseName = MediaStorageHelper.sanitizeFileName(log.title, "gps_track")
        val fileName = "$baseName.gpx"
        pendingTextExport = PendingTextExport(fileName, MIME_GPX, GeoFormatExporter.trackingLogToGpx(log))
        onReadyForSaveFile(fileName, MIME_GPX)
    }

    fun prepareTrackingLogKmlExport(
        log: TrackingLog,
        onReadyForSaveFile: (suggestedFileName: String, mimeType: String) -> Unit
    ) {
        val baseName = MediaStorageHelper.sanitizeFileName(log.title, "gps_track")
        val fileName = "$baseName.kml"
        pendingTextExport = PendingTextExport(fileName, MIME_KML, GeoFormatExporter.trackingLogToKml(log))
        onReadyForSaveFile(fileName, MIME_KML)
    }

    fun prepareTrackingLogGeoJsonExport(
        log: TrackingLog,
        onReadyForSaveFile: (suggestedFileName: String, mimeType: String) -> Unit
    ) {
        val baseName = MediaStorageHelper.sanitizeFileName(log.title, "gps_track")
        val fileName = "$baseName.geojson"
        pendingTextExport = PendingTextExport(fileName, MIME_GEOJSON, GeoFormatExporter.trackingLogToGeoJson(log))
        onReadyForSaveFile(fileName, MIME_GEOJSON)
    }

    fun prepareLoadedGpxExport(
        onReadyForSaveFile: (suggestedFileName: String, mimeType: String) -> Unit
    ) {
        val route = _uiState.value.loadedGpxRoute ?: return
        val baseName = MediaStorageHelper.sanitizeFileName(route.name, "custom_route")
        val fileName = "$baseName.gpx"
        pendingTextExport = PendingTextExport(fileName, MIME_GPX, GeoFormatExporter.gpxRouteToGpx(route))
        onReadyForSaveFile(fileName, MIME_GPX)
    }

    fun writePendingTextExportToUri(destUri: Uri) {
        val pending = pendingTextExport ?: return
        pendingTextExport = null
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    app.contentResolver.openOutputStream(destUri)?.use { out ->
                        out.write(pending.content.toByteArray(Charsets.UTF_8))
                    } ?: error("Unable to open destination file.")
                }
            }
            result.fold(
                onSuccess = { showSnackbar("Exported ${pending.suggestedFileName}") },
                onFailure = { err -> showSnackbar("Export failed: ${err.message ?: "Write error"}") }
            )
        }
    }

    fun defaultBackupZipFileName(): String {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
        return "My-GPS-Location-Backup-$stamp.zip"
    }

    fun exportBackupZipToUri(destUri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(busyOverlayMessage = "Creating local .ZIP backup…") }
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    app.contentResolver.openOutputStream(destUri)?.use { out ->
                        BackupArchiveManager.exportBackup(
                            context = app,
                            preferencesRepository = repository,
                            recordsRepository = recordsRepository,
                            outputStream = out
                        )
                    } ?: error("Unable to open destination backup file.")
                }
            }
            _uiState.update { it.copy(busyOverlayMessage = null) }
            result.fold(
                onSuccess = { summary ->
                    showSnackbar(
                        "Backup saved (${summary.tagsCount} tags, ${summary.tracksCount} tracks, ${summary.mediaFilesCount} media files)"
                    )
                },
                onFailure = { err ->
                    showSnackbar("Backup failed: ${err.message ?: "Write error"}")
                }
            )
        }
    }

    fun restoreBackupZipFromUri(sourceUri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(busyOverlayMessage = "Restoring from .ZIP backup…") }
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    app.contentResolver.openInputStream(sourceUri)?.use { input ->
                        BackupArchiveManager.restoreBackup(
                            context = app,
                            preferencesRepository = repository,
                            recordsRepository = recordsRepository,
                            inputStream = input
                        )
                    } ?: error("Unable to read selected backup file.")
                }
            }
            _uiState.update { it.copy(busyOverlayMessage = null) }
            result.fold(
                onSuccess = { summary ->
                    showSnackbar(
                        "Restored ${summary.tagsCount} tags, ${summary.tracksCount} tracks, ${summary.favoritesCount} favorites"
                    )
                },
                onFailure = { err ->
                    showSnackbar("Restore failed: ${err.message ?: "Invalid backup archive"}")
                }
            )
        }
    }

    fun notifyCopiedCoordinates(formatted: String) {
        showSnackbar("Copied coordinates: $formatted")
    }

    // --- Search & Reverse Geocoding ---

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

    // --- GPS Mocking, Joystick, Floating Overlay & GPX ---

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
            repository.saveLastMockedTarget(target, label)
            repository.addRecent(label, state.selectedSubtitle, target)
        }
        return true
    }

    fun stopMocking() {
        lastAutoFollowedPoint = null
        _uiState.update { it.copy(isJoystickVisible = false) }
        FloatingJoystickService.stop(app)
        MockLocationService.stop(app)
        showSnackbar("GPS emulation stopped. Device GPS restored.")
    }

    fun toggleJoystickOverlay() {
        val current = _uiState.value
        if (current.isJoystickVisible) {
            MockMotionController.resetJoystick()
            _uiState.update { it.copy(isJoystickVisible = false) }
            return
        }

        if (!current.mockState.isMocking) {
            val started = startOrUpdateMocking()
            if (!started) return
        } else if (current.mockState.mode == MockMode.GPX_ROUTE) {
            MockMotionController.stopRoutePlayback(keepLoadedRoute = true)
        }

        _uiState.update { it.copy(isJoystickVisible = true) }
    }

    fun launchFloatingJoystickOverlay(onNeedOverlayPermission: () -> Unit) {
        val current = _uiState.value
        if (!current.mockState.isMocking) {
            val started = startOrUpdateMocking()
            if (!started) return
        } else if (current.mockState.mode == MockMode.GPX_ROUTE) {
            MockMotionController.stopRoutePlayback(keepLoadedRoute = true)
        }

        if (!FloatingJoystickService.canDrawOverlays(app)) {
            showSnackbar("Allow 'Display over other apps' for My GPS Location, then tap pop-out again.")
            onNeedOverlayPermission()
            return
        }

        _uiState.update { it.copy(isJoystickVisible = false) }
        FloatingJoystickService.start(app)
        showSnackbar("Floating joystick active — switch to any app to steer GPS")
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

    private fun applyLoadedRoute(
        route: GpxRoute,
        preferOriginalTiming: Boolean = false
    ) {
        userManuallyPositioned = true
        MockMotionController.setLoadedRoute(route)
        val useTiming = preferOriginalTiming && route.hasOriginalTiming
        MockMotionController.setRouteTimingMode(useTiming)
        _uiState.update {
            it.copy(
                loadedGpxRoute = route,
                gpxUseOriginalTiming = useTiming,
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
        val useTiming = state.gpxUseOriginalTiming && route.hasOriginalTiming
        MockMotionController.startRoutePlayback(
            route = route,
            speedMps = state.gpxSpeedMps,
            looping = state.gpxLooping,
            useOriginalTiming = useTiming,
            timeScale = state.gpxTimeScale,
            resetDistance = shouldReset
        )
        MockLocationService.startOrUpdate(
            context = app,
            target = route.startPoint,
            label = route.name,
            config = state.config
        )
        viewModelScope.launch {
            repository.saveLastMockedTarget(route.startPoint, route.name)
        }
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
        val useTiming = state.gpxUseOriginalTiming && route.hasOriginalTiming
        MockMotionController.startRoutePlayback(
            route = route,
            speedMps = state.gpxSpeedMps,
            looping = state.gpxLooping,
            useOriginalTiming = useTiming,
            timeScale = state.gpxTimeScale,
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

    fun setGpxUseOriginalTiming(useOriginalTiming: Boolean) {
        val route = _uiState.value.loadedGpxRoute
        val allowed = useOriginalTiming && (route?.hasOriginalTiming == true)
        _uiState.update { it.copy(gpxUseOriginalTiming = allowed) }
        MockMotionController.setRouteTimingMode(allowed)
    }

    fun setGpxTimeScale(scale: Float) {
        val clamped = scale.coerceIn(0.25f, 20f)
        _uiState.update { it.copy(gpxTimeScale = clamped) }
        MockMotionController.setRouteTimeScale(clamped)
    }

    fun clearLoadedGpxRoute() {
        MockMotionController.stopRoutePlayback(keepLoadedRoute = false)
        _uiState.update { it.copy(loadedGpxRoute = null, gpxUseOriginalTiming = false) }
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

    fun openLibrarySheet(initialTab: Int = 0) {
        _uiState.update {
            it.copy(
                showSavedLocationsSheet = true,
                savedLocationsInitialTab = initialTab
            )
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

    companion object {
        const val MIME_HTML = "text/html"
        const val MIME_GPX = "application/gpx+xml"
        const val MIME_KML = "application/vnd.google-earth.kml+xml"
        const val MIME_GEOJSON = "application/geo+json"
    }
}
