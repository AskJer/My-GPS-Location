package io.github.askjer.mygpslocation.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.askjer.mygpslocation.location.MockMode
import io.github.askjer.mygpslocation.ui.components.DeveloperOptionsDialog
import io.github.askjer.mygpslocation.ui.components.GpxRouteSheet
import io.github.askjer.mygpslocation.ui.components.JoystickOverlay
import io.github.askjer.mygpslocation.ui.components.LicensesDialog
import io.github.askjer.mygpslocation.ui.components.MapLibreView
import io.github.askjer.mygpslocation.ui.components.MockControlSheet
import io.github.askjer.mygpslocation.ui.components.SaveFavoriteDialog
import io.github.askjer.mygpslocation.ui.components.SavedLocationsSheet
import io.github.askjer.mygpslocation.ui.components.SearchBarOverlay
import io.github.askjer.mygpslocation.ui.components.SettingsSheet

@Composable
fun MainScreen(
    viewModel: MainViewModel,
    onRequestLocationPermission: () -> Unit,
    onRequestNotificationPermissionAndRun: (action: () -> Unit) -> Unit,
    onPickGpxFile: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(state.snackbarMessage) {
        val message = state.snackbarMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
        viewModel.consumeSnackbar()
    }

    val isGpxPlaying = state.mockState.isMocking && state.mockState.mode == MockMode.GPX_ROUTE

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
                isMocking = state.mockState.isMocking,
                showCenterPin = !isGpxPlaying && !state.isJoystickVisible,
                onCameraSettled = { point, wasGesture ->
                    viewModel.onMapCameraSettled(point, wasGesture)
                },
                onMapTapped = { point ->
                    viewModel.onMapTapped(point)
                },
                modifier = Modifier.fillMaxSize()
            )

            // Floating Photon search bar + autocomplete dropdown at top
            SearchBarOverlay(
                query = state.searchQuery,
                results = state.searchResults,
                isSearching = state.isSearching,
                searchError = state.searchError,
                onQueryChange = viewModel::onSearchQueryChanged,
                onSubmitSearch = viewModel::onSubmitSearch,
                onClearQuery = viewModel::clearSearch,
                onSelectResult = viewModel::onSearchResultSelected,
                onOpenSettings = { viewModel.setShowSettingsSheet(true) },
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            )

            // Bottom overlay: Joystick / OSM attribution + map FABs + GPS control card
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
                            onClick = { viewModel.setShowSavedLocationsSheet(true) },
                            containerColor = MaterialTheme.colorScheme.surface,
                            contentColor = MaterialTheme.colorScheme.onSurface
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Bookmarks,
                                contentDescription = "Favorites and recent locations"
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

    if (state.showSavedLocationsSheet) {
        SavedLocationsSheet(
            favorites = state.favorites,
            recents = state.recents,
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
