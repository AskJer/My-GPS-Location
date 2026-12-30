package io.github.askjer.mygpslocation.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import io.github.askjer.mygpslocation.export.ChartSample
import io.github.askjer.mygpslocation.export.TrackChartBuilder
import io.github.askjer.mygpslocation.model.TrackPoint
import java.util.Locale
import kotlin.math.max

@Composable
fun TrackChartsCard(
    points: List<TrackPoint>,
    modifier: Modifier = Modifier
) {
    val elevationSeries = remember(points) { TrackChartBuilder.extractElevationSeries(points) }
    val speedSeries = remember(points) { TrackChartBuilder.extractSpeedSeries(points) }
    val showElevation = elevationSeries.size >= 2
    val showSpeed = speedSeries.size >= 2 && (speedSeries.maxOfOrNull { it.value } ?: 0.0) > 0.05

    if (!showElevation && !showSpeed) return

    Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        if (showElevation) {
            MiniProfileChart(
                title = "Elevation Profile",
                series = elevationSeries,
                unit = "m",
                lineColor = MaterialTheme.colorScheme.primary
            )
        }
        if (showSpeed) {
            MiniProfileChart(
                title = "Speed Profile",
                series = speedSeries,
                unit = "m/s",
                lineColor = MaterialTheme.colorScheme.secondary
            )
        }
    }
}

@Composable
private fun MiniProfileChart(
    title: String,
    series: List<ChartSample>,
    unit: String,
    lineColor: Color
) {
    val minVal = series.minOf { it.value }
    val maxVal = series.maxOf { it.value }
    val maxDist = max(series.last().distanceMeters, 1.0)
    val spanVal = max(maxVal - minVal, 1.0)
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)

    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(12.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    color = lineColor
                )
                Text(
                    text = String.format(Locale.US, "%.1f – %.1f %s", minVal, maxVal, unit),
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(84.dp)
            ) {
                val w = size.width
                val h = size.height
                val topPad = 6f
                val bottomPad = 6f
                val plotH = (h - topPad - bottomPad).coerceAtLeast(10f)

                // Horizontal reference grid lines
                drawLine(gridColor, Offset(0f, topPad), Offset(w, topPad), strokeWidth = 1f)
                drawLine(gridColor, Offset(0f, topPad + plotH / 2f), Offset(w, topPad + plotH / 2f), strokeWidth = 1f)
                drawLine(gridColor, Offset(0f, h - bottomPad), Offset(w, h - bottomPad), strokeWidth = 1f)

                val linePath = Path()
                val fillPath = Path()
                series.forEachIndexed { index, sample ->
                    val x = ((sample.distanceMeters / maxDist) * w).toFloat().coerceIn(0f, w)
                    val y = (topPad + plotH - ((sample.value - minVal) / spanVal) * plotH).toFloat()
                    if (index == 0) {
                        linePath.moveTo(x, y)
                        fillPath.moveTo(x, h - bottomPad)
                        fillPath.lineTo(x, y)
                    } else {
                        linePath.lineTo(x, y)
                        fillPath.lineTo(x, y)
                    }
                }
                fillPath.lineTo(w, h - bottomPad)
                fillPath.close()

                drawPath(path = fillPath, color = lineColor.copy(alpha = 0.16f))
                drawPath(
                    path = linePath,
                    color = lineColor,
                    style = Stroke(
                        width = 4f,
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round
                    )
                )
            }
        }
    }
}
