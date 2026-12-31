package io.github.askjer.mygpslocation.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.askjer.mygpslocation.data.MediaStorageHelper
import io.github.askjer.mygpslocation.export.HtmlReportExporter
import io.github.askjer.mygpslocation.location.GeoMovementMath
import io.github.askjer.mygpslocation.model.TrackingLog
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TrackingLogDetailDialog(
    log: TrackingLog,
    styleUri: String,
    isShownOnMainMap: Boolean,
    onToggleOverlayOnMainMap: () -> Unit,
    onUpdateDetails: (title: String, notes: String) -> Unit,
    onExportHtml: () -> Unit,
    onShareHtml: () -> Unit,
    onExportGpx: () -> Unit,
    onExportKml: () -> Unit,
    onExportGeoJson: () -> Unit,
    onReplayAsGpxMock: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var title by remember(log.id, log.title) { mutableStateOf(log.title) }
    var notes by remember(log.id, log.notes) { mutableStateOf(log.notes) }
    var fullscreenPhotoFile by remember { mutableStateOf<String?>(null) }
    val hasChanges = title.trim() != log.title || notes != log.notes

    val timeSpan = remember(log.startedAtMs, log.endedAtMs) {
        val fmt = SimpleDateFormat("MMM d, yyyy · HH:mm", Locale.getDefault())
        val endFmt = SimpleDateFormat("HH:mm", Locale.getDefault())
        "${fmt.format(Date(log.startedAtMs))} – ${endFmt.format(Date(log.endedAtMs))}"
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .heightIn(max = 760.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "GPS Tracking Log",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = timeSpan,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(imageVector = Icons.Outlined.Close, contentDescription = "Close")
                    }
                }

                EmbeddedTrackMapPreview(
                    points = log.points,
                    waypoints = log.waypoints,
                    styleUri = styleUri,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp)
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    StatChip(
                        label = "Distance",
                        value = GeoMovementMath.formatDistance(log.totalDistanceMeters),
                        modifier = Modifier.weight(1f)
                    )
                    StatChip(
                        label = "Duration",
                        value = HtmlReportExporter.formatDuration(log.durationMs),
                        modifier = Modifier.weight(1f)
                    )
                    StatChip(
                        label = "Points",
                        value = log.points.size.toString(),
                        modifier = Modifier.weight(0.75f)
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    StatChip(
                        label = "Avg Speed",
                        value = String.format(Locale.US, "%.1f m/s", log.averageSpeedMps),
                        subValue = String.format(Locale.US, "%.0f km/h", log.averageSpeedMps * 3.6),
                        modifier = Modifier.weight(1f)
                    )
                    StatChip(
                        label = "Max Speed",
                        value = String.format(Locale.US, "%.1f m/s", log.maxSpeedMps),
                        subValue = String.format(Locale.US, "%.0f km/h", log.maxSpeedMps * 3.6),
                        modifier = Modifier.weight(1f)
                    )
                }

                // Elevation & Speed Charts
                TrackChartsCard(points = log.points)

                if (log.waypoints.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Waypoints & Photos (${log.waypoints.size})",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            itemsIndexed(log.waypoints, key = { _, wp -> wp.id }) { idx, wp ->
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.width(160.dp)
                                ) {
                                    Column(
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                        modifier = Modifier.padding(8.dp)
                                    ) {
                                        wp.photoFileName?.let { fileName ->
                                            LocalPhotoImage(
                                                file = MediaStorageHelper.photoFile(context, fileName),
                                                contentDescription = wp.title,
                                                maxDimensionPx = 360,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(86.dp)
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .clickable { fullscreenPhotoFile = fileName }
                                            )
                                        }
                                        Text(
                                            text = "#${idx + 1} · ${wp.title}",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (wp.notes.isNotBlank()) {
                                            Text(
                                                text = wp.notes,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Track Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Trip Notes") },
                    placeholder = { Text("Optional notes included in exports…") },
                    minLines = 2,
                    maxLines = 5,
                    modifier = Modifier.fillMaxWidth()
                )

                if (hasChanges) {
                    OutlinedButton(
                        onClick = {
                            onUpdateDetails(
                                title.trim().ifEmpty { log.title },
                                notes
                            )
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Save Title & Notes")
                    }
                }

                HorizontalDivider()

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Button(
                        onClick = {
                            if (hasChanges) {
                                onUpdateDetails(title.trim().ifEmpty { log.title }, notes)
                            }
                            onExportHtml()
                        },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Download,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text("Save HTML", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                    }
                    OutlinedButton(
                        onClick = {
                            if (hasChanges) {
                                onUpdateDetails(title.trim().ifEmpty { log.title }, notes)
                            }
                            onShareHtml()
                        },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Share,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text("Share HTML", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                    }
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    AssistChip(onClick = onExportGpx, label = { Text(".GPX", maxLines = 1, softWrap = false) })
                    AssistChip(onClick = onExportKml, label = { Text(".KML", maxLines = 1, softWrap = false) })
                    AssistChip(onClick = onExportGeoJson, label = { Text("GeoJSON", maxLines = 1, softWrap = false) })
                    AssistChip(
                        onClick = onToggleOverlayOnMainMap,
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Outlined.Layers,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = {
                            Text(
                                text = if (isShownOnMainMap) "Hide on Map" else "Show on Map",
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    )
                }

                FlowRow(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (log.points.size >= 2) {
                        TextButton(
                            onClick = onReplayAsGpxMock,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Replay as GPX", maxLines = 1, softWrap = false)
                        }
                    } else {
                        Spacer(modifier = Modifier.width(1.dp))
                    }
                    TextButton(
                        onClick = onDelete,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Delete", color = MaterialTheme.colorScheme.error, maxLines = 1, softWrap = false)
                    }
                }
            }
        }
    }

    fullscreenPhotoFile?.let { fileName ->
        Dialog(
            onDismissRequest = { fullscreenPhotoFile = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.94f))
                    .clickable { fullscreenPhotoFile = null }
                    .padding(16.dp)
            ) {
                LocalPhotoImage(
                    file = MediaStorageHelper.photoFile(context, fileName),
                    contentDescription = "Waypoint photo preview",
                    maxDimensionPx = 1600,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .align(Alignment.Center)
                )
                IconButton(
                    onClick = { fullscreenPhotoFile = null },
                    modifier = Modifier.align(Alignment.TopEnd)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "Close preview",
                        tint = Color.White
                    )
                }
            }
        }
    }
}

@Composable
private fun StatChip(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    subValue: String? = null
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        shape = RoundedCornerShape(10.dp),
        modifier = modifier
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
            if (subValue != null) {
                Text(
                    text = subValue,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
