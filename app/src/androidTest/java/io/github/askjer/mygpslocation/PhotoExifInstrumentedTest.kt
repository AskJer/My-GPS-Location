package io.github.askjer.mygpslocation

import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.util.Base64
import androidx.exifinterface.media.ExifInterface
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.askjer.mygpslocation.data.MediaStorageHelper
import io.github.askjer.mygpslocation.export.HtmlReportExporter
import io.github.askjer.mygpslocation.model.GeoPoint
import io.github.askjer.mygpslocation.model.LocationTagRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.FileOutputStream

@RunWith(AndroidJUnit4::class)
class PhotoExifInstrumentedTest {

    @Test
    fun embeddedHtmlPhotoRetainsPreservedCameraExifAndOverwrittenGpsMetadata() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val sourceFile = File(context.cacheDir, "exif_test_camera_source.jpg")
        val browserSavedFile = File(context.cacheDir, "exif_test_browser_saved.jpg")
        var importedFileName: String? = null

        try {
            // 1. Create a real JPEG simulating a rotated camera capture with camera EXIF and old GPS.
            val bmp = Bitmap.createBitmap(120, 80, Bitmap.Config.ARGB_8888)
            bmp.eraseColor(Color.rgb(40, 120, 160))
            FileOutputStream(sourceFile).use { out ->
                bmp.compress(Bitmap.CompressFormat.JPEG, 92, out)
            }
            bmp.recycle()

            val cameraExif = ExifInterface(sourceFile.absolutePath)
            cameraExif.setAttribute(ExifInterface.TAG_MAKE, "motorola")
            cameraExif.setAttribute(ExifInterface.TAG_MODEL, "moto g 5G - 2024")
            cameraExif.setAttribute(ExifInterface.TAG_F_NUMBER, "1.8")
            cameraExif.setAttribute(ExifInterface.TAG_FOCAL_LENGTH, "4710/1000")
            cameraExif.setAttribute(ExifInterface.TAG_DATETIME_ORIGINAL, "2026:12:30 14:20:00")
            cameraExif.setAttribute(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_ROTATE_90.toString()
            )
            cameraExif.setLatLong(10.0, 20.0)
            cameraExif.setAltitude(999.0)
            cameraExif.saveAttributes()

            // 2. Import photo through MediaStorageHelper (rotates upright + preserves camera EXIF).
            val imported = MediaStorageHelper.importPhotoFromUri(context, Uri.fromFile(sourceFile))
            assertNotNull(imported)
            importedFileName = imported!!.fileName

            // 3. Save LocationTagRecord & overwrite GPS + Software + Description + UserComment EXIF.
            val fixedCaptureMs = 1798643045000L // 2026-12-30T15:04:05Z
            val photoWithFixedTime = imported.copy(capturedAtMs = fixedCaptureMs)
            val record = LocationTagRecord(
                id = "instrumented-tag-1",
                title = "Granite Overlook",
                addressSubtitle = "Wasatch Range, Utah",
                notes = "Clear southern horizon; trail splits left.",
                point = GeoPoint(latitude = 40.68826, longitude = -112.00800),
                altitudeMeters = 1345.5,
                accuracyMeters = 3.5f,
                mapZoomLevel = 16.5,
                photos = listOf(photoWithFixedTime),
                createdAtMs = fixedCaptureMs,
                updatedAtMs = fixedCaptureMs
            )
            MediaStorageHelper.applyRecordExifToAllPhotos(context, record)

            // 4. Export single-file HTML and extract the data:image/jpeg;base64,... bytes verbatim
            //    (identical to Right-click -> Save image as... in a desktop or mobile browser).
            val storedPhotoFile = MediaStorageHelper.photoFile(context, imported.fileName)
            val dataUri = MediaStorageHelper.fileToDataUri(storedPhotoFile, "image/jpeg")
            assertNotNull(dataUri)

            val html = HtmlReportExporter.buildLocationRecordHtml(
                record = record,
                mapSnapshotDataUri = null,
                photosWithDataUris = listOf(photoWithFixedTime to dataUri!!)
            )

            val match = Regex("""src="data:image/jpeg;base64,([^"]+)"""").find(html)
            assertNotNull("Expected embedded base64 JPEG in HTML", match)
            val decodedBytes = Base64.decode(match!!.groupValues[1], Base64.DEFAULT)
            browserSavedFile.writeBytes(decodedBytes)

            // 5. Read back EXIF from the browser-saved JPEG and assert every requirement.
            val verified = ExifInterface(browserSavedFile.absolutePath)

            // Original camera EXIF preserved (with orientation normalized after pixel rotation)
            assertEquals("motorola", verified.getAttribute(ExifInterface.TAG_MAKE))
            assertEquals("moto g 5G - 2024", verified.getAttribute(ExifInterface.TAG_MODEL))
            assertEquals("1.8", verified.getAttribute(ExifInterface.TAG_F_NUMBER))
            assertEquals("4710/1000", verified.getAttribute(ExifInterface.TAG_FOCAL_LENGTH))
            assertEquals("2026:12:30 14:20:00", verified.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL))
            assertEquals(
                ExifInterface.ORIENTATION_NORMAL,
                verified.getAttributeInt(ExifInterface.TAG_ORIENTATION, -1)
            )

            // GPS coordinates, altitude, UTC date/time, and processing method overwritten from app
            val latLong = verified.latLong
            assertNotNull(latLong)
            assertEquals(40.68826, latLong!![0], 1e-4)
            assertEquals(-112.00800, latLong[1], 1e-4)
            assertEquals(1345.5, verified.getAltitude(Double.NaN), 0.5)
            assertEquals("2026:12:30", verified.getAttribute(ExifInterface.TAG_GPS_DATESTAMP))
            assertEquals("15:04:05", verified.getAttribute(ExifInterface.TAG_GPS_TIMESTAMP))
            assertEquals("My GPS Location", verified.getAttribute(ExifInterface.TAG_GPS_PROCESSING_METHOD))

            // App name, ImageDescription, and UserComment written cleanly
            assertTrue(
                verified.getAttribute(ExifInterface.TAG_SOFTWARE).orEmpty().startsWith("My GPS Location")
            )
            assertEquals(
                "Granite Overlook - Wasatch Range, Utah",
                verified.getAttribute(ExifInterface.TAG_IMAGE_DESCRIPTION)
            )
            val comment = verified.getAttribute(ExifInterface.TAG_USER_COMMENT).orEmpty()
            assertTrue(comment.contains("Clear southern horizon; trail splits left."))
            assertTrue(comment.contains("My GPS Location"))
            assertTrue(comment.contains("Zoom 16.5"))
        } finally {
            sourceFile.delete()
            browserSavedFile.delete()
            MediaStorageHelper.deletePhotoFile(context, importedFileName)
        }
    }
}
