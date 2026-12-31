package io.github.askjer.mygpslocation.export

import io.github.askjer.mygpslocation.gpx.GpxRoute
import io.github.askjer.mygpslocation.model.LocationTagRecord
import io.github.askjer.mygpslocation.model.TrackingLog
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Pure 100% FOSS exporters for GPX 1.1, KML 2.2, and RFC 7946 GeoJSON.
 */
object GeoFormatExporter {

    fun gpxRouteToGpx(route: GpxRoute): String {
        val sb = StringBuilder()
        sb.appendLine("""<?xml version="1.0" encoding="UTF-8"?>""")
        sb.appendLine("""<gpx version="1.1" creator="My GPS Location" xmlns="http://www.topografix.com/GPX/1/1">""")
        sb.appendLine("  <trk>")
        sb.appendLine("    <name>${escapeXml(route.name)}</name>")
        sb.appendLine("    <trkseg>")
        for (wp in route.waypoints) {
            val lat = String.format(Locale.US, "%.6f", wp.point.latitude)
            val lon = String.format(Locale.US, "%.6f", wp.point.longitude)
            sb.append("""      <trkpt lat="$lat" lon="$lon">""")
            wp.elevationMeters?.let {
                sb.append("<ele>${String.format(Locale.US, "%.2f", it)}</ele>")
            }
            wp.timestampMs?.let {
                sb.append("<time>${formatIsoUtc(it)}</time>")
            }
            sb.appendLine("</trkpt>")
        }
        sb.appendLine("    </trkseg>")
        sb.appendLine("  </trk>")
        sb.appendLine("</gpx>")
        return sb.toString()
    }

    fun trackingLogToGpx(log: TrackingLog): String {
        val sb = StringBuilder()
        sb.appendLine("""<?xml version="1.0" encoding="UTF-8"?>""")
        sb.appendLine("""<gpx version="1.1" creator="My GPS Location" xmlns="http://www.topografix.com/GPX/1/1">""")
        sb.appendLine("  <metadata>")
        sb.appendLine("    <name>${escapeXml(log.title)}</name>")
        if (log.notes.isNotBlank()) {
            sb.appendLine("    <desc>${escapeXml(log.notes)}</desc>")
        }
        sb.appendLine("    <time>${formatIsoUtc(log.startedAtMs)}</time>")
        sb.appendLine("  </metadata>")

        for (wp in log.waypoints) {
            val lat = String.format(Locale.US, "%.6f", wp.point.latitude)
            val lon = String.format(Locale.US, "%.6f", wp.point.longitude)
            sb.appendLine("""  <wpt lat="$lat" lon="$lon">""")
            wp.altitudeMeters?.let {
                sb.appendLine("    <ele>${String.format(Locale.US, "%.2f", it)}</ele>")
            }
            sb.appendLine("    <time>${formatIsoUtc(wp.timestampMs)}</time>")
            sb.appendLine("    <name>${escapeXml(wp.title)}</name>")
            if (wp.notes.isNotBlank()) {
                sb.appendLine("    <desc>${escapeXml(wp.notes)}</desc>")
            }
            sb.appendLine("  </wpt>")
        }

        sb.appendLine("  <trk>")
        sb.appendLine("    <name>${escapeXml(log.title)}</name>")
        sb.appendLine("    <trkseg>")
        for (pt in log.points) {
            val lat = String.format(Locale.US, "%.6f", pt.latitude)
            val lon = String.format(Locale.US, "%.6f", pt.longitude)
            sb.append("""      <trkpt lat="$lat" lon="$lon">""")
            pt.altitudeMeters?.let {
                sb.append("<ele>${String.format(Locale.US, "%.2f", it)}</ele>")
            }
            sb.append("<time>${formatIsoUtc(pt.timestampMs)}</time>")
            sb.appendLine("</trkpt>")
        }
        sb.appendLine("    </trkseg>")
        sb.appendLine("  </trk>")
        sb.appendLine("</gpx>")
        return sb.toString()
    }

    fun trackingLogToKml(log: TrackingLog): String {
        val sb = StringBuilder()
        sb.appendLine("""<?xml version="1.0" encoding="UTF-8"?>""")
        sb.appendLine("""<kml xmlns="http://www.opengis.net/kml/2.2">""")
        sb.appendLine("  <Document>")
        sb.appendLine("    <name>${escapeXml(log.title)}</name>")
        if (log.notes.isNotBlank()) {
            sb.appendLine("    <description>${escapeXml(log.notes)}</description>")
        }
        sb.appendLine("    <Style id=\"trackLine\"><LineStyle><color>ff2a4ed9</color><width>4</width></LineStyle></Style>")
        sb.appendLine("    <Placemark>")
        sb.appendLine("      <name>${escapeXml(log.title)}</name>")
        sb.appendLine("      <styleUrl>#trackLine</styleUrl>")
        sb.appendLine("      <LineString>")
        sb.appendLine("        <tessellate>1</tessellate>")
        sb.append("        <coordinates>")
        sb.append(
            log.points.joinToString(" ") { pt ->
                val alt = pt.altitudeMeters ?: 0.0
                String.format(Locale.US, "%.6f,%.6f,%.1f", pt.longitude, pt.latitude, alt)
            }
        )
        sb.appendLine("</coordinates>")
        sb.appendLine("      </LineString>")
        sb.appendLine("    </Placemark>")

        for (wp in log.waypoints) {
            val alt = wp.altitudeMeters ?: 0.0
            sb.appendLine("    <Placemark>")
            sb.appendLine("      <name>${escapeXml(wp.title)}</name>")
            if (wp.notes.isNotBlank()) {
                sb.appendLine("      <description>${escapeXml(wp.notes)}</description>")
            }
            sb.appendLine("      <Point><coordinates>${String.format(Locale.US, "%.6f,%.6f,%.1f", wp.point.longitude, wp.point.latitude, alt)}</coordinates></Point>")
            sb.appendLine("    </Placemark>")
        }

        sb.appendLine("  </Document>")
        sb.appendLine("</kml>")
        return sb.toString()
    }

    fun trackingLogToGeoJson(log: TrackingLog): String {
        val features = mutableListOf<String>()
        val coords = log.points.joinToString(",") { pt ->
            if (pt.altitudeMeters != null) {
                String.format(Locale.US, "[%.6f,%.6f,%.2f]", pt.longitude, pt.latitude, pt.altitudeMeters)
            } else {
                String.format(Locale.US, "[%.6f,%.6f]", pt.longitude, pt.latitude)
            }
        }
        features.add(
            """
            {
              "type": "Feature",
              "properties": {
                "name": ${jsonStr(log.title)},
                "notes": ${jsonStr(log.notes)},
                "startedAt": ${jsonStr(formatIsoUtc(log.startedAtMs))},
                "endedAt": ${jsonStr(formatIsoUtc(log.endedAtMs))},
                "distanceMeters": ${String.format(Locale.US, "%.2f", log.totalDistanceMeters)},
                "pointCount": ${log.points.size}
              },
              "geometry": {
                "type": "LineString",
                "coordinates": [$coords]
              }
            }
            """.trimIndent()
        )

        for (wp in log.waypoints) {
            val ptCoords = if (wp.altitudeMeters != null) {
                String.format(Locale.US, "[%.6f,%.6f,%.2f]", wp.point.longitude, wp.point.latitude, wp.altitudeMeters)
            } else {
                String.format(Locale.US, "[%.6f,%.6f]", wp.point.longitude, wp.point.latitude)
            }
            features.add(
                """
                {
                  "type": "Feature",
                  "properties": {
                    "type": "waypoint",
                    "name": ${jsonStr(wp.title)},
                    "notes": ${jsonStr(wp.notes)},
                    "timestamp": ${jsonStr(formatIsoUtc(wp.timestampMs))}
                  },
                  "geometry": {
                    "type": "Point",
                    "coordinates": $ptCoords
                  }
                }
                """.trimIndent()
            )
        }

        return """
        {
          "type": "FeatureCollection",
          "features": [
            ${features.joinToString(",\n")}
          ]
        }
        """.trimIndent()
    }

    fun locationTagToKml(record: LocationTagRecord): String {
        val alt = record.altitudeMeters ?: 0.0
        val desc = listOfNotNull(
            record.addressSubtitle.takeIf { it.isNotBlank() },
            record.notes.takeIf { it.isNotBlank() }
        ).joinToString("\n\n")
        return """
<?xml version="1.0" encoding="UTF-8"?>
<kml xmlns="http://www.opengis.net/kml/2.2">
  <Document>
    <Placemark>
      <name>${escapeXml(record.title)}</name>
      <description>${escapeXml(desc)}</description>
      <Point>
        <coordinates>${String.format(Locale.US, "%.6f,%.6f,%.1f", record.point.longitude, record.point.latitude, alt)}</coordinates>
      </Point>
    </Placemark>
  </Document>
</kml>
        """.trimIndent()
    }

    fun locationTagToGeoJson(record: LocationTagRecord): String {
        val coords = if (record.altitudeMeters != null) {
            String.format(Locale.US, "[%.6f,%.6f,%.2f]", record.point.longitude, record.point.latitude, record.altitudeMeters)
        } else {
            String.format(Locale.US, "[%.6f,%.6f]", record.point.longitude, record.point.latitude)
        }
        return """
{
  "type": "FeatureCollection",
  "features": [
    {
      "type": "Feature",
      "properties": {
        "name": ${jsonStr(record.title)},
        "address": ${jsonStr(record.addressSubtitle)},
        "notes": ${jsonStr(record.notes)},
        "mapZoomLevel": ${String.format(Locale.US, "%.1f", record.mapZoomLevel)},
        "createdAt": ${jsonStr(formatIsoUtc(record.createdAtMs))}
      },
      "geometry": {
        "type": "Point",
        "coordinates": $coords
      }
    }
  ]
}
        """.trimIndent()
    }

    private fun formatIsoUtc(timestampMs: Long): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        return fmt.format(Date(timestampMs))
    }

    private fun escapeXml(raw: String): String {
        val sb = StringBuilder(raw.length)
        for (ch in raw) {
            when (ch) {
                '&' -> sb.append("&amp;")
                '<' -> sb.append("&lt;")
                '>' -> sb.append("&gt;")
                '"' -> sb.append("&quot;")
                '\'' -> sb.append("&apos;")
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    private fun jsonStr(raw: String): String {
        val escaped = raw
            .replace("\\", "\\\\")
            .replace("\"", "\\\"")
            .replace("\n", "\\n")
            .replace("\r", "\\r")
            .replace("\t", "\\t")
        return "\"$escaped\""
    }
}
