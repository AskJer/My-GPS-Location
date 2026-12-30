package io.github.askjer.mygpslocation.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Share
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.askjer.mygpslocation.export.HtmlReportExporter
import io.github.askjer.mygpslocation.location.GeoMovementMath
import io.github.askjer.mygpslocation.model.TrackingLog
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun TrackingLogDetailDialog(
    log: TrackingLog,
    styleUri: String,
    onUpdateDetails: (title: String, notes: String) -> Unit,
    onExportHtml: () -> Unit,
    onShareHtml: () -> Unit,
    onReplayAsGpxMock: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    var title by remember(log.id, log.title) { mutableStateOf(log.title) }
    var notes by remember(log.id, log.notes) { mutableStateOf(log.notes) }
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
                .heightIn(max = 740.dp)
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

                // Embedded map showing full traveled path + Start (green) & End (red) markers
                EmbeddedTrackMapPreview(
                    points = log.points,
                    styleUri = styleUri,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(230.dp)
                )

                // Key trip statistics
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
                        value = GeoMovementMath.formatSpeed(log.averageSpeedMps),
                        modifier = Modifier.weight(1f)
                    )
                    StatChip(
                        label = "Max Speed",
                        value = GeoMovementMath.formatSpeed(log.maxSpeedMps),
                        modifier = Modifier.weight(1f)
                    )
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
                    placeholder = { Text("Optional notes included in the HTML export…") },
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
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Download,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Save HTML")
                    }
                    OutlinedButton(
                        onClick = {
                            if (hasChanges) {
                                onUpdateDetails(title.trim().ifEmpty { log.title }, notes)
                            }
                            onShareHtml()
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Share,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Share HTML")
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (log.points.size >= 2) {
                        TextButton(onClick = onReplayAsGpxMock) {
                            Icon(
                                imageVector = Icons.Outlined.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Load as GPX Mock")
                        }
                    } else {
                        Spacer(modifier = Modifier.width(1.dp))
                    }
                    TextButton(onClick = onDelete) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Delete", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }
}

@Composable
private fun StatChip(
    label: String,
    value: String,
    modifier: Modifier = Modifier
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
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}
