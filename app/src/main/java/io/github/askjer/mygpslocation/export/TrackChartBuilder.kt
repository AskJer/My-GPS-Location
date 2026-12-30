package io.github.askjer.mygpslocation.export

import io.github.askjer.mygpslocation.location.GeoMovementMath
import io.github.askjer.mygpslocation.model.TrackPoint
import java.util.Locale
import kotlin.math.max

data class ChartSample(
    val distanceMeters: Double,
    val value: Double
)

/**
 * Pure series extraction and inline SVG chart generation for GPS track elevation & speed profiles.
 */
object TrackChartBuilder {

    fun extractElevationSeries(points: List<TrackPoint>): List<ChartSample> {
        if (points.isEmpty()) return emptyList()
        val samples = mutableListOf<ChartSample>()
        var cumulativeDist = 0.0
        for (i in points.indices) {
            if (i > 0) {
                cumulativeDist += points[i - 1].toGeoPoint().distanceMetersTo(points[i].toGeoPoint())
            }
            val ele = points[i].altitudeMeters
            if (ele != null && ele.isFinite()) {
                samples.add(ChartSample(cumulativeDist, ele))
            }
        }
        return samples
    }

    fun extractSpeedSeries(points: List<TrackPoint>): List<ChartSample> {
        if (points.isEmpty()) return emptyList()
        val samples = mutableListOf<ChartSample>()
        var cumulativeDist = 0.0
        for (i in points.indices) {
            var segDist = 0.0
            if (i > 0) {
                segDist = points[i - 1].toGeoPoint().distanceMetersTo(points[i].toGeoPoint())
                cumulativeDist += segDist
            }
            val directSpeed = points[i].speedMps?.toDouble()
            val computedSpeed = when {
                directSpeed != null && directSpeed.isFinite() && directSpeed >= 0.0 -> directSpeed
                i > 0 -> {
                    val dtSec = (points[i].timestampMs - points[i - 1].timestampMs) / 1000.0
                    if (dtSec > 0.2) (segDist / dtSec).coerceIn(0.0, 120.0) else 0.0
                }
                else -> 0.0
            }
            samples.add(ChartSample(cumulativeDist, computedSpeed))
        }
        return samples
    }

    fun buildElevationChartSvg(points: List<TrackPoint>): String? {
        val series = extractElevationSeries(points)
        if (series.size < 2) return null
        return buildAreaChartSvg(
            series = series,
            strokeHex = "#0b5f7a",
            fillHex = "#0b5f7a",
            unitSuffix = "m",
            title = "Elevation Profile"
        )
    }

    fun buildSpeedChartSvg(points: List<TrackPoint>): String? {
        val series = extractSpeedSeries(points)
        if (series.size < 2 || series.maxOf { it.value } <= 0.05) return null
        return buildAreaChartSvg(
            series = series,
            strokeHex = "#1d6b52",
            fillHex = "#1d6b52",
            unitSuffix = "m/s",
            title = "Speed Profile"
        )
    }

    private fun buildAreaChartSvg(
        series: List<ChartSample>,
        strokeHex: String,
        fillHex: String,
        unitSuffix: String,
        title: String
    ): String {
        val width = 760.0
        val height = 210.0
        val padLeft = 58.0
        val padRight = 20.0
        val padTop = 24.0
        val padBottom = 34.0
        val plotW = width - padLeft - padRight
        val plotH = height - padTop - padBottom

        val maxDist = max(series.last().distanceMeters, 1.0)
        val minVal = series.minOf { it.value }
        val maxVal = series.maxOf { it.value }
        val spanVal = max(maxVal - minVal, 1.0)

        fun px(s: ChartSample): Pair<Double, Double> {
            val x = padLeft + (s.distanceMeters / maxDist) * plotW
            val y = padTop + plotH - ((s.value - minVal) / spanVal) * plotH
            return x to y
        }

        val lineCoords = series.joinToString(" ") { s ->
            val (x, y) = px(s)
            String.format(Locale.US, "%.1f,%.1f", x, y)
        }
        val firstX = padLeft
        val lastX = padLeft + plotW
        val baseY = padTop + plotH
        val areaPoints = String.format(
            Locale.US,
            "%.1f,%.1f %s %.1f,%.1f",
            firstX,
            baseY,
            lineCoords,
            lastX,
            baseY
        )

        val maxLabel = String.format(Locale.US, "%.1f %s", maxVal, unitSuffix)
        val midLabel = String.format(Locale.US, "%.1f %s", (minVal + maxVal) / 2.0, unitSuffix)
        val minLabel = String.format(Locale.US, "%.1f %s", minVal, unitSuffix)
        val distLabel = GeoMovementMath.formatDistance(series.last().distanceMeters)

        return """
        <svg viewBox="0 0 760 210" xmlns="http://www.w3.org/2000/svg" class="svg-map" role="img" aria-label="$title">
          <rect width="760" height="210" fill="#f8fbfc" />
          <g stroke="#dce6eb" stroke-width="1">
            <line x1="$padLeft" y1="$padTop" x2="$lastX" y2="$padTop" />
            <line x1="$padLeft" y1="${padTop + plotH / 2.0}" x2="$lastX" y2="${padTop + plotH / 2.0}" />
            <line x1="$padLeft" y1="$baseY" x2="$lastX" y2="$baseY" />
          </g>
          <polygon fill="$fillHex" fill-opacity="0.16" points="$areaPoints" />
          <polyline fill="none" stroke="$strokeHex" stroke-width="2.8" stroke-linecap="round" stroke-linejoin="round" points="$lineCoords" />
          <g font-family="system-ui, sans-serif" font-size="11" fill="#52616b">
            <text x="6" y="${padTop + 4}">$maxLabel</text>
            <text x="6" y="${padTop + plotH / 2.0 + 4}">$midLabel</text>
            <text x="6" y="${baseY + 4}">$minLabel</text>
            <text x="$padLeft" y="${height - 10}">0 m</text>
            <text x="${lastX - 58}" y="${height - 10}">$distLabel</text>
          </g>
        </svg>
        """.trimIndent()
    }
}
