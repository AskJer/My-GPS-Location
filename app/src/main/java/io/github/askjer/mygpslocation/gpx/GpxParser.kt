package io.github.askjer.mygpslocation.gpx

import io.github.askjer.mygpslocation.location.GeoMovementMath
import io.github.askjer.mygpslocation.model.GeoPoint
import org.w3c.dom.Element
import org.w3c.dom.NodeList
import java.io.InputStream
import javax.xml.parsers.DocumentBuilderFactory

/**
 * 100% FOSS GPX 1.0 / 1.1 parser using standard XML DOM APIs (no external dependencies).
 * Supports track points (<trkpt>), route points (<rtept>), and waypoints (<wpt>).
 */
object GpxParser {

    fun parse(
        inputStream: InputStream,
        fallbackName: String = "Imported GPX Route"
    ): GpxRoute {
        val factory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = false
            setFeatureSafe("http://apache.org/xml/features/disallow-doctype-decl", true)
            setFeatureSafe("http://xml.org/sax/features/external-general-entities", false)
            setFeatureSafe("http://xml.org/sax/features/external-parameter-entities", false)
            setExpandEntityReferencesSafe(false)
        }

        val document = factory.newDocumentBuilder().parse(inputStream)
        document.documentElement?.normalize()

        val trackPoints = extractWaypoints(document.getElementsByTagName("trkpt"))
        val routePoints = if (trackPoints.isEmpty()) {
            extractWaypoints(document.getElementsByTagName("rtept"))
        } else {
            emptyList()
        }
        val bareWaypoints = if (trackPoints.isEmpty() && routePoints.isEmpty()) {
            extractWaypoints(document.getElementsByTagName("wpt"))
        } else {
            emptyList()
        }

        val rawPoints = when {
            trackPoints.isNotEmpty() -> trackPoints
            routePoints.isNotEmpty() -> routePoints
            else -> bareWaypoints
        }

        val cleaned = deduplicateConsecutive(rawPoints)
        require(cleaned.size >= 2) {
            "GPX file must contain at least 2 distinct valid coordinates."
        }

        val routeName = extractFirstName(document.getElementsByTagName("trk"))
            ?: extractFirstName(document.getElementsByTagName("rte"))
            ?: extractFirstName(document.getElementsByTagName("metadata"))
            ?: fallbackName

        return GpxRoute(
            name = routeName,
            waypoints = cleaned,
            totalDistanceMeters = computeTotalDistance(cleaned)
        )
    }

    /**
     * Generates a closed sample loop route around [center] so users can test
     * GPX route playback anywhere on the map without needing an external file.
     */
    fun createDemoLoopRoute(
        center: GeoPoint,
        radiusMeters: Double = 220.0,
        altitudeMeters: Double = 15.0
    ): GpxRoute {
        val bearings = listOf(0.0, 45.0, 90.0, 135.0, 180.0, 225.0, 270.0, 315.0, 0.0)
        val waypoints = bearings.map { bearing ->
            GpxWaypoint(
                point = GeoMovementMath.moveByMeters(center, radiusMeters, bearing),
                elevationMeters = altitudeMeters
            )
        }
        return GpxRoute(
            name = "Demo Loop (${GeoMovementMath.formatDistance(computeTotalDistance(waypoints))})",
            waypoints = waypoints,
            totalDistanceMeters = computeTotalDistance(waypoints)
        )
    }

    private fun extractWaypoints(nodes: NodeList): List<GpxWaypoint> {
        val result = ArrayList<GpxWaypoint>(nodes.length)
        for (i in 0 until nodes.length) {
            val element = nodes.item(i) as? Element ?: continue
            val lat = element.getAttribute("lat").toDoubleOrNull() ?: continue
            val lon = element.getAttribute("lon").toDoubleOrNull() ?: continue
            val point = GeoPoint(latitude = lat, longitude = lon)
            if (!point.isValid()) continue

            val eleNodes = element.getElementsByTagName("ele")
            val elevation = if (eleNodes.length > 0) {
                eleNodes.item(0)?.textContent?.trim()?.toDoubleOrNull()
            } else {
                null
            }
            result.add(GpxWaypoint(point = point, elevationMeters = elevation))
        }
        return result
    }

    private fun extractFirstName(parentNodes: NodeList): String? {
        for (i in 0 until parentNodes.length) {
            val element = parentNodes.item(i) as? Element ?: continue
            val children = element.childNodes
            for (j in 0 until children.length) {
                val child = children.item(j) as? Element ?: continue
                if (child.tagName.equals("name", ignoreCase = true)) {
                    val text = child.textContent?.trim()
                    if (!text.isNullOrEmpty()) return text
                }
            }
        }
        return null
    }

    private fun deduplicateConsecutive(points: List<GpxWaypoint>): List<GpxWaypoint> {
        if (points.size <= 1) return points
        val filtered = ArrayList<GpxWaypoint>(points.size)
        filtered.add(points.first())
        for (i in 1 until points.size) {
            val candidate = points[i]
            val previous = filtered.last()
            if (previous.point.distanceMetersTo(candidate.point) >= 0.25) {
                filtered.add(candidate)
            }
        }
        return filtered
    }

    private fun computeTotalDistance(waypoints: List<GpxWaypoint>): Double {
        var total = 0.0
        for (i in 1 until waypoints.size) {
            total += waypoints[i - 1].point.distanceMetersTo(waypoints[i].point)
        }
        return total
    }

    private fun DocumentBuilderFactory.setFeatureSafe(name: String, value: Boolean) {
        try {
            setFeature(name, value)
        } catch (_: Exception) {
            // Some Android XML parser builds ignore optional SAX features.
        }
    }

    private fun DocumentBuilderFactory.setExpandEntityReferencesSafe(value: Boolean) {
        try {
            isExpandEntityReferences = value
        } catch (_: Exception) {
        }
    }
}
