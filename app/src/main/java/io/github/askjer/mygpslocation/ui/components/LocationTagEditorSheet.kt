package io.github.askjer.mygpslocation.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.askjer.mygpslocation.data.MediaStorageHelper
import io.github.askjer.mygpslocation.model.GeoPoint
import io.github.askjer.mygpslocation.model.LocationTagPhoto
import io.github.askjer.mygpslocation.model.LocationTagRecord
import java.util.Locale
import kotlin.math.abs

data class LocationTagDraft(
    val editingId: String? = null,
    val title: String = "",
    val addressSubtitle: String = "",
    val notes: String = "",
    val point: GeoPoint = GeoPoint(0.0, 0.0),
    val altitudeMeters: Double? = null,
    val accuracyMeters: Float? = null,
    val mapZoomLevel: Double = LocationTagRecord.DEFAULT_TAG_ZOOM,
    val photos: List<LocationTagPhoto> = emptyList(),
    val createdAtMs: Long = System.currentTimeMillis()
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LocationTagEditorSheet(
    draft: LocationTagDraft,
    onTitleChanged: (String) -> Unit,
    onNotesChanged: (String) -> Unit,
    onSnapToCurrentGps: () -> Unit,
    onTakePhoto: () -> Unit,
    onPickGalleryPhoto: () -> Unit,
    onRemovePhoto: (String) -> Unit,
    onProceedToZoomPrompt: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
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
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = if (draft.editingId == null) "Tag Location Record" else "Edit Location Record",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold
            )

            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = draft.point.formatCoordinates(6),
                            style = MaterialTheme.typography.labelLarge,
                            fontFamily = FontFamily.Monospace
                        )
                        if (draft.addressSubtitle.isNotBlank()) {
                            Text(
                                text = draft.addressSubtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    TextButton(
                        onClick = onSnapToCurrentGps,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.MyLocation,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Use GPS", maxLines = 1, softWrap = false)
                    }
                }
            }

            OutlinedTextField(
                value = draft.title,
                onValueChange = onTitleChanged,
                label = { Text("Location Title") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = draft.notes,
                onValueChange = onNotesChanged,
                label = { Text("Notes") },
                placeholder = { Text("Add observations, landmarks, trail notes…") },
                minLines = 3,
                maxLines = 6,
                modifier = Modifier.fillMaxWidth()
            )

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Photos (${draft.photos.size})",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedButton(
                        onClick = onTakePhoto,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.PhotoCamera,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text("Camera", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                    }

                    OutlinedButton(
                        onClick = onPickGalleryPhoto,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.PhotoLibrary,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text("Gallery", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                    }
                }

                if (draft.photos.isNotEmpty()) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        items(draft.photos, key = { it.id }) { photo ->
                            Box(
                                modifier = Modifier
                                    .size(92.dp)
                                    .clip(RoundedCornerShape(12.dp))
                            ) {
                                LocalPhotoImage(
                                    file = MediaStorageHelper.photoFile(context, photo.fileName),
                                    contentDescription = "Attached location photo",
                                    maxDimensionPx = 280,
                                    modifier = Modifier.matchParentSize()
                                )
                                IconButton(
                                    onClick = { onRemovePhoto(photo.id) },
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(4.dp)
                                        .size(24.dp)
                                        .background(Color.Black.copy(alpha = 0.65f), CircleShape)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Close,
                                        contentDescription = "Remove photo",
                                        tint = Color.White,
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                    modifier = Modifier.weight(0.85f)
                ) {
                    Text("Cancel", maxLines = 1, softWrap = false)
                }
                Button(
                    onClick = onProceedToZoomPrompt,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                    modifier = Modifier.weight(1.45f)
                ) {
                    Text(
                        text = "Next: Map Zoom",
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

private val ZoomPresets = listOf(
    "City" to 12.0,
    "Area" to 14.0,
    "Street" to 16.0,
    "Close" to 18.0
)

/**
 * Explicit save-time prompt allowing the user to pick and preview the exact map zoom level
 * centered on their tagged location before saving the record.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LocationZoomPromptDialog(
    point: GeoPoint,
    initialZoom: Double,
    styleUri: String,
    onConfirmSave: (Double) -> Unit,
    onBack: () -> Unit
) {
    var zoom by remember(initialZoom) {
        mutableDoubleStateOf(
            initialZoom.coerceIn(LocationTagRecord.MIN_TAG_ZOOM, LocationTagRecord.MAX_TAG_ZOOM)
        )
    }

    val isCompactHeight = LocalConfiguration.current.screenHeightDp < 640

    AlertDialog(
        onDismissRequest = onBack,
        title = { Text("Set Map Zoom Level") },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                Text(
                    text = "Choose how closely the map should frame this tagged location in the saved record and HTML export.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                EmbeddedLocationMapPreview(
                    point = point,
                    zoomLevel = zoom,
                    styleUri = styleUri,
                    allowUserZoom = true,
                    onZoomChangedByUser = { userZoom ->
                        zoom = userZoom.coerceIn(
                            LocationTagRecord.MIN_TAG_ZOOM,
                            LocationTagRecord.MAX_TAG_ZOOM
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(if (isCompactHeight) 150.dp else 185.dp)
                )

                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Zoom Level", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        text = String.format(Locale.US, "Zoom %.1f", zoom),
                        style = MaterialTheme.typography.labelLarge,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                @Suppress("DEPRECATION")
                Slider(
                    value = zoom.toFloat(),
                    onValueChange = { zoom = it.toDouble() },
                    valueRange = LocationTagRecord.MIN_TAG_ZOOM.toFloat()..LocationTagRecord.MAX_TAG_ZOOM.toFloat()
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(0.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    ZoomPresets.forEach { (label, presetZoom) ->
                        FilterChip(
                            selected = abs(zoom - presetZoom) < 0.45,
                            onClick = { zoom = presetZoom },
                            label = {
                                Text(
                                    text = "$label (${presetZoom.toInt()})",
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirmSave(zoom) },
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Text("Save Record", maxLines = 1, softWrap = false)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onBack,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp)
            ) {
                Text("Back", maxLines = 1, softWrap = false)
            }
        }
    )
}
