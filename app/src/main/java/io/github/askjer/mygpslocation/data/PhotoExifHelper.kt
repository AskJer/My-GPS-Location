package io.github.askjer.mygpslocation.data

import androidx.exifinterface.media.ExifInterface
import io.github.askjer.mygpslocation.BuildConfig
import io.github.askjer.mygpslocation.model.LocationTagPhoto
import io.github.askjer.mygpslocation.model.LocationTagRecord
import io.github.askjer.mygpslocation.model.TrackWaypoint
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Preserves original camera EXIF metadata and writes location-record GPS,
 * description, notes, and software tags into stored JPEGs so photos embedded
 * in exported HTML files retain readable EXIF when saved from any browser.
 */
object PhotoExifHelper {

    internal val PRESERVED_CAMERA_EXIF_TAGS = listOf(
        ExifInterface.TAG_MAKE,
        ExifInterface.TAG_MODEL,
        ExifInterface.TAG_LENS_MAKE,
        ExifInterface.TAG_LENS_MODEL,
        ExifInterface.TAG_LENS_SPECIFICATION,
        ExifInterface.TAG_BODY_SERIAL_NUMBER,
        ExifInterface.TAG_DATETIME,
        ExifInterface.TAG_DATETIME_ORIGINAL,
        ExifInterface.TAG_DATETIME_DIGITIZED,
        ExifInterface.TAG_OFFSET_TIME,
        ExifInterface.TAG_OFFSET_TIME_ORIGINAL,
        ExifInterface.TAG_OFFSET_TIME_DIGITIZED,
        ExifInterface.TAG_SUBSEC_TIME,
        ExifInterface.TAG_SUBSEC_TIME_ORIGINAL,
        ExifInterface.TAG_SUBSEC_TIME_DIGITIZED,
        ExifInterface.TAG_EXPOSURE_TIME,
        ExifInterface.TAG_F_NUMBER,
        ExifInterface.TAG_EXPOSURE_PROGRAM,
        ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY,
        ExifInterface.TAG_SHUTTER_SPEED_VALUE,
        ExifInterface.TAG_APERTURE_VALUE,
        ExifInterface.TAG_BRIGHTNESS_VALUE,
        ExifInterface.TAG_EXPOSURE_BIAS_VALUE,
        ExifInterface.TAG_MAX_APERTURE_VALUE,
        ExifInterface.TAG_METERING_MODE,
        ExifInterface.TAG_LIGHT_SOURCE,
        ExifInterface.TAG_FLASH,
        ExifInterface.TAG_FOCAL_LENGTH,
        ExifInterface.TAG_FOCAL_LENGTH_IN_35MM_FILM,
        ExifInterface.TAG_WHITE_BALANCE,
        ExifInterface.TAG_EXPOSURE_MODE,
        ExifInterface.TAG_DIGITAL_ZOOM_RATIO,
        ExifInterface.TAG_SCENE_CAPTURE_TYPE,
        ExifInterface.TAG_CONTRAST,
        ExifInterface.TAG_SATURATION,
        ExifInterface.TAG_SHARPNESS,
        ExifInterface.TAG_COLOR_SPACE,
        ExifInterface.TAG_ARTIST,
        ExifInterface.TAG_COPYRIGHT
    )

    fun extractCameraExifSnapshot(source: ExifInterface): Map<String, String> {
        val snapshot = linkedMapOf<String, String>()
        for (tag in PRESERVED_CAMERA_EXIF_TAGS) {
            val value = source.getAttribute(tag)
            if (!value.isNullOrBlank()) {
                snapshot[tag] = value
            }
        }
        return snapshot
    }

    fun applyPreservedCameraExif(
        destFile: File,
        cameraAttributes: Map<String, String>,
        widthPx: Int,
        heightPx: Int,
        capturedAtMs: Long,
        versionName: String = BuildConfig.VERSION_NAME
    ) {
        try {
            val exif = ExifInterface(destFile.absolutePath)
            for ((tag, value) in cameraAttributes) {
                exif.setAttribute(tag, value)
            }
            // Pixels are already rotated upright during import.
            exif.setAttribute(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL.toString()
            )
            exif.setAttribute(ExifInterface.TAG_IMAGE_WIDTH, widthPx.toString())
            exif.setAttribute(ExifInterface.TAG_IMAGE_LENGTH, heightPx.toString())
            exif.setAttribute(ExifInterface.TAG_SOFTWARE, buildSoftwareTag(versionName))

            val fallbackDateTime = formatExifDateTime(capturedAtMs)
            if (exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL).isNullOrBlank()) {
                exif.setAttribute(ExifInterface.TAG_DATETIME_ORIGINAL, fallbackDateTime)
            }
            if (exif.getAttribute(ExifInterface.TAG_DATETIME).isNullOrBlank()) {
                exif.setAttribute(ExifInterface.TAG_DATETIME, fallbackDateTime)
            }

            exif.saveAttributes()
        } catch (_: Exception) {
        }
    }

    /**
     * Preserves existing camera EXIF on [photoFile] while overwriting GPS coordinates,
     * altitude, UTC GPS date/time stamp, processing method, Software, ImageDescription,
     * and UserComment from [record].
     */
    fun writeLocationRecordExif(
        photoFile: File,
        record: LocationTagRecord,
        photo: LocationTagPhoto,
        versionName: String = BuildConfig.VERSION_NAME
    ) {
        if (!photoFile.isFile || !record.point.isValid()) return
        try {
            val exif = ExifInterface(photoFile.absolutePath)

            // Overwrite GPS position from our app's tagged LocationRecord.
            exif.setLatLong(record.point.latitude, record.point.longitude)

            val altitude = record.altitudeMeters
            if (altitude != null && altitude.isFinite()) {
                exif.setAltitude(altitude)
            } else {
                exif.setAttribute(ExifInterface.TAG_GPS_ALTITUDE, null)
                exif.setAttribute(ExifInterface.TAG_GPS_ALTITUDE_REF, null)
            }

            val timestampMs = photo.capturedAtMs.takeIf { it > 0L } ?: record.createdAtMs
            exif.setAttribute(ExifInterface.TAG_GPS_DATESTAMP, formatGpsDateStampUtc(timestampMs))
            exif.setAttribute(ExifInterface.TAG_GPS_TIMESTAMP, formatGpsTimeStampUtc(timestampMs))
            exif.setAttribute(ExifInterface.TAG_GPS_PROCESSING_METHOD, "My GPS Location")

            // Identify our app in standard EXIF Software tag.
            exif.setAttribute(ExifInterface.TAG_SOFTWARE, buildSoftwareTag(versionName))

            // Populate human-readable description and full notes/metadata comment.
            exif.setAttribute(ExifInterface.TAG_IMAGE_DESCRIPTION, buildImageDescription(record))
            exif.setAttribute(ExifInterface.TAG_USER_COMMENT, buildUserComment(record))

            exif.saveAttributes()
        } catch (_: Exception) {
        }
    }

    /**
     * Preserves camera EXIF on a track waypoint photo while writing GPS coordinates,
     * altitude, UTC timestamp, Software, ImageDescription, and UserComment from [waypoint].
     */
    fun writeTrackWaypointExif(
        photoFile: File,
        waypoint: TrackWaypoint,
        trackTitle: String = "",
        versionName: String = BuildConfig.VERSION_NAME
    ) {
        if (!photoFile.isFile || !waypoint.point.isValid()) return
        val syntheticRecord = LocationTagRecord(
            id = waypoint.id,
            title = waypoint.title.ifBlank { trackTitle.ifBlank { "Track Waypoint" } },
            addressSubtitle = trackTitle,
            notes = waypoint.notes,
            point = waypoint.point,
            altitudeMeters = waypoint.altitudeMeters,
            createdAtMs = waypoint.timestampMs,
            updatedAtMs = waypoint.timestampMs
        )
        val syntheticPhoto = LocationTagPhoto(
            id = waypoint.id,
            fileName = photoFile.name,
            capturedAtMs = waypoint.timestampMs
        )
        writeLocationRecordExif(
            photoFile = photoFile,
            record = syntheticRecord,
            photo = syntheticPhoto,
            versionName = versionName
        )
    }

    fun buildSoftwareTag(versionName: String): String {
        val cleaned = versionName.trim()
        return if (cleaned.isNotEmpty()) {
            "My GPS Location $cleaned"
        } else {
            "My GPS Location"
        }
    }

    fun buildImageDescription(record: LocationTagRecord): String {
        val title = record.title.trim().ifEmpty { record.point.formatCoordinates(6) }
        val address = record.addressSubtitle.trim()
        return if (address.isNotEmpty() && !title.equals(address, ignoreCase = true)) {
            "$title - $address"
        } else {
            title
        }
    }

    fun buildUserComment(record: LocationTagRecord): String {
        val parts = mutableListOf<String>()
        val description = buildImageDescription(record)
        parts.add(description)
        val notes = record.notes.trim()
        if (notes.isNotEmpty()) {
            parts.add(notes)
        }
        val zoomStr = String.format(Locale.US, "%.1f", record.mapZoomLevel)
        parts.add("Tagged with My GPS Location (${record.point.formatCoordinates(6)}, Zoom $zoomStr)")
        return parts.joinToString("\n")
    }

    fun formatGpsDateStampUtc(timestampMs: Long): String {
        val fmt = SimpleDateFormat("yyyy:MM:dd", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        return fmt.format(Date(timestampMs))
    }

    fun formatGpsTimeStampUtc(timestampMs: Long): String {
        val fmt = SimpleDateFormat("HH:mm:ss", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        return fmt.format(Date(timestampMs))
    }

    fun formatExifDateTime(timestampMs: Long): String {
        val fmt = SimpleDateFormat("yyyy:MM:dd HH:mm:ss", Locale.US)
        return fmt.format(Date(timestampMs))
    }
}
