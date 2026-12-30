package io.github.askjer.mygpslocation

import androidx.exifinterface.media.ExifInterface
import io.github.askjer.mygpslocation.data.PhotoExifHelper
import io.github.askjer.mygpslocation.model.GeoPoint
import io.github.askjer.mygpslocation.model.LocationTagRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhotoExifHelperTest {

    @Test
    fun `formats UTC GPS date and time stamps accurately`() {
        // 2026-12-30T15:04:05Z
        val epochMs = 1798643045000L
        assertEquals("2026:12:30", PhotoExifHelper.formatGpsDateStampUtc(epochMs))
        assertEquals("15:04:05", PhotoExifHelper.formatGpsTimeStampUtc(epochMs))
    }

    @Test
    fun `builds software tag, image description, and user comment with app attribution`() {
        assertEquals("My GPS Location 1.1.1", PhotoExifHelper.buildSoftwareTag("1.1.1"))
        assertEquals("My GPS Location", PhotoExifHelper.buildSoftwareTag("  "))

        val record = LocationTagRecord(
            id = "tag-1",
            title = "Granite Overlook",
            addressSubtitle = "Wasatch Range, Utah",
            notes = "Clear southern horizon; trail splits left.",
            point = GeoPoint(latitude = 40.68826, longitude = -112.00800),
            altitudeMeters = 1345.5,
            mapZoomLevel = 16.5,
            createdAtMs = 1798643045000L,
            updatedAtMs = 1798643045000L
        )

        assertEquals(
            "Granite Overlook - Wasatch Range, Utah",
            PhotoExifHelper.buildImageDescription(record)
        )

        val comment = PhotoExifHelper.buildUserComment(record)
        assertTrue(comment.contains("Granite Overlook - Wasatch Range, Utah"))
        assertTrue(comment.contains("Clear southern horizon; trail splits left."))
        assertTrue(comment.contains("My GPS Location"))
        assertTrue(comment.contains("40.688260, -112.008000"))
        assertTrue(comment.contains("Zoom 16.5"))
    }

    @Test
    fun `camera EXIF preservation whitelist excludes orientation, dimensions, GPS, and software`() {
        val tags = PhotoExifHelper.PRESERVED_CAMERA_EXIF_TAGS
        assertTrue(ExifInterface.TAG_MAKE in tags)
        assertTrue(ExifInterface.TAG_MODEL in tags)
        assertTrue(ExifInterface.TAG_DATETIME_ORIGINAL in tags)
        assertTrue(ExifInterface.TAG_F_NUMBER in tags)
        assertTrue(ExifInterface.TAG_FOCAL_LENGTH in tags)

        // These must be set or overwritten explicitly by our app rather than copied blindly.
        assertFalse(ExifInterface.TAG_ORIENTATION in tags)
        assertFalse(ExifInterface.TAG_IMAGE_WIDTH in tags)
        assertFalse(ExifInterface.TAG_IMAGE_LENGTH in tags)
        assertFalse(ExifInterface.TAG_SOFTWARE in tags)
        assertFalse(ExifInterface.TAG_GPS_LATITUDE in tags)
        assertFalse(ExifInterface.TAG_GPS_LONGITUDE in tags)
        assertFalse(ExifInterface.TAG_GPS_ALTITUDE in tags)
        assertFalse(ExifInterface.TAG_IMAGE_DESCRIPTION in tags)
        assertFalse(ExifInterface.TAG_USER_COMMENT in tags)
    }
}
