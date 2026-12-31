package io.github.askjer.mygpslocation.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.EditLocationAlt
import androidx.compose.material.icons.outlined.FileOpen
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Replay
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.askjer.mygpslocation.export.HtmlReportExporter
import io.github.askjer.mygpslocation.gpx.GpxRoute
import io.github.askjer.mygpslocation.location.GeoMovementMath
import io.github.askjer.mygpslocation.location.MockLocationState
import io.github.askjer.mygpslocation.location.MockMode
import io.github.askjer.mygpslocation.location.MovementSpeedPreset
import java.util.Locale
import kotlin.math.abs

private val ReplayTimeScales = listOf(1f, 2f, 5f, 10f)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun GpxRouteSheet(
    loadedRoute: GpxRoute?,
    mockState: MockLocationState,
    speedMps: Float,
    isLooping: Boolean,
    useOriginalTiming: Boolean,
    timeScale: Float,
    onImportGpxFile: () -> Unit,
    onStartDrawRoute: () -> Unit,
    onCreateDemoRoute: () -> Unit,
    onExportLoadedGpx: () -> Unit,
    onStartOrResumeRoute: () -> Unit,
    onPauseRoute: () -> Unit,
    onRestartRoute: () -> Unit,
    onClearRoute: () -> Unit,
    onSpeedChanged: (Float) -> Unit,
    onLoopingChanged: (Boolean) -> Unit,
    onUseOriginalTimingChanged: (Boolean) -> Unit,
    onTimeScaleChanged: (Float) -> Unit,
    onDismiss: () -> Unit
) {
    val isPlayingThisRoute = mockState.isMocking && mockState.mode == MockMode.GPX_ROUTE
    val isPaused = isPlayingThisRoute && mockState.gpxIsPaused
    val isFinished = isPlayingThisRoute && mockState.gpxFinished
    @Suppress("DEPRECATION")
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "GPX Route Playback",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold
            )

            Text(
                text = "Import any standard .gpx track or route file to smoothly emulate movement along real paths with bearing, speed, and elevation.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Button(
                    onClick = onImportGpxFile,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.FileOpen,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Import", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                }

                FilledTonalButton(
                    onClick = {
                        onDismiss()
                        onStartDrawRoute()
                    },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.EditLocationAlt,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Draw", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                }

                OutlinedButton(
                    onClick = onCreateDemoRoute,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.AutoFixHigh,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Demo", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                }
            }

            if (loadedRoute != null) {
                HorizontalDivider()

                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(12.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = loadedRoute.name,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val summaryMeta = buildString {
                                append("${loadedRoute.waypoints.size} points · ${GeoMovementMath.formatDistance(loadedRoute.totalDistanceMeters)}")
                                if (loadedRoute.hasOriginalTiming) {
                                    append(" · ${HtmlReportExporter.formatDuration(loadedRoute.totalDurationMs)}")
                                }
                            }
                            Text(
                                text = summaryMeta,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            OutlinedButton(
                                onClick = onExportLoadedGpx,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Download,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Export .GPX", maxLines = 1, softWrap = false)
                            }
                            TextButton(
                                onClick = onClearRoute,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.DeleteOutline,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Clear", maxLines = 1, softWrap = false)
                            }
                        }

                        if (isPlayingThisRoute) {
                            LinearProgressIndicator(
                                progress = { mockState.gpxProgress.coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth()
                            )
                            val progressText = if (mockState.gpxUseOriginalTiming && mockState.gpxTotalDurationMs > 0L) {
                                "${formatClockMs(mockState.gpxElapsedTimeMs)} / ${formatClockMs(mockState.gpxTotalDurationMs)} · ${GeoMovementMath.formatDistance(mockState.gpxDistanceTraveledMeters)} (${(mockState.gpxProgress * 100f).toInt()}%)"
                            } else {
                                "${GeoMovementMath.formatDistance(mockState.gpxDistanceTraveledMeters)} / ${GeoMovementMath.formatDistance(mockState.gpxTotalDistanceMeters)} (${(mockState.gpxProgress * 100f).toInt()}%)"
                            }
                            Text(
                                text = progressText,
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = FontFamily.Monospace,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                val timingAvailable = loadedRoute.hasOriginalTiming
                val activeOriginalTiming = timingAvailable && useOriginalTiming

                if (timingAvailable) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Replay Pacing", style = MaterialTheme.typography.bodyMedium)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            FilterChip(
                                selected = activeOriginalTiming,
                                onClick = { onUseOriginalTimingChanged(true) },
                                label = { Text("Original Timing", maxLines = 1, softWrap = false) }
                            )
                            FilterChip(
                                selected = !activeOriginalTiming,
                                onClick = { onUseOriginalTimingChanged(false) },
                                label = { Text("Constant Speed", maxLines = 1, softWrap = false) }
                            )
                        }
                    }
                }

                if (activeOriginalTiming) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Time Scale", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                text = formatReplayScale(timeScale),
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            ReplayTimeScales.forEach { scale ->
                                FilterChip(
                                    selected = abs(timeScale - scale) < 0.05f,
                                    onClick = { onTimeScaleChanged(scale) },
                                    label = { Text(formatReplayScale(scale), maxLines = 1, softWrap = false) }
                                )
                            }
                        }
                        Text(
                            text = "Replays recorded pacing, pauses & speeds while stamping each fix with current Android system time.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    // Constant speed selector
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Playback Speed", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                text = GeoMovementMath.formatSpeed(speedMps),
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            MovementSpeedPreset.entries.forEach { preset ->
                                FilterChip(
                                    selected = abs(speedMps - preset.speedMps) < 0.25f,
                                    onClick = { onSpeedChanged(preset.speedMps) },
                                    label = { Text(preset.label, maxLines = 1, softWrap = false) }
                                )
                            }
                        }
                        @Suppress("DEPRECATION")
                        Slider(
                            value = speedMps.coerceIn(0.5f, 40f),
                            onValueChange = onSpeedChanged,
                            valueRange = 0.5f..40f
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                        Text("Loop Route Continuously", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            text = "Automatically restarts from waypoint 1 after reaching the destination.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = isLooping,
                        onCheckedChange = onLoopingChanged
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (isPlayingThisRoute && !isPaused && !isFinished) {
                        FilledTonalButton(
                            onClick = onPauseRoute,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Pause,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text("Pause", maxLines = 1, softWrap = false)
                        }
                    } else {
                        Button(
                            onClick = {
                                onStartOrResumeRoute()
                                onDismiss()
                            },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = when {
                                    isPaused -> "Resume"
                                    isFinished -> "Replay"
                                    else -> "Play Route"
                                },
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    if (isPlayingThisRoute) {
                        OutlinedButton(
                            onClick = onRestartRoute,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Replay,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Restart", maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
        }
    }
}

internal fun formatClockMs(ms: Long): String {
    val totalSeconds = (ms.coerceAtLeast(0L) / 1000L)
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%02d:%02d", minutes, seconds)
    }
}

private fun formatReplayScale(scale: Float): String {
    return if (scale == scale.toInt().toFloat()) {
        "${scale.toInt()}×"
    } else {
        "${scale}×"
    }
}
