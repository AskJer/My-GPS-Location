package io.github.askjer.mygpslocation.ui

import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.AddLocationAlt
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.Gamepad
import androidx.compose.material.icons.outlined.GpsFixed
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.Route
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.askjer.mygpslocation.location.GeoMovementMath
import io.github.askjer.mygpslocation.location.MockMode
import io.github.askjer.mygpslocation.ui.components.DeveloperOptionsDialog
import io.github.askjer.mygpslocation.ui.components.GpxRouteSheet
import io.github.askjer.mygpslocation.ui.components.JoystickOverlay
import io.github.askjer.mygpslocation.ui.components.LicensesDialog
import io.github.askjer.mygpslocation.ui.components.LocationTagDetailDialog
import io.github.askjer.mygpslocation.ui.components.LocationTagEditorSheet
import io.github.askjer.mygpslocation.ui.components.LocationZoomPromptDialog
import io.github.askjer.mygpslocation.ui.components.MapLibreView
import io.github.askjer.mygpslocation.ui.components.MockControlSheet
import io.github.askjer.mygpslocation.ui.components.SaveFavoriteDialog
import io.github.askjer.mygpslocation.ui.components.SavedLocationsSheet
import io.github.askjer.mygpslocation.ui.components.SearchBarOverlay
import io.github.askjer.mygpslocation.ui.components.SettingsSheet
import io.github.askjer.mygpslocation.ui.components.TrackingLogDetailDialog

@Composable
fun MainScreen(
    viewModel: MainViewModel,
    onRequestLocationPermission: () -> Unit,
    onRequestNotificationPermissionAndRun: (action: () -> Unit) -> Unit,
    onPickGpxFile: () -> Unit,
    onTakeTagPhoto: () -> Unit,
    onPickTagGalleryPhoto: () -> Unit,
    onSaveHtmlDocument: (suggestedFileName: String) -> Unit,
    onShareHtmlFile: (uri: Uri, subject: String) -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(state.snackbarMessage) {
        val message = state.snackbarMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
        viewModel.consumeSnackbar()
    }

    val isGpxPlaying = state.mockState.isMocking && state.mockState.mode == MockMode.GPX_ROUTE
    val isTracking = state.trackingState.isTracking

    Scaffold(
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
    ) { _ ->
        Box(modifier = Modifier.fillMaxSize()) {
            // Full-screen OpenFreeMap vector map via MapLibre Native
            MapLibreView(
                styleUri = state.config.mapStyle.styleUri,
                cameraMoveEvent = state.cameraMoveEvent,
                realDeviceLocation = if (state.mockState.isMocking) null else state.realDeviceLocation,
                activeMockLocation = state.mockState.activeTarget,
                loadedGpxRoute = state.loadedGpxRoute,
                liveTrackingPoints = state.trackingState.points,
                taggedLocations = state.locationTags,
                isMocking = state.mockState.isMocking,
                showCenterPin = !isGpxPlaying && !state.isJoystickVisible,
                onCameraSettled = { point, zoom, wasGesture ->
                    viewModel.onMapCameraSettled(point, zoom, wasGesture)
                },
                onMapTapped = { point ->
                    viewModel.onMapTapped(point)
                },
                modifier = Modifier.fillMaxSize()
            )

            // Top overlay: Photon search bar + live GPS tracking HUD banner
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                SearchBarOverlay(
                    query = state.searchQuery,
                    results = state.searchResults,
                    isSearching = state.isSearching,
                    searchError = state.searchError,
                    onQueryChange = viewModel::onSearchQueryChanged,
                    onSubmitSearch = viewModel::onSubmitSearch,
                    onClearQuery = viewModel::clearSearch,
                    onSelectResult = viewModel::onSearchResultSelected,
                    onOpenSettings = { viewModel.setShowSettingsSheet(true) }
                )

                if (isTracking) {
                    Surface(
                        onClick = viewModel::toggleGpsTracking,
                        shape = RoundedCornerShape(16.dp),
                        color = Color(0xFFD94E2A),
                        shadowElevation = 6.dp,
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.FiberManualRecord,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = "REC · ${GeoMovementMath.formatDistance(state.trackingState.totalDistanceMeters)} · ${state.trackingState.points.size} pts · Tap to Stop",
                                style = MaterialTheme.typography.labelMedium,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White
                            )
                        }
                    }
                }
            }

            // Bottom overlay: Left Tag/Track pills (or Joystick) + OSM attribution + Right FABs + GPS control card
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        horizontalAlignment = Alignment.Start
                    ) {
                        if (state.isJoystickVisible) {
                            JoystickOverlay(
                                speedMps = state.joystickSpeedMps,
                                liveSpeedMps = state.mockState.currentSpeedMps,
                                liveBearingDeg = state.mockState.currentBearingDeg,
                                onJoystickMoved = viewModel::onJoystickMoved,
                                onSpeedChanged = viewModel::setJoystickSpeed,
                                onClose = viewModel::toggleJoystickOverlay
                            )
                        } else {
                            // Track GPS & Tag Location quick action pills
                            Surface(
                                onClick = {
                                    if (!state.hasLocationPermission && !isTracking) {
                                        onRequestLocationPermission()
                                    } else if (!isTracking) {
                                        onRequestNotificationPermissionAndRun {
                                            viewModel.toggleGpsTracking()
                                        }
                                    } else {
                                        viewModel.toggleGpsTracking()
                                    }
                                },
                                shape = RoundedCornerShape(14.dp),
                                shadowElevation = 4.dp,
                                color = if (isTracking) Color(0xFFD94E2A) else MaterialTheme.colorScheme.surface,
                                contentColor = if (isTracking) Color.White else MaterialTheme.colorScheme.onSurface
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isTracking) Icons.Filled.Stop else Icons.Filled.FiberManualRecord,
                                        contentDescription = null,
                                        tint = if (isTracking) Color.White else Color(0xFFD94E2A),
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = if (isTracking) "Stop Track" else "Track GPS",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }

                            Surface(
                                onClick = viewModel::openNewLocationTagEditor,
                                shape = RoundedCornerShape(14.dp),
                                shadowElevation = 4.dp,
                                color = MaterialTheme.colorScheme.surface,
                                contentColor = MaterialTheme.colorScheme.onSurface
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.AddLocationAlt,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Tag Location",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }

                        // Always-visible OpenStreetMap & OpenFreeMap attribution badge
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
                            shadowElevation = 2.dp,
                            modifier = Modifier.clickable {
                                viewModel.setShowLicensesDialog(true)
                            }
                        ) {
                            Text(
                                text = "© OpenStreetMap · OpenFreeMap",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                            )
                        }
                    }

                    // Right-side map quick action FABs
                    Column(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        horizontalAlignment = Alignment.End
                    ) {
                        SmallFloatingActionButton(
                            onClick = { viewModel.setShowGpxSheet(true) },
                            containerColor = if (isGpxPlaying || state.loadedGpxRoute != null) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surface
                            },
                            contentColor = if (isGpxPlaying || state.loadedGpxRoute != null) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Route,
                                contentDescription = "GPX route playback"
                            )
                        }

                        SmallFloatingActionButton(
                            onClick = {
                                if (!state.hasLocationPermission && !state.mockState.isMocking) {
                                    onRequestLocationPermission()
                                } else if (!state.mockState.isMocking) {
                                    onRequestNotificationPermissionAndRun {
                                        viewModel.toggleJoystickOverlay()
                                    }
                                } else {
                                    viewModel.toggleJoystickOverlay()
                                }
                            },
                            containerColor = if (state.isJoystickVisible) {
                                MaterialTheme.colorScheme.secondaryContainer
                            } else {
                                MaterialTheme.colorScheme.surface
                            },
                            contentColor = if (state.isJoystickVisible) {
                                MaterialTheme.colorScheme.onSecondaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Gamepad,
                                contentDescription = "Virtual GPS joystick"
                            )
                        }

                        SmallFloatingActionButton(
                            onClick = { viewModel.openLibrarySheet(initialTab = 0) },
                            containerColor = MaterialTheme.colorScheme.surface,
                            contentColor = MaterialTheme.colorScheme.onSurface
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Bookmarks,
                                contentDescription = "Location tags, tracking logs, favorites, and recents"
                            )
                        }

                        SmallFloatingActionButton(
                            onClick = {
                                if (!state.hasLocationPermission && !state.mockState.isMocking) {
                                    onRequestLocationPermission()
                                } else {
                                    viewModel.centerOnRealDeviceLocation(userTriggered = true)
                                }
                            },
                            containerColor = if (state.mockState.isMocking) {
                                MaterialTheme.colorScheme.secondaryContainer
                            } else {
                                MaterialTheme.colorScheme.surface
                            },
                            contentColor = if (state.mockState.isMocking) {
                                MaterialTheme.colorScheme.onSecondaryContainer
                            } else {
                                MaterialTheme.colorScheme.primary
                            }
                        ) {
                            if (state.isLocatingDevice) {
                                CircularProgressIndicator(
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(20.dp)
                                )
                            } else {
                                Icon(
                                    imageVector = if (state.mockState.isMocking) {
                                        Icons.Outlined.GpsFixed
                                    } else {
                                        Icons.Outlined.MyLocation
                                    },
                                    contentDescription = if (state.mockState.isMocking) {
                                        "Center on active mock pin"
                                    } else {
                                        "Center on current device location"
                                    }
                                )
                            }
                        }
                    }
                }

                MockControlSheet(
                    selectedPoint = state.selectedPoint,
                    selectedLabel = state.selectedLabel,
                    selectedSubtitle = state.selectedSubtitle,
                    isReverseGeocoding = state.isReverseGeocoding,
                    isFavorite = state.isCurrentSelectionFavorite,
                    setupStatus = state.setupStatus,
                    mockState = state.mockState,
                    config = state.config,
                    onToggleFavorite = viewModel::onToggleFavoriteClicked,
                    onStartOrUpdateMock = {
                        if (!state.hasLocationPermission) {
                            onRequestLocationPermission()
                        } else {
                            onRequestNotificationPermissionAndRun {
                                viewModel.startOrUpdateMocking()
                            }
                        }
                    },
                    onToggleGpxPauseResume = viewModel::toggleGpxPauseResume,
                    onStopMock = viewModel::stopMocking,
                    onOpenSetupHelp = { viewModel.setShowDevOptionsDialog(true) }
                )
            }

            if (state.isExportingHtml) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    shadowElevation = 8.dp,
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.align(Alignment.Center)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp)
                    ) {
                        CircularProgressIndicator(
                            strokeWidth = 2.5.dp,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "Building self-contained HTML…",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }
        }
    }

    if (state.showDevOptionsDialog) {
        DeveloperOptionsDialog(
            setupStatus = state.setupStatus,
            onOpenSettings = viewModel::openDeveloperOptions,
            onRecheck = viewModel::refreshSystemStatus,
            onDismiss = { viewModel.setShowDevOptionsDialog(false) }
        )
    }

    if (state.showGpxSheet) {
        GpxRouteSheet(
            loadedRoute = state.loadedGpxRoute,
            mockState = state.mockState,
            speedMps = state.gpxSpeedMps,
            isLooping = state.gpxLooping,
            onImportGpxFile = onPickGpxFile,
            onCreateDemoRoute = viewModel::createDemoRouteAtCurrentCenter,
            onStartOrResumeRoute = {
                if (!state.hasLocationPermission) {
                    onRequestLocationPermission()
                } else {
                    onRequestNotificationPermissionAndRun {
                        viewModel.startOrResumeGpxPlayback()
                    }
                }
            },
            onPauseRoute = viewModel::pauseGpxPlayback,
            onRestartRoute = viewModel::restartGpxPlayback,
            onClearRoute = viewModel::clearLoadedGpxRoute,
            onSpeedChanged = viewModel::setGpxSpeed,
            onLoopingChanged = viewModel::setGpxLooping,
            onDismiss = { viewModel.setShowGpxSheet(false) }
        )
    }

    val draft = state.tagDraft
    if (draft != null && !state.showTagZoomPrompt) {
        LocationTagEditorSheet(
            draft = draft,
            onTitleChanged = viewModel::updateTagDraftTitle,
            onNotesChanged = viewModel::updateTagDraftNotes,
            onSnapToCurrentGps = viewModel::snapTagDraftToCurrentGps,
            onTakePhoto = onTakeTagPhoto,
            onPickGalleryPhoto = onPickTagGalleryPhoto,
            onRemovePhoto = viewModel::removePhotoFromTagDraft,
            onProceedToZoomPrompt = viewModel::proceedToTagZoomPrompt,
            onDismiss = viewModel::cancelTagEditor
        )
    }

    if (draft != null && state.showTagZoomPrompt) {
        LocationZoomPromptDialog(
            point = draft.point,
            initialZoom = draft.mapZoomLevel,
            styleUri = state.config.mapStyle.styleUri,
            onConfirmSave = viewModel::confirmSaveLocationTag,
            onBack = viewModel::backFromTagZoomPrompt
        )
    }

    state.viewingTag?.let { record ->
        LocationTagDetailDialog(
            record = record,
            onExportHtml = {
                viewModel.prepareLocationTagHtmlExport(
                    record = record,
                    onReadyForSaveFile = onSaveHtmlDocument
                )
            },
            onShareHtml = {
                viewModel.prepareLocationTagHtmlExport(
                    record = record,
                    onReadyForShareUri = onShareHtmlFile
                )
            },
            onJumpToMap = { viewModel.jumpToLocationTagOnMap(record) },
            onEdit = { viewModel.openEditLocationTag(record) },
            onDelete = { viewModel.deleteLocationTag(record.id) },
            onDismiss = viewModel::closeLocationTagDetail
        )
    }

    state.viewingTrack?.let { log ->
        TrackingLogDetailDialog(
            log = log,
            styleUri = state.config.mapStyle.styleUri,
            onUpdateDetails = { newTitle, newNotes ->
                viewModel.updateTrackingLogDetails(log, newTitle, newNotes)
            },
            onExportHtml = {
                viewModel.prepareTrackingLogHtmlExport(
                    log = log,
                    onReadyForSaveFile = onSaveHtmlDocument
                )
            },
            onShareHtml = {
                viewModel.prepareTrackingLogHtmlExport(
                    log = log,
                    onReadyForShareUri = onShareHtmlFile
                )
            },
            onReplayAsGpxMock = { viewModel.loadTrackingLogAsGpxRoute(log) },
            onDelete = { viewModel.deleteTrackingLog(log.id) },
            onDismiss = viewModel::closeTrackingLogDetail
        )
    }

    if (state.showSavedLocationsSheet) {
        SavedLocationsSheet(
            locationTags = state.locationTags,
            trackingLogs = state.trackingLogs,
            favorites = state.favorites,
            recents = state.recents,
            initialTab = state.savedLocationsInitialTab,
            onSelectTag = viewModel::openLocationTagDetail,
            onDeleteTag = viewModel::deleteLocationTag,
            onSelectTrack = viewModel::openTrackingLogDetail,
            onDeleteTrack = viewModel::deleteTrackingLog,
            onSelectLocation = viewModel::onSavedLocationSelected,
            onDeleteFavorite = viewModel::deleteFavorite,
            onDeleteRecent = viewModel::deleteRecent,
            onClearRecents = viewModel::clearRecents,
            onDismiss = { viewModel.setShowSavedLocationsSheet(false) }
        )
    }

    if (state.showSaveFavoriteDialog) {
        SaveFavoriteDialog(
            initialLabel = state.selectedLabel.takeIf {
                it.isNotBlank() && it != "Pan or search to choose a location"
            } ?: state.selectedPoint.formatCoordinates(5),
            point = state.selectedPoint,
            onSave = viewModel::saveCurrentAsFavorite,
            onDismiss = { viewModel.setShowSaveFavoriteDialog(false) }
        )
    }

    if (state.showSettingsSheet) {
        SettingsSheet(
            config = state.config,
            photonTestStatus = state.photonTestStatus,
            isTestingPhoton = state.isTestingPhoton,
            onSaveConfig = viewModel::saveConfig,
            onTestPhotonUrl = viewModel::testPhotonServer,
            onOpenDeveloperGuide = { viewModel.setShowDevOptionsDialog(true) },
            onOpenLicenses = { viewModel.setShowLicensesDialog(true) },
            onDismiss = { viewModel.setShowSettingsSheet(false) }
        )
    }

    if (state.showLicensesDialog) {
        LicensesDialog(
            onDismiss = { viewModel.setShowLicensesDialog(false) }
        )
    }
}
