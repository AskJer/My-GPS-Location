package io.github.askjer.mygpslocation.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.askjer.mygpslocation.map.OfflineMapManager
import io.github.askjer.mygpslocation.map.OfflineRegionSummary
import io.github.askjer.mygpslocation.map.ViewportBounds
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun OfflineMapsDialog(
    currentBounds: ViewportBounds?,
    regions: List<OfflineRegionSummary>,
    downloadProgress: Float?,
    downloadStatusText: String?,
    onDownloadCurrentView: (name: String, maxZoom: Int) -> Unit,
    onDeleteRegion: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    var regionName by remember { mutableStateOf("My Offline Area") }
    var maxZoomFloat by remember { mutableFloatStateOf(15f) }
    val maxZoom = maxZoomFloat.roundToInt()
    val minZoom = 10

    val estimatedTiles = remember(currentBounds, maxZoom) {
        currentBounds?.let { OfflineMapManager.estimateTileCount(it, minZoom, maxZoom) } ?: 0L
    }
    val overLimit = estimatedTiles > OfflineMapManager.OPENFREEMAP_MAX_TILES_PER_DOWNLOAD

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Offline Street Maps") },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Text(
                    text = "Download the currently visible street map area for offline hiking, field tagging, and GPS tracking (OpenFreeMap fair-use limit: 3,000 tiles per region).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedTextField(
                    value = regionName,
                    onValueChange = { regionName = it },
                    label = { Text("Region Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Column {
                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Detail (Max Zoom)", style = MaterialTheme.typography.bodySmall)
                        Text(
                            text = "Zoom $minZoom–$maxZoom · ~$estimatedTiles tiles",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (overLimit) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.primary
                            }
                        )
                    }
                    @Suppress("DEPRECATION")
                    Slider(
                        value = maxZoomFloat,
                        onValueChange = { maxZoomFloat = it },
                        valueRange = 12f..16f,
                        steps = 3
                    )
                    if (overLimit) {
                        Text(
                            text = "Area is too wide for Zoom $maxZoom (> 3,000 tiles). Zoom in closer on the map or lower Max Zoom.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }

                if (downloadProgress != null) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        LinearProgressIndicator(
                            progress = { downloadProgress.coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (!downloadStatusText.isNullOrBlank()) {
                            Text(
                                text = downloadStatusText,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                } else {
                    Button(
                        onClick = { onDownloadCurrentView(regionName, maxZoom) },
                        enabled = currentBounds != null && !overLimit && regionName.isNotBlank(),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.CloudDownload,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Download Current View",
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                HorizontalDivider()

                Text(
                    text = "Saved Regions (${regions.size})",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary
                )

                if (regions.isEmpty()) {
                    Text(
                        text = "No offline regions downloaded yet.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        regions.forEach { region ->
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = region.name,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        val sizeMb = region.sizeBytes / (1024.0 * 1024.0)
                                        Text(
                                            text = String.format(
                                                Locale.US,
                                                "Z%.0f–%.0f · %d tiles · %.1f MB",
                                                region.minZoom,
                                                region.maxZoom,
                                                region.completedResources,
                                                sizeMb
                                            ),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    IconButton(onClick = { onDeleteRegion(region.id) }) {
                                        Icon(
                                            imageVector = Icons.Outlined.DeleteOutline,
                                            contentDescription = "Delete offline region"
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        }
    )
}
