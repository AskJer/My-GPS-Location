package io.github.askjer.mygpslocation.ui

import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.AddLocationAlt
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Gamepad
import androidx.compose.material.icons.outlined.GpsFixed
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Route
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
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
import io.github.askjer.mygpslocation.ui.components.OfflineMapsDialog
import io.github.askjer.mygpslocation.ui.components.SaveFavoriteDialog
import io.github.askjer.mygpslocation.ui.components.SavedLocationsSheet
import io.github.askjer.mygpslocation.ui.components.SearchBarOverlay
import io.github.askjer.mygpslocation.ui.components.SettingsSheet
import io.github.askjer.mygpslocation.ui.components.TrackWaypointDialog
import io.github.askjer.mygpslocation.ui.components.TrackingLogDetailDialog

@Composable
fun MainScreen(
    viewModel: MainViewModel,
    onMapDarkStyleChanged: (Boolean) -> Unit,
    onRequestLocationPermission: () -> Unit,
    onRequestNotificationPermissionAndRun: (action: () -> Unit) -> Unit,
    onRequestOverlayPermission: () -> Unit,
    onPickGpxFile: () -> Unit,
    onTakePhoto: () -> Unit,
    onPickGalleryPhoto: () -> Unit,
    onSaveDocument: (suggestedFileName: String, mimeType: String) -> Unit,
    onShareHtmlFile: (uri: Uri, subject: String) -> Unit,
    onExportBackupZip: (suggestedFileName: String) -> Unit,
    onRestoreBackupZip: () -> Unit,
    onCopyText: (label: String, text: String) -> Unit,
    onShareText: (subject: String, text: String) -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val isSystemDark = isSystemInDarkTheme()
    val effectiveMapStyle = state.config.resolveEffectiveMapStyle(isSystemDark)

    LaunchedEffect(effectiveMapStyle.isDark) {
        onMapDarkStyleChanged(effectiveMapStyle.isDark)
    }

    LaunchedEffect(state.snackbarMessage) {
        val message = state.snackbarMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
        viewModel.consumeSnackbar()
    }

    val isGpxPlaying = state.mockState.isMocking && state.mockState.mode == MockMode.GPX_ROUTE
    val isJoystickMode = state.mockState.isMocking && state.mockState.mode == MockMode.JOYSTICK
    val isTracking = state.trackingState.isTracking
    val isTrackPaused = state.trackingState.isPaused
    val overlayLog = state.savedTrackOverlayLog
    val configuration = LocalConfiguration.current
    val isCompactHeight = configuration.screenHeightDp < 640
    val isNarrowWidth = configuration.screenWidthDp < 360

    Scaffold(
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
    ) { _ ->
        Box(modifier = Modifier.fillMaxSize()) {
            // Full-screen OpenFreeMap vector map via MapLibre Native
            MapLibreView(
                styleUri = effectiveMapStyle.styleUri,
                cameraMoveEvent = state.cameraMoveEvent,
                realDeviceLocation = if (state.mockState.isMocking) null else state.realDeviceLocation,
                activeMockLocation = state.mockState.activeTarget,
                loadedGpxRoute = state.loadedGpxRoute,
                liveTrackingPoints = state.trackingState.points,
                savedTrackOverlayPoints = overlayLog?.points.orEmpty(),
                drawnRoutePoints = state.drawnRoutePoints,
                taggedLocations = state.locationTags,
                isDrawingRoute = state.isDrawingRoute,
                isMocking = state.mockState.isMocking,
                showCenterPin = !isGpxPlaying && !state.isJoystickVisible && !state.isDrawingRoute,
                onCameraSettled = { point, zoom, bounds, wasGesture ->
                    viewModel.onMapCameraSettled(point, zoom, bounds, wasGesture)
                },
                onMapTapped = { point ->
                    viewModel.onMapTapped(point)
                },
                onTagPinTapped = viewModel::onTagPinTapped,
                modifier = Modifier.fillMaxSize()
            )

            // Non-overlapping vertical overlay: Top Search/HUD -> Flexible Map Controls -> Bottom Card
            Column(
                verticalArrangement = Arrangement.spacedBy(if (isCompactHeight) 6.dp else 8.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(
                        horizontal = if (isNarrowWidth) 10.dp else 14.dp,
                        vertical = if (isCompactHeight) 8.dp else 10.dp
                    )
            ) {
                // Top section: Photon search bar + live HUD banners
                Column(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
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
                        val hudColor = if (isTrackPaused) Color(0xFFD97706) else Color(0xFFD94E2A)
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = hudColor,
                            shadowElevation = 6.dp,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 4.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = if (isTrackPaused) Icons.Outlined.Pause else Icons.Filled.FiberManualRecord,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    val wpSuffix = if (state.trackingState.waypoints.isNotEmpty()) {
                                        " · ${state.trackingState.waypoints.size} wp"
                                    } else {
                                        ""
                                    }
                                    Text(
                                        text = "${if (isTrackPaused) "PAUSED" else "REC"} · ${GeoMovementMath.formatDistance(state.trackingState.totalDistanceMeters)} · ${state.trackingState.points.size} pts$wpSuffix",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color.White,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(
                                        onClick = viewModel::toggleTrackPauseResume,
                                        modifier = Modifier.size(34.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (isTrackPaused) Icons.Outlined.PlayArrow else Icons.Outlined.Pause,
                                            contentDescription = if (isTrackPaused) "Resume tracking" else "Pause tracking",
                                            tint = Color.White,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = viewModel::openLiveTrackWaypointDialog,
                                        modifier = Modifier.size(34.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.AddLocationAlt,
                                            contentDescription = "Add track waypoint with photo",
                                            tint = Color.White,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = viewModel::toggleGpsTracking,
                                        modifier = Modifier.size(34.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Stop,
                                            contentDescription = "Stop GPS tracking",
                                            tint = Color.White,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (state.isDrawingRoute) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface,
                            shadowElevation = 6.dp,
                            tonalElevation = 4.dp,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Draw Custom Route",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.primary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = if (state.drawnRoutePoints.isEmpty()) {
                                                "Tap on the street map to add waypoints"
                                            } else {
                                                "${state.drawnRoutePoints.size} pts · ${GeoMovementMath.formatDistance(state.drawnRouteDistanceMeters)}"
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    IconButton(
                                        onClick = viewModel::cancelDrawRouteMode,
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Close,
                                            contentDescription = "Cancel drawing"
                                        )
                                    }
                                }

                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    TextButton(
                                        onClick = viewModel::undoDrawnRoutePoint,
                                        enabled = state.drawnRoutePoints.isNotEmpty() && !state.isSnappingRoads,
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Outlined.Undo,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(3.dp))
                                        Text("Undo", maxLines = 1, softWrap = false)
                                    }

                                    OutlinedButton(
                                        onClick = viewModel::snapDrawnRouteToRoads,
                                        enabled = state.drawnRoutePoints.size >= 2 && !state.isSnappingRoads,
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        if (state.isSnappingRoads) {
                                            CircularProgressIndicator(
                                                strokeWidth = 2.dp,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Spacer(modifier = Modifier.width(5.dp))
                                        }
                                        Text(
                                            text = "Snap Roads",
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    Button(
                                        onClick = viewModel::finishDrawRoute,
                                        enabled = state.drawnRoutePoints.size >= 2 && !state.isSnappingRoads,
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Check,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(3.dp))
                                        Text("Done", maxLines = 1, softWrap = false)
                                    }
                                }
                            }
                        }
                    }

                    if (overlayLog != null) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color(0xFF5E35B1),
                            shadowElevation = 4.dp,
                            modifier = Modifier.align(Alignment.CenterHorizontally)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 3.dp, bottom = 3.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Layers,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "Track: ${overlayLog.title}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.clickable {
                                        viewModel.openTrackingLogDetail(overlayLog)
                                    }
                                )
                                IconButton(
                                    onClick = viewModel::clearSavedTrackOverlay,
                                    modifier = Modifier.size(26.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Close,
                                        contentDescription = "Hide track overlay",
                                        tint = Color.White,
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Middle flexible map area: Left Track/Tag pills (or Joystick) + OSM attribution | Right FABs
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(if (isCompactHeight) 6.dp else 8.dp),
                        horizontalAlignment = Alignment.Start,
                        modifier = Modifier.align(Alignment.BottomStart)
                    ) {
                        if (state.isJoystickVisible) {
                            JoystickOverlay(
                                speedMps = state.joystickSpeedMps,
                                liveSpeedMps = state.mockState.currentSpeedMps,
                                liveBearingDeg = state.mockState.currentBearingDeg,
                                onJoystickMoved = viewModel::onJoystickMoved,
                                onSpeedChanged = viewModel::setJoystickSpeed,
                                onPopOutFloatingOverlay = {
                                    viewModel.launchFloatingJoystickOverlay(onRequestOverlayPermission)
                                },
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
                                    modifier = Modifier.padding(
                                        horizontal = if (isNarrowWidth) 10.dp else 12.dp,
                                        vertical = if (isCompactHeight) 7.dp else 9.dp
                                    )
                                ) {
                                    Icon(
                                        imageVector = if (isTracking) Icons.Filled.Stop else Icons.Filled.FiberManualRecord,
                                        contentDescription = null,
                                        tint = if (isTracking) Color.White else Color(0xFFD94E2A),
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text(
                                        text = if (isTracking) "Stop Track" else "Track GPS",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        softWrap = false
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
                                    modifier = Modifier.padding(
                                        horizontal = if (isNarrowWidth) 10.dp else 12.dp,
                                        vertical = if (isCompactHeight) 7.dp else 9.dp
                                    )
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.AddLocationAlt,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(17.dp)
                                    )
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text(
                                        text = "Tag Location",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        softWrap = false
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
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }

                    // Right-side map quick action FABs:
                    // On short screens (< 640dp), arrange in a compact 2x2 grid so they never collide with the search bar.
                    val routeFab: @Composable () -> Unit = {
                        SmallFloatingActionButton(
                            onClick = { viewModel.setShowGpxSheet(true) },
                            containerColor = if (isGpxPlaying || state.loadedGpxRoute != null || state.isDrawingRoute) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surface
                            },
                            contentColor = if (isGpxPlaying || state.loadedGpxRoute != null || state.isDrawingRoute) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Route,
                                contentDescription = "GPX route playback and route drawing"
                            )
                        }
                    }

                    val joystickFab: @Composable () -> Unit = {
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
                    }

                    val libraryFab: @Composable () -> Unit = {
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
                    }

                    val myLocationFab: @Composable () -> Unit = {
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

                    if (isCompactHeight && !state.isJoystickVisible) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            horizontalAlignment = Alignment.End,
                            modifier = Modifier.align(Alignment.BottomEnd)
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                routeFab()
                                joystickFab()
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                libraryFab()
                                myLocationFab()
                            }
                        }
                    } else if (!state.isJoystickVisible || !isNarrowWidth) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(if (isCompactHeight) 6.dp else 10.dp),
                            horizontalAlignment = Alignment.End,
                            modifier = Modifier.align(Alignment.BottomEnd)
                        ) {
                            routeFab()
                            joystickFab()
                            libraryFab()
                            myLocationFab()
                        }
                    } else {
                        // On narrow 320dp screens when joystick is open, keep only essential center & joystick FABs
                        Column(
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            horizontalAlignment = Alignment.End,
                            modifier = Modifier.align(Alignment.BottomEnd)
                        ) {
                            joystickFab()
                            myLocationFab()
                        }
                    }
                }

                // Bottom GPS Control Card
                val currentDisplayPoint = state.mockState.activeTarget
                    .takeIf { isGpxPlaying || isJoystickMode }
                    ?: state.selectedPoint
                val currentDisplayLabel = state.selectedLabel.takeIf {
                    it.isNotBlank() && it != "Pan or search to choose a location"
                } ?: ""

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
                    onCopyCoordinates = {
                        val formatted = currentDisplayPoint.format(state.config.coordinateFormat, 6)
                        onCopyText("GPS Coordinates", formatted)
                        viewModel.notifyCopiedCoordinates(formatted)
                    },
                    onShareCoordinates = {
                        val formatted = currentDisplayPoint.format(state.config.coordinateFormat, 6)
                        val geoUri = currentDisplayPoint.toGeoUri(currentDisplayLabel)
                        val shareBody = buildString {
                            if (currentDisplayLabel.isNotBlank()) {
                                appendLine(currentDisplayLabel)
                            }
                            appendLine(formatted)
                            append(geoUri)
                        }
                        onShareText(currentDisplayLabel.ifBlank { "GPS Location" }, shareBody)
                    },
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

            state.busyOverlayMessage?.let { busyText ->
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
                            text = busyText,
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
            useOriginalTiming = state.gpxUseOriginalTiming,
            timeScale = state.gpxTimeScale,
            onImportGpxFile = onPickGpxFile,
            onStartDrawRoute = viewModel::startDrawRouteMode,
            onCreateDemoRoute = viewModel::createDemoRouteAtCurrentCenter,
            onExportLoadedGpx = {
                viewModel.prepareLoadedGpxExport(onReadyForSaveFile = onSaveDocument)
            },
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
            onUseOriginalTimingChanged = viewModel::setGpxUseOriginalTiming,
            onTimeScaleChanged = viewModel::setGpxTimeScale,
            onDismiss = { viewModel.setShowGpxSheet(false) }
        )
    }

    state.waypointDraft?.let { wpDraft ->
        TrackWaypointDialog(
            draft = wpDraft,
            onTitleChanged = viewModel::updateWaypointDraftTitle,
            onNotesChanged = viewModel::updateWaypointDraftNotes,
            onTakePhoto = onTakePhoto,
            onPickGalleryPhoto = onPickGalleryPhoto,
            onSave = viewModel::saveLiveTrackWaypoint,
            onDismiss = viewModel::cancelWaypointDraft
        )
    }

    val draft = state.tagDraft
    if (draft != null && !state.showTagZoomPrompt) {
        LocationTagEditorSheet(
            draft = draft,
            onTitleChanged = viewModel::updateTagDraftTitle,
            onNotesChanged = viewModel::updateTagDraftNotes,
            onSnapToCurrentGps = viewModel::snapTagDraftToCurrentGps,
            onTakePhoto = onTakePhoto,
            onPickGalleryPhoto = onPickGalleryPhoto,
            onRemovePhoto = viewModel::removePhotoFromTagDraft,
            onProceedToZoomPrompt = viewModel::proceedToTagZoomPrompt,
            onDismiss = viewModel::cancelTagEditor
        )
    }

    if (draft != null && state.showTagZoomPrompt) {
        LocationZoomPromptDialog(
            point = draft.point,
            initialZoom = draft.mapZoomLevel,
            styleUri = effectiveMapStyle.styleUri,
            onConfirmSave = { chosenZoom ->
                viewModel.confirmSaveLocationTag(chosenZoom, effectiveMapStyle)
            },
            onBack = viewModel::backFromTagZoomPrompt
        )
    }

    state.viewingTag?.let { record ->
        LocationTagDetailDialog(
            record = record,
            coordinateFormat = state.config.coordinateFormat,
            onCopyCoordinates = {
                val formatted = record.point.format(state.config.coordinateFormat, 6)
                onCopyText(record.title, formatted)
                viewModel.notifyCopiedCoordinates(formatted)
            },
            onShareGeoUri = {
                val formatted = record.point.format(state.config.coordinateFormat, 6)
                val geoUri = record.point.toGeoUri(record.title)
                val body = "${record.title}\n$formatted\n$geoUri"
                onShareText(record.title, body)
            },
            onExportHtml = {
                viewModel.prepareLocationTagHtmlExport(
                    record = record,
                    onReadyForSaveFile = onSaveDocument
                )
            },
            onShareHtml = {
                viewModel.prepareLocationTagHtmlExport(
                    record = record,
                    onReadyForShareUri = onShareHtmlFile
                )
            },
            onExportKml = {
                viewModel.prepareLocationTagKmlExport(record, onSaveDocument)
            },
            onExportGeoJson = {
                viewModel.prepareLocationTagGeoJsonExport(record, onSaveDocument)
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
            styleUri = effectiveMapStyle.styleUri,
            isShownOnMainMap = state.savedTrackOverlayId == log.id,
            onToggleOverlayOnMainMap = { viewModel.toggleOverlayTrackOnMainMap(log) },
            onUpdateDetails = { newTitle, newNotes ->
                viewModel.updateTrackingLogDetails(log, newTitle, newNotes)
            },
            onExportHtml = {
                viewModel.prepareTrackingLogHtmlExport(
                    log = log,
                    effectiveStyleUri = effectiveMapStyle.styleUri,
                    onReadyForSaveFile = onSaveDocument
                )
            },
            onShareHtml = {
                viewModel.prepareTrackingLogHtmlExport(
                    log = log,
                    effectiveStyleUri = effectiveMapStyle.styleUri,
                    onReadyForShareUri = onShareHtmlFile
                )
            },
            onExportGpx = {
                viewModel.prepareTrackingLogGpxExport(log, onSaveDocument)
            },
            onExportKml = {
                viewModel.prepareTrackingLogKmlExport(log, onSaveDocument)
            },
            onExportGeoJson = {
                viewModel.prepareTrackingLogGeoJsonExport(log, onSaveDocument)
            },
            onReplayAsGpxMock = { viewModel.loadTrackingLogAsGpxRoute(log) },
            onDelete = { viewModel.deleteTrackingLog(log.id) },
            onDismiss = viewModel::closeTrackingLogDetail
        )
    }

    if (state.showOfflineMapsDialog) {
        OfflineMapsDialog(
            currentBounds = state.visibleViewportBounds,
            regions = state.offlineRegions,
            downloadProgress = state.offlineDownloadProgress,
            downloadStatusText = state.offlineDownloadStatus,
            onDownloadCurrentView = { name, maxZoom ->
                viewModel.downloadCurrentViewportOffline(
                    name = name,
                    maxZoom = maxZoom,
                    effectiveStyleUri = effectiveMapStyle.styleUri
                )
            },
            onDeleteRegion = viewModel::deleteOfflineRegion,
            onDismiss = viewModel::closeOfflineMapsDialog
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
            onOpenOfflineMaps = viewModel::openOfflineMapsDialog,
            onExportBackupZip = {
                onExportBackupZip(viewModel.defaultBackupZipFileName())
            },
            onRestoreBackupZip = onRestoreBackupZip,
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
