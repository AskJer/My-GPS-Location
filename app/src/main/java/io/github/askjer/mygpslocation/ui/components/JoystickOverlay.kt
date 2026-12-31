package io.github.askjer.mygpslocation.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.PictureInPictureAlt
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.askjer.mygpslocation.location.GeoMovementMath
import io.github.askjer.mygpslocation.location.MovementSpeedPreset
import java.util.Locale
import kotlin.math.abs
import kotlin.math.hypot

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun JoystickOverlay(
    speedMps: Float,
    liveSpeedMps: Float,
    liveBearingDeg: Float,
    onJoystickMoved: (east: Float, north: Float) -> Unit,
    onSpeedChanged: (Float) -> Unit,
    onPopOutFloatingOverlay: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val currentOnJoystickMoved by rememberUpdatedState(onJoystickMoved)

    DisposableEffect(Unit) {
        onDispose {
            currentOnJoystickMoved(0f, 0f)
        }
    }

    val isNarrowScreen = LocalConfiguration.current.screenWidthDp < 360
    val padSizeDp = if (isNarrowScreen) 104.dp else 128.dp
    val maxRadiusPx = with(LocalDensity.current) { (if (isNarrowScreen) 34.dp else 44.dp).toPx() }
    var knobOffset by remember { mutableStateOf(Offset.Zero) }

    val primaryColor = MaterialTheme.colorScheme.primary
    val secondaryColor = MaterialTheme.colorScheme.secondary
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    val outlineColor = MaterialTheme.colorScheme.outline

    Surface(
        shape = RoundedCornerShape(20.dp),
        shadowElevation = 8.dp,
        tonalElevation = 4.dp,
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
        modifier = modifier.widthIn(max = if (isNarrowScreen) 232.dp else 296.dp)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.padding(horizontal = 2.dp)
            ) {
                Column(modifier = Modifier.padding(end = 8.dp)) {
                    Text(
                        text = "GPS Joystick",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    val telemetry = if (liveSpeedMps > 0.05f) {
                        String.format(
                            Locale.US,
                            "%.1f m/s · %s %.0f°",
                            liveSpeedMps,
                            GeoMovementMath.cardinalDirection(liveBearingDeg),
                            liveBearingDeg
                        )
                    } else {
                        "Drag to move · ${GeoMovementMath.formatSpeed(speedMps)}"
                    }
                    Text(
                        text = telemetry,
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onPopOutFloatingOverlay,
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.PictureInPictureAlt,
                            contentDescription = "Pop out floating joystick over other apps",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(
                        onClick = {
                            knobOffset = Offset.Zero
                            currentOnJoystickMoved(0f, 0f)
                            onClose()
                        },
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = "Close joystick",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(padSizeDp)
                    .pointerInput(maxRadiusPx) {
                        detectDragGestures(
                            onDragEnd = {
                                knobOffset = Offset.Zero
                                currentOnJoystickMoved(0f, 0f)
                            },
                            onDragCancel = {
                                knobOffset = Offset.Zero
                                currentOnJoystickMoved(0f, 0f)
                            },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                val candidate = knobOffset + dragAmount
                                val dist = hypot(candidate.x.toDouble(), candidate.y.toDouble()).toFloat()
                                val clamped = if (dist > maxRadiusPx && dist > 0f) {
                                    Offset(
                                        x = candidate.x / dist * maxRadiusPx,
                                        y = candidate.y / dist * maxRadiusPx
                                    )
                                } else {
                                    candidate
                                }
                                knobOffset = clamped
                                val east = (clamped.x / maxRadiusPx).coerceIn(-1f, 1f)
                                // Screen Y increases downward, so North is -Y.
                                val north = (-clamped.y / maxRadiusPx).coerceIn(-1f, 1f)
                                currentOnJoystickMoved(east, north)
                            }
                        )
                    }
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val outerRadius = size.minDimension / 2f - 6.dp.toPx()

                    drawCircle(
                        color = trackColor.copy(alpha = 0.65f),
                        radius = outerRadius,
                        center = center
                    )
                    drawCircle(
                        color = outlineColor.copy(alpha = 0.45f),
                        radius = outerRadius,
                        center = center,
                        style = Stroke(width = 2.dp.toPx())
                    )

                    // Cardinal crosshair ticks
                    val tickOuter = outerRadius - 4.dp.toPx()
                    val tickInner = outerRadius - 12.dp.toPx()
                    val tickColor = outlineColor.copy(alpha = 0.55f)
                    drawLine(
                        color = primaryColor,
                        start = Offset(center.x, center.y - tickOuter),
                        end = Offset(center.x, center.y - tickInner),
                        strokeWidth = 3.dp.toPx()
                    )
                    drawLine(
                        color = tickColor,
                        start = Offset(center.x, center.y + tickOuter),
                        end = Offset(center.x, center.y + tickInner),
                        strokeWidth = 2.dp.toPx()
                    )
                    drawLine(
                        color = tickColor,
                        start = Offset(center.x - tickOuter, center.y),
                        end = Offset(center.x - tickInner, center.y),
                        strokeWidth = 2.dp.toPx()
                    )
                    drawLine(
                        color = tickColor,
                        start = Offset(center.x + tickOuter, center.y),
                        end = Offset(center.x + tickInner, center.y),
                        strokeWidth = 2.dp.toPx()
                    )

                    // Direction vector line from center to thumbstick
                    val thumbCenter = center + knobOffset
                    if (knobOffset != Offset.Zero) {
                        drawLine(
                            color = secondaryColor.copy(alpha = 0.7f),
                            start = center,
                            end = thumbCenter,
                            strokeWidth = 3.dp.toPx()
                        )
                    }

                    // Draggable thumb knob
                    drawCircle(
                        color = if (knobOffset != Offset.Zero) secondaryColor else primaryColor,
                        radius = 20.dp.toPx(),
                        center = thumbCenter
                    )
                    drawCircle(
                        color = Color.White,
                        radius = 20.dp.toPx(),
                        center = thumbCenter,
                        style = Stroke(width = 2.5.dp.toPx())
                    )
                }

                Text(
                    text = "N",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = primaryColor,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 8.dp)
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                MovementSpeedPreset.entries.forEach { preset ->
                    FilterChip(
                        selected = abs(speedMps - preset.speedMps) < 0.25f,
                        onClick = { onSpeedChanged(preset.speedMps) },
                        label = {
                            Text(
                                text = preset.label,
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    )
                }
            }
        }
    }
}
