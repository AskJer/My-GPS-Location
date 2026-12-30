package io.github.askjer.mygpslocation.export

import io.github.askjer.mygpslocation.location.GeoMovementMath
import io.github.askjer.mygpslocation.model.GeoPoint
import io.github.askjer.mygpslocation.model.LocationTagPhoto
import io.github.askjer.mygpslocation.model.LocationTagRecord
import io.github.askjer.mygpslocation.model.TrackPoint
import io.github.askjer.mygpslocation.model.TrackWaypoint
import io.github.askjer.mygpslocation.model.TrackingLog
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Generates 100% self-contained single-file HTML5 reports for [LocationTagRecord]s
 * and [TrackingLog]s with all maps and photos embedded inline (zero external requests).
 */
object HtmlReportExporter {

    fun buildLocationRecordHtml(
        record: LocationTagRecord,
        mapSnapshotDataUri: String?,
        photosWithDataUris: List<Pair<LocationTagPhoto, String>>
    ): String {
        val createdStr = formatTimestamp(record.createdAtMs)
        val coordsStr = record.point.formatCoordinates(6)
        val safeTitle = escapeHtml(record.title.ifBlank { coordsStr })
        val safeAddress = escapeHtml(record.addressSubtitle)
        val safeNotes = escapeHtml(record.notes).replace("\n", "<br>")

        val mapMarkup = if (!mapSnapshotDataUri.isNullOrBlank()) {
            """
            <figure class="map-frame">
              <img src="$mapSnapshotDataUri" alt="Map centered on $safeTitle" class="map-img" />
              <figcaption>Centered at $coordsStr · Zoom ${String.format(Locale.US, "%.1f", record.mapZoomLevel)} · Map data © OpenStreetMap contributors / OpenFreeMap</figcaption>
            </figure>
            """.trimIndent()
        } else {
            """
            <figure class="map-frame">
              ${buildOfflineLocationSvg(record.point, record.mapZoomLevel)}
              <figcaption>Offline vector coordinate map centered at $coordsStr · Saved zoom ${String.format(Locale.US, "%.1f", record.mapZoomLevel)}</figcaption>
            </figure>
            """.trimIndent()
        }

        val photosMarkup = if (photosWithDataUris.isEmpty()) {
            ""
        } else {
            val cards = photosWithDataUris.mapIndexed { index, (photo, dataUri) ->
                val cap = escapeHtml(
                    photo.caption.ifBlank { "Photo ${index + 1} · ${formatTimestamp(photo.capturedAtMs)}" }
                )
                """
                <figure class="photo-card">
                  <img src="$dataUri" alt="$cap" class="photo-img" onclick="openLightbox(this.src, this.alt)" />
                  <figcaption>$cap</figcaption>
                </figure>
                """.trimIndent()
            }.joinToString("\n")
            """
            <section class="card">
              <h2>Photos (${photosWithDataUris.size})</h2>
              <div class="photo-grid">
                $cards
              </div>
            </section>
            """.trimIndent()
        }

        val notesMarkup = if (record.notes.isNotBlank()) {
            """
            <section class="card">
              <h2>Notes</h2>
              <div class="notes-body">$safeNotes</div>
            </section>
            """.trimIndent()
        } else {
            ""
        }

        val altitudeText = record.altitudeMeters?.let { String.format(Locale.US, "%.1f m", it) } ?: "—"
        val accuracyText = record.accuracyMeters?.let { String.format(Locale.US, "±%.1f m", it) } ?: "—"

        return """
<!DOCTYPE html>
<html lang="en">
<head>
  <meta charset="UTF-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1.0" />
  <title>$safeTitle — My GPS Location Record</title>
  <style>${sharedStyles()}</style>
</head>
<body>
  <main class="container">
    <header class="hero">
      <div class="badge">Location Record</div>
      <h1>$safeTitle</h1>
      ${if (safeAddress.isNotBlank()) "<p class=\"subtitle\">$safeAddress</p>" else ""}
      <p class="meta">Recorded $createdStr</p>
    </header>

    <section class="stats-grid">
      <div class="stat"><span class="stat-label">Coordinates</span><span class="stat-value mono">$coordsStr</span></div>
      <div class="stat"><span class="stat-label">Map Zoom</span><span class="stat-value">${String.format(Locale.US, "%.1f", record.mapZoomLevel)}</span></div>
      <div class="stat"><span class="stat-label">Altitude</span><span class="stat-value">$altitudeText</span></div>
      <div class="stat"><span class="stat-label">Accuracy</span><span class="stat-value">$accuracyText</span></div>
    </section>

    <section class="card">
      <h2>Location Map</h2>
      $mapMarkup
    </section>

    $notesMarkup
    $photosMarkup

    <footer class="footer">
      Exported as a self-contained offline HTML report by <strong>My GPS Location</strong> (100% FOSS · GPL-3.0).<br />
      Map data © OpenStreetMap contributors (ODbL 1.0) · Tiles by OpenFreeMap.
    </footer>
  </main>

  <div id="lightbox" class="lightbox" onclick="closeLightbox()">
    <img id="lightbox-img" src="" alt="" />
    <p id="lightbox-caption"></p>
  </div>

  <script>
    function openLightbox(src, caption) {
      document.getElementById('lightbox-img').src = src;
      document.getElementById('lightbox-caption').textContent = caption || '';
      document.getElementById('lightbox').classList.add('open');
    }
    function closeLightbox() {
      document.getElementById('lightbox').classList.remove('open');
    }
    document.addEventListener('keydown', function(e) {
      if (e.key === 'Escape') closeLightbox();
    });
  </script>
</body>
</html>
        """.trimIndent()
    }

    fun buildTrackingLogHtml(
        log: TrackingLog,
        mapSnapshotDataUri: String?,
        waypointsWithPhotoDataUris: List<Pair<TrackWaypoint, String?>> = emptyList()
    ): String {
        val safeTitle = escapeHtml(log.title.ifBlank { "GPS Tracking Log" })
        val startedStr = formatTimestamp(log.startedAtMs)
        val endedStr = formatTimestamp(log.endedAtMs)
        val durationStr = formatDuration(log.durationMs)
        val distanceStr = GeoMovementMath.formatDistance(log.totalDistanceMeters)
        val avgSpeedStr = GeoMovementMath.formatSpeed(log.averageSpeedMps)
        val maxSpeedStr = GeoMovementMath.formatSpeed(log.maxSpeedMps)
        val elevText = if (log.minAltitudeMeters != null && log.maxAltitudeMeters != null) {
            String.format(Locale.US, "%.0f m – %.0f m", log.minAltitudeMeters, log.maxAltitudeMeters)
        } else {
            "—"
        }

        val mapMarkup = if (!mapSnapshotDataUri.isNullOrBlank()) {
            """
            <figure class="map-frame">
              <img src="$mapSnapshotDataUri" alt="Tracked GPS path for $safeTitle" class="map-img" />
              <figcaption>Path traveled ($distanceStr · ${log.points.size} points · Green = Start, Red = End) · Map data © OpenStreetMap contributors / OpenFreeMap</figcaption>
            </figure>
            """.trimIndent()
        } else {
            """
            <figure class="map-frame">
              ${buildOfflineTrackSvg(log.points)}
              <figcaption>Offline vector path diagram ($distanceStr · ${log.points.size} points · Green = Start, Red = End)</figcaption>
            </figure>
            """.trimIndent()
        }

        val notesMarkup = if (log.notes.isNotBlank()) {
            """
            <section class="card">
              <h2>Trip Notes</h2>
              <div class="notes-body">${escapeHtml(log.notes).replace("\n", "<br>")}</div>
            </section>
            """.trimIndent()
        } else {
            ""
        }

        val elevationChartSvg = TrackChartBuilder.buildElevationChartSvg(log.points)
        val speedChartSvg = TrackChartBuilder.buildSpeedChartSvg(log.points)
        val chartsMarkup = if (elevationChartSvg != null || speedChartSvg != null) {
            buildString {
                if (elevationChartSvg != null) {
                    appendLine(
                        """
                        <section class="card">
                          <h2>Elevation Profile</h2>
                          $elevationChartSvg
                        </section>
                        """.trimIndent()
                    )
                }
                if (speedChartSvg != null) {
                    appendLine(
                        """
                        <section class="card">
                          <h2>Speed Profile</h2>
                          $speedChartSvg
                        </section>
                        """.trimIndent()
                    )
                }
            }
        } else {
            ""
        }

        val waypointsMarkup = if (waypointsWithPhotoDataUris.isNotEmpty()) {
            val cards = waypointsWithPhotoDataUris.mapIndexed { idx, (wp, photoUri) ->
                val wpTitle = escapeHtml(wp.title.ifBlank { "Waypoint ${idx + 1}" })
                val wpNotes = escapeHtml(wp.notes).replace("\n", "<br>")
                val wpCoords = wp.point.formatCoordinates(6)
                val photoHtml = if (!photoUri.isNullOrBlank()) {
                    """<img src="$photoUri" alt="$wpTitle" class="photo-img" onclick="openLightbox(this.src, this.alt)" />"""
                } else {
                    ""
                }
                """
                <figure class="photo-card">
                  $photoHtml
                  <figcaption>
                    <strong>#${idx + 1} · $wpTitle</strong><br />
                    <span class="mono">$wpCoords · ${formatTimeOnly(wp.timestampMs)}</span>
                    ${if (wpNotes.isNotBlank()) "<br />$wpNotes" else ""}
                  </figcaption>
                </figure>
                """.trimIndent()
            }.joinToString("\n")
            """
            <section class="card">
              <h2>Waypoints &amp; Photos (${waypointsWithPhotoDataUris.size})</h2>
              <div class="photo-grid">
                $cards
              </div>
            </section>
            """.trimIndent()
        } else {
            ""
        }

        val sampledPoints = downsamplePoints(log.points, maxCount = 200)
        val tableRows = sampledPoints.mapIndexed { idx, pt ->
            val alt = pt.altitudeMeters?.let { String.format(Locale.US, "%.1f m", it) } ?: "—"
            val spd = pt.speedMps?.let { String.format(Locale.US, "%.1f m/s", it) } ?: "—"
            """
            <tr>
              <td>${idx + 1}</td>
              <td class="mono">${formatTimeOnly(pt.timestampMs)}</td>
              <td class="mono">${String.format(Locale.US, "%.6f, %.6f", pt.latitude, pt.longitude)}</td>
              <td>$alt</td>
              <td>$spd</td>
            </tr>
            """.trimIndent()
        }.joinToString("\n")

        val gpxPointsJs = log.points.joinToString(",") { pt ->
            val ele = pt.altitudeMeters?.let { String.format(Locale.US, "%.2f", it) } ?: "null"
            "[${String.format(Locale.US, "%.6f", pt.latitude)},${String.format(Locale.US, "%.6f", pt.longitude)},$ele,${pt.timestampMs}]"
        }

        return """
<!DOCTYPE html>
<html lang="en">
<head>
  <meta charset="UTF-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1.0" />
  <title>$safeTitle — My GPS Location Tracking Log</title>
  <style>${sharedStyles()}</style>
</head>
<body>
  <main class="container">
    <header class="hero">
      <div class="badge track-badge">GPS Tracking Log</div>
      <h1>$safeTitle</h1>
      <p class="meta">$startedStr → $endedStr</p>
    </header>

    <section class="stats-grid">
      <div class="stat"><span class="stat-label">Distance</span><span class="stat-value">$distanceStr</span></div>
      <div class="stat"><span class="stat-label">Duration</span><span class="stat-value">$durationStr</span></div>
      <div class="stat"><span class="stat-label">Avg Speed</span><span class="stat-value">$avgSpeedStr</span></div>
      <div class="stat"><span class="stat-label">Max Speed</span><span class="stat-value">$maxSpeedStr</span></div>
      <div class="stat"><span class="stat-label">Points</span><span class="stat-value">${log.points.size}</span></div>
      <div class="stat"><span class="stat-label">Elevation</span><span class="stat-value">$elevText</span></div>
    </section>

    <section class="card">
      <div class="card-header">
        <h2>Path Map</h2>
        <button class="btn" onclick="downloadGpx()">Download .GPX</button>
      </div>
      $mapMarkup
    </section>

    $notesMarkup
    $chartsMarkup
    $waypointsMarkup

    <section class="card">
      <h2>Track Points (${sampledPoints.size}${if (sampledPoints.size < log.points.size) " sampled of ${log.points.size}" else ""})</h2>
      <div class="table-wrap">
        <table>
          <thead>
            <tr><th>#</th><th>Time</th><th>Coordinates</th><th>Altitude</th><th>Speed</th></tr>
          </thead>
          <tbody>
            $tableRows
          </tbody>
        </table>
      </div>
    </section>

    <footer class="footer">
      Exported as a self-contained offline HTML report by <strong>My GPS Location</strong> (100% FOSS · GPL-3.0).<br />
      Map data © OpenStreetMap contributors (ODbL 1.0) · Tiles by OpenFreeMap.
    </footer>
  </main>

  <div id="lightbox" class="lightbox" onclick="closeLightbox()">
    <img id="lightbox-img" src="" alt="" />
    <p id="lightbox-caption"></p>
  </div>

  <script>
    function openLightbox(src, caption) {
      document.getElementById('lightbox-img').src = src;
      document.getElementById('lightbox-caption').textContent = caption || '';
      document.getElementById('lightbox').classList.add('open');
    }
    function closeLightbox() {
      document.getElementById('lightbox').classList.remove('open');
    }
    document.addEventListener('keydown', function(e) {
      if (e.key === 'Escape') closeLightbox();
    });
    const TRACK_NAME = ${jsonStringLiteral(log.title)};
    const TRACK_POINTS = [$gpxPointsJs];
    function downloadGpx() {
      const esc = s => String(s).replace(/&/g,'&amp;').replace(/</g,'&lt;').replace(/>/g,'&gt;');
      let xml = '<?xml version="1.0" encoding="UTF-8"?>\n';
      xml += '<gpx version="1.1" creator="My GPS Location">\n  <trk>\n    <name>' + esc(TRACK_NAME) + '</name>\n    <trkseg>\n';
      for (const p of TRACK_POINTS) {
        xml += '      <trkpt lat="' + p[0] + '" lon="' + p[1] + '">';
        if (p[2] !== null) xml += '<ele>' + p[2] + '</ele>';
        xml += '<time>' + new Date(p[3]).toISOString() + '</time></trkpt>\n';
      }
      xml += '    </trkseg>\n  </trk>\n</gpx>\n';
      const blob = new Blob([xml], { type: 'application/gpx+xml' });
      const url = URL.createObjectURL(blob);
      const a = document.createElement('a');
      a.href = url;
      a.download = TRACK_NAME.replace(/[^a-zA-Z0-9._-]+/g, '_') + '.gpx';
      a.click();
      URL.revokeObjectURL(url);
    }
  </script>
</body>
</html>
        """.trimIndent()
    }

    internal fun buildOfflineLocationSvg(point: GeoPoint, zoomLevel: Double): String {
        val coords = point.formatCoordinates(6)
        return """
        <svg viewBox="0 0 800 460" xmlns="http://www.w3.org/2000/svg" class="svg-map">
          <rect width="800" height="460" fill="#eef4f7" />
          <g stroke="#d2dfe6" stroke-width="1">
            <line x1="0" y1="115" x2="800" y2="115" /><line x1="0" y1="230" x2="800" y2="230" /><line x1="0" y1="345" x2="800" y2="345" />
            <line x1="200" y1="0" x2="200" y2="460" /><line x1="400" y1="0" x2="400" y2="460" /><line x1="600" y1="0" x2="600" y2="460" />
          </g>
          <circle cx="400" cy="230" r="42" fill="#0b5f7a" fill-opacity="0.16" />
          <circle cx="400" cy="230" r="11" fill="#0b5f7a" stroke="#ffffff" stroke-width="3" />
          <rect x="20" y="406" width="340" height="34" rx="8" fill="#ffffff" fill-opacity="0.92" />
          <text x="34" y="428" font-family="monospace" font-size="14" fill="#172026">$coords · Zoom ${String.format(Locale.US, "%.1f", zoomLevel)}</text>
        </svg>
        """.trimIndent()
    }

    internal fun buildOfflineTrackSvg(points: List<TrackPoint>): String {
        if (points.isEmpty()) {
            return buildOfflineLocationSvg(GeoPoint(0.0, 0.0), 2.0)
        }
        val width = 800.0
        val height = 460.0
        val pad = 54.0

        val minLat = points.minOf { it.latitude }
        val maxLat = points.maxOf { it.latitude }
        val minLon = points.minOf { it.longitude }
        val maxLon = points.maxOf { it.longitude }
        val latSpan = max(maxLat - minLat, 0.0005)
        val lonSpan = max(maxLon - minLon, 0.0005)

        fun project(p: TrackPoint): Pair<Double, Double> {
            val x = pad + ((p.longitude - minLon) / lonSpan) * (width - pad * 2)
            val y = height - pad - ((p.latitude - minLat) / latSpan) * (height - pad * 2)
            return x to y
        }

        val polyPoints = points.joinToString(" ") { p ->
            val (x, y) = project(p)
            String.format(Locale.US, "%.1f,%.1f", x, y)
        }
        val (sx, sy) = project(points.first())
        val (ex, ey) = project(points.last())

        return """
        <svg viewBox="0 0 800 460" xmlns="http://www.w3.org/2000/svg" class="svg-map">
          <rect width="800" height="460" fill="#eef4f7" />
          <g stroke="#d2dfe6" stroke-width="1">
            <line x1="0" y1="115" x2="800" y2="115" /><line x1="0" y1="230" x2="800" y2="230" /><line x1="0" y1="345" x2="800" y2="345" />
            <line x1="200" y1="0" x2="200" y2="460" /><line x1="400" y1="0" x2="400" y2="460" /><line x1="600" y1="0" x2="600" y2="460" />
          </g>
          <polyline fill="none" stroke="#ffffff" stroke-width="9" stroke-linecap="round" stroke-linejoin="round" points="$polyPoints" />
          <polyline fill="none" stroke="#d94e2a" stroke-width="5" stroke-linecap="round" stroke-linejoin="round" points="$polyPoints" />
          <circle cx="${String.format(Locale.US, "%.1f", sx)}" cy="${String.format(Locale.US, "%.1f", sy)}" r="10" fill="#1d8348" stroke="#ffffff" stroke-width="3" />
          <circle cx="${String.format(Locale.US, "%.1f", ex)}" cy="${String.format(Locale.US, "%.1f", ey)}" r="10" fill="#c0392b" stroke="#ffffff" stroke-width="3" />
        </svg>
        """.trimIndent()
    }

    internal fun downsamplePoints(points: List<TrackPoint>, maxCount: Int): List<TrackPoint> {
        if (points.size <= maxCount || maxCount < 2) return points
        val result = ArrayList<TrackPoint>(maxCount)
        val step = (points.size - 1).toDouble() / (maxCount - 1).toDouble()
        for (i in 0 until maxCount) {
            val index = (i * step).roundToInt().coerceIn(0, points.lastIndex)
            result.add(points[index])
        }
        return result
    }

    fun formatDuration(durationMs: Long): String {
        val totalSeconds = (durationMs / 1000L).coerceAtLeast(0L)
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return if (hours > 0) {
            String.format(Locale.US, "%dh %02dm %02ds", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%02dm %02ds", minutes, seconds)
        }
    }

    internal fun escapeHtml(raw: String): String {
        val sb = StringBuilder(raw.length)
        for (ch in raw) {
            when (ch) {
                '&' -> sb.append("&amp;")
                '<' -> sb.append("&lt;")
                '>' -> sb.append("&gt;")
                '"' -> sb.append("&quot;")
                '\'' -> sb.append("&#39;")
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    private fun jsonStringLiteral(raw: String): String {
        val escaped = raw
            .replace("\\", "\\\\")
            .replace("\"", "\\\"")
            .replace("\n", "\\n")
            .replace("\r", "")
            .replace("<", "\\u003c")
            .replace(">", "\\u003e")
        return "\"$escaped\""
    }

    private fun formatTimestamp(ms: Long): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss z", Locale.US)
        return fmt.format(Date(ms))
    }

    private fun formatTimeOnly(ms: Long): String {
        val fmt = SimpleDateFormat("HH:mm:ss", Locale.US)
        return fmt.format(Date(ms))
    }

    private fun sharedStyles(): String = """
        * { box-sizing: border-box; }
        body {
          margin: 0;
          padding: 24px 16px 48px;
          font-family: system-ui, -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif;
          background: #f2f6f8;
          color: #172026;
          line-height: 1.5;
        }
        .container { max-width: 960px; margin: 0 auto; display: flex; flex-direction: column; gap: 18px; }
        .hero {
          background: linear-gradient(135deg, #0b4f6c, #116789);
          color: #ffffff;
          padding: 24px;
          border-radius: 18px;
          box-shadow: 0 8px 24px rgba(11, 79, 108, 0.18);
        }
        .badge {
          display: inline-block;
          background: rgba(255,255,255,0.2);
          padding: 4px 10px;
          border-radius: 999px;
          font-size: 12px;
          font-weight: 600;
          letter-spacing: 0.04em;
          text-transform: uppercase;
          margin-bottom: 8px;
        }
        .track-badge { background: rgba(217, 78, 42, 0.85); }
        .hero h1 { margin: 0 0 6px; font-size: 26px; line-height: 1.2; }
        .hero .subtitle { margin: 0 0 6px; opacity: 0.92; font-size: 15px; }
        .hero .meta { margin: 0; opacity: 0.8; font-size: 13px; }
        .stats-grid {
          display: grid;
          grid-template-columns: repeat(auto-fit, minmax(150px, 1fr));
          gap: 10px;
        }
        .stat {
          background: #ffffff;
          padding: 12px 14px;
          border-radius: 14px;
          border: 1px solid #dbe5ea;
          display: flex;
          flex-direction: column;
          gap: 4px;
        }
        .stat-label { font-size: 11px; text-transform: uppercase; letter-spacing: 0.04em; color: #52616b; font-weight: 600; }
        .stat-value { font-size: 15px; font-weight: 600; color: #172026; }
        .mono { font-family: ui-monospace, SFMono-Regular, Menlo, Consolas, monospace; font-size: 13px; }
        .card {
          background: #ffffff;
          padding: 18px 20px;
          border-radius: 16px;
          border: 1px solid #dbe5ea;
        }
        .card-header { display: flex; align-items: center; justify-content: space-between; gap: 12px; margin-bottom: 10px; }
        .card h2 { margin: 0 0 12px; font-size: 18px; color: #0b4f6c; }
        .card-header h2 { margin: 0; }
        .btn {
          background: #0b5f7a;
          color: #ffffff;
          border: none;
          border-radius: 10px;
          padding: 8px 14px;
          font-size: 13px;
          font-weight: 600;
          cursor: pointer;
        }
        .btn:hover { background: #094b61; }
        .map-frame { margin: 0; }
        .map-img, .svg-map {
          width: 100%;
          height: auto;
          display: block;
          border-radius: 12px;
          border: 1px solid #d5e0e5;
        }
        figcaption { margin-top: 8px; font-size: 12px; color: #52616b; }
        .notes-body { font-size: 15px; color: #1f2933; white-space: normal; word-break: break-word; }
        .photo-grid {
          display: grid;
          grid-template-columns: repeat(auto-fill, minmax(220px, 1fr));
          gap: 12px;
        }
        .photo-card {
          margin: 0;
          background: #f8fbfc;
          border: 1px solid #dbe5ea;
          border-radius: 12px;
          overflow: hidden;
        }
        .photo-img {
          width: 100%;
          height: 200px;
          object-fit: cover;
          display: block;
          cursor: zoom-in;
        }
        .photo-card figcaption { padding: 8px 10px; margin: 0; font-size: 12px; color: #41484d; }
        .table-wrap { overflow-x: auto; }
        table { width: 100%; border-collapse: collapse; font-size: 13px; }
        th, td { text-align: left; padding: 8px 10px; border-bottom: 1px solid #e6edf0; }
        th { background: #f4f8fa; color: #41484d; font-weight: 600; }
        .footer { text-align: center; font-size: 12px; color: #52616b; padding-top: 8px; }
        .lightbox {
          display: none;
          position: fixed;
          inset: 0;
          background: rgba(10, 16, 20, 0.9);
          z-index: 9999;
          flex-direction: column;
          align-items: center;
          justify-content: center;
          padding: 24px;
        }
        .lightbox.open { display: flex; }
        .lightbox img { max-width: 95vw; max-height: 82vh; border-radius: 10px; }
        .lightbox p { color: #e2e8ec; margin-top: 12px; font-size: 14px; }
        @media print {
          body { background: #ffffff; padding: 0; }
          .btn { display: none; }
        }
    """.trimIndent()
}
