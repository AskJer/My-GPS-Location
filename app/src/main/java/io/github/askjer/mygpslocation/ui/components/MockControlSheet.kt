package io.github.askjer.mygpslocation.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.GpsFixed
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.askjer.mygpslocation.location.GeoMovementMath
import io.github.askjer.mygpslocation.location.MockLocationState
import io.github.askjer.mygpslocation.location.MockMode
import io.github.askjer.mygpslocation.location.MockSetupStatus
import io.github.askjer.mygpslocation.model.GeoPoint
import io.github.askjer.mygpslocation.model.MockConfig
import java.util.Locale

@Composable
fun MockControlSheet(
    selectedPoint: GeoPoint,
    selectedLabel: String,
    selectedSubtitle: String,
    isReverseGeocoding: Boolean,
    isFavorite: Boolean,
    setupStatus: MockSetupStatus,
    mockState: MockLocationState,
    config: MockConfig,
    onToggleFavorite: () -> Unit,
    onCopyCoordinates: () -> Unit,
    onShareCoordinates: () -> Unit,
    onStartOrUpdateMock: () -> Unit,
    onToggleGpxPauseResume: () -> Unit,
    onStopMock: () -> Unit,
    onOpenSetupHelp: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activeTarget = mockState.activeTarget
    val isGpxMode = mockState.isMocking && mockState.mode == MockMode.GPX_ROUTE
    val isJoystickMode = mockState.isMocking && mockState.mode == MockMode.JOYSTICK
    val movedAwayFromActive = mockState.isMocking &&
        !isGpxMode &&
        !isJoystickMode &&
        activeTarget != null &&
        activeTarget.distanceMetersTo(selectedPoint) > 3.0

    val isCompactHeight = LocalConfiguration.current.screenHeightDp < 640

    Surface(
        shape = RoundedCornerShape(22.dp),
        shadowElevation = 10.dp,
        tonalElevation = 3.dp,
        color = MaterialTheme.colorScheme.surface,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(if (isCompactHeight) 12.dp else 16.dp),
            verticalArrangement = Arrangement.spacedBy(if (isCompactHeight) 7.dp else 10.dp)
        ) {
            if (mockState.isMocking) {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.GpsFixed,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(18.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                val statusHeading = when {
                                    isGpxMode && mockState.gpxFinished -> "GPX Route Complete"
                                    isGpxMode && mockState.gpxIsPaused -> "GPX Route Paused"
                                    isGpxMode && mockState.gpxUseOriginalTiming -> {
                                        val scaleLabel = if (mockState.gpxTimeScale == mockState.gpxTimeScale.toInt().toFloat()) {
                                            "${mockState.gpxTimeScale.toInt()}×"
                                        } else {
                                            "${mockState.gpxTimeScale}×"
                                        }
                                        "GPX Replay · $scaleLabel · ${formatClockMs(mockState.gpxElapsedTimeMs)} / ${formatClockMs(mockState.gpxTotalDurationMs)}"
                                    }
                                    isGpxMode -> "GPX Route Playing · ${(mockState.gpxProgress * 100f).toInt()}%"
                                    isJoystickMode -> "Joystick Moving · ${GeoMovementMath.cardinalDirection(mockState.currentBearingDeg)} ${mockState.currentBearingDeg.toInt()}°"
                                    else -> "GPS Emulation Active"
                                }
                                Text(
                                    text = statusHeading,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                                val activeDetails = buildString {
                                    append(activeTarget?.formatCoordinates(5) ?: "")
                                    if (mockState.currentSpeedMps > 0.05f) {
                                        append(
                                            String.format(
                                                Locale.US,
                                                " · %.1f m/s",
                                                mockState.currentSpeedMps
                                            )
                                        )
                                    } else if (config.jitterRadiusMeters > 0f) {
                                        append(
                                            String.format(
                                                Locale.US,
                                                " · ±%.0fm drift",
                                                config.jitterRadiusMeters
                                            )
                                        )
                                    }
                                }
                                Text(
                                    text = activeDetails,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontFamily = FontFamily.Monospace,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f)
                                )
                            }
                        }

                        if (isGpxMode) {
                            LinearProgressIndicator(
                                progress = { mockState.gpxProgress.coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            } else if (setupStatus != MockSetupStatus.READY) {
                Surface(
                    onClick = onOpenSetupHelp,
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.WarningAmber,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = if (setupStatus == MockSetupStatus.DEVELOPER_OPTIONS_DISABLED) {
                                "Developer options off — tap for setup guide"
                            } else {
                                "Select My GPS Location in Developer options — tap to open"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val displayTitle = when {
                            isGpxMode && !mockState.gpxRouteName.isNullOrBlank() -> mockState.gpxRouteName
                            else -> selectedLabel.ifBlank { selectedPoint.formatCoordinates(5) }
                        }
                        Text(
                            text = displayTitle,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (isReverseGeocoding && !isGpxMode) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }

                    if (!isGpxMode && selectedSubtitle.isNotBlank()) {
                        Text(
                            text = selectedSubtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    val displayPoint = activeTarget.takeIf { isGpxMode || isJoystickMode } ?: selectedPoint
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = displayPoint.format(config.coordinateFormat, 5),
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        IconButton(
                            onClick = onCopyCoordinates,
                            modifier = Modifier.size(26.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ContentCopy,
                                contentDescription = "Copy coordinates",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                        IconButton(
                            onClick = onShareCoordinates,
                            modifier = Modifier.size(26.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Share,
                                contentDescription = "Share geo link",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                    Text(
                        text = String.format(
                            Locale.US,
                            "Alt %.0fm · Acc %.0fm",
                            config.altitudeMeters,
                            config.accuracyMeters
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                        maxLines = 1,
                        softWrap = false
                    )
                }

                IconButton(onClick = onToggleFavorite) {
                    Icon(
                        imageVector = if (isFavorite) {
                            Icons.Filled.Bookmark
                        } else {
                            Icons.Outlined.BookmarkBorder
                        },
                        contentDescription = if (isFavorite) {
                            "Remove from favorites"
                        } else {
                            "Save to favorites"
                        },
                        tint = if (isFavorite) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
            }

            if (mockState.isMocking) {
                val hasSecondaryAction = isGpxMode || movedAwayFromActive
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (isGpxMode) {
                        FilledTonalButton(
                            onClick = onToggleGpxPauseResume,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = if (mockState.gpxIsPaused || mockState.gpxFinished) {
                                    Icons.Outlined.PlayArrow
                                } else {
                                    Icons.Outlined.Pause
                                },
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = when {
                                    mockState.gpxFinished -> "Replay"
                                    mockState.gpxIsPaused -> "Resume"
                                    else -> "Pause"
                                },
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    } else if (movedAwayFromActive) {
                        FilledTonalButton(
                            onClick = onStartOrUpdateMock,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Sync,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = "Move Here",
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Button(
                        onClick = onStopMock,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError
                        ),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Stop,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = if (hasSecondaryAction) "Stop Mock" else "Stop Mocking",
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            } else {
                Button(
                    onClick = onStartOrUpdateMock,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = Icons.Outlined.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Start GPS Emulation Here",
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
