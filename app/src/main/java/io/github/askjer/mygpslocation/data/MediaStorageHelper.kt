package io.github.askjer.mygpslocation.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.util.Base64
import androidx.core.content.FileProvider
import androidx.exifinterface.media.ExifInterface
import io.github.askjer.mygpslocation.model.LocationTagPhoto
import io.github.askjer.mygpslocation.model.LocationTagRecord
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.math.max

/**
 * Manages app-private photo captures, EXIF orientation normalization, map snapshots,
 * and base64 data URI encoding for self-contained single-file HTML exports.
 */
object MediaStorageHelper {
    private const val PHOTOS_DIR = "tag_photos"
    private const val SNAPSHOTS_DIR = "map_snapshots"
    private const val CAMERA_CACHE_DIR = "camera_captures"
    private const val EXPORTS_CACHE_DIR = "exports"
    private const val MAX_PHOTO_DIMENSION_PX = 1600
    private const val PHOTO_JPEG_QUALITY = 82

    fun photosDir(context: Context): File =
        File(context.filesDir, PHOTOS_DIR).apply { mkdirs() }

    fun snapshotsDir(context: Context): File =
        File(context.filesDir, SNAPSHOTS_DIR).apply { mkdirs() }

    fun exportsCacheDir(context: Context): File =
        File(context.cacheDir, EXPORTS_CACHE_DIR).apply { mkdirs() }

    fun photoFile(context: Context, fileName: String): File =
        File(photosDir(context), fileName)

    fun snapshotFile(context: Context, fileName: String): File =
        File(snapshotsDir(context), fileName)

    fun createCameraCaptureTarget(context: Context): Pair<File, Uri> {
        val cacheDir = File(context.cacheDir, CAMERA_CACHE_DIR).apply { mkdirs() }
        val file = File(cacheDir, "capture_${UUID.randomUUID()}.jpg")
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        return file to uri
    }

    fun writeExportHtmlForSharing(context: Context, fileName: String, htmlContent: String): Uri {
        val safeName = sanitizeFileName(fileName, fallback = "export") + ".html"
        val outFile = File(exportsCacheDir(context), safeName)
        outFile.writeText(htmlContent, Charsets.UTF_8)
        return FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            outFile
        )
    }

    /**
     * Copies, EXIF-rotates, and downscales an image from a camera capture or gallery URI
     * into app-private storage while preserving original camera EXIF metadata so records
     * remain self-contained and retain readable EXIF when saved from exported HTML files.
     */
    fun importPhotoFromUri(context: Context, sourceUri: Uri): LocationTagPhoto? {
        val resolver = context.contentResolver
        var orientation = ExifInterface.ORIENTATION_NORMAL
        var preservedCameraExif: Map<String, String> = emptyMap()
        try {
            resolver.openInputStream(sourceUri)?.use { stream ->
                val sourceExif = ExifInterface(stream)
                orientation = sourceExif.getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
                preservedCameraExif = PhotoExifHelper.extractCameraExifSnapshot(sourceExif)
            }
        } catch (_: Exception) {
        }

        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(sourceUri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, boundsOpts)
        }
        val origWidth = boundsOpts.outWidth
        val origHeight = boundsOpts.outHeight
        if (origWidth <= 0 || origHeight <= 0) return null

        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = computeInSampleSize(origWidth, origHeight, MAX_PHOTO_DIMENSION_PX)
        }
        val decoded = resolver.openInputStream(sourceUri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOpts)
        } ?: return null

        val normalized = applyExifAndResize(decoded, orientation, MAX_PHOTO_DIMENSION_PX)
        if (normalized !== decoded) {
            decoded.recycle()
        }

        val outWidth = normalized.width
        val outHeight = normalized.height
        val capturedAtMs = System.currentTimeMillis()
        val photoId = UUID.randomUUID().toString()
        val fileName = "photo_$photoId.jpg"
        val destFile = photoFile(context, fileName)
        FileOutputStream(destFile).use { out ->
            normalized.compress(Bitmap.CompressFormat.JPEG, PHOTO_JPEG_QUALITY, out)
        }
        normalized.recycle()

        PhotoExifHelper.applyPreservedCameraExif(
            destFile = destFile,
            cameraAttributes = preservedCameraExif,
            widthPx = outWidth,
            heightPx = outHeight,
            capturedAtMs = capturedAtMs
        )

        return LocationTagPhoto(
            id = photoId,
            fileName = fileName,
            capturedAtMs = capturedAtMs
        )
    }

    fun applyRecordExifToAllPhotos(context: Context, record: LocationTagRecord) {
        for (photo in record.photos) {
            val file = photoFile(context, photo.fileName)
            PhotoExifHelper.writeLocationRecordExif(
                photoFile = file,
                record = record,
                photo = photo
            )
        }
    }

    fun saveMapSnapshot(context: Context, fileName: String, bitmap: Bitmap): File {
        val destFile = snapshotFile(context, fileName)
        FileOutputStream(destFile).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        return destFile
    }

    fun deletePhotoFile(context: Context, fileName: String?) {
        if (fileName.isNullOrBlank()) return
        try {
            photoFile(context, fileName).delete()
        } catch (_: Exception) {
        }
    }

    fun deleteSnapshotFile(context: Context, fileName: String?) {
        if (fileName.isNullOrBlank()) return
        try {
            snapshotFile(context, fileName).delete()
        } catch (_: Exception) {
        }
    }

    fun fileToDataUri(file: File?, mimeType: String): String? {
        if (file == null || !file.isFile || file.length() <= 0L) return null
        return try {
            val bytes = file.readBytes()
            val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
            "data:$mimeType;base64,$b64"
        } catch (_: Exception) {
            null
        }
    }

    fun sanitizeFileName(raw: String, fallback: String): String {
        val cleaned = raw.trim()
            .replace(Regex("[^a-zA-Z0-9._-]+"), "_")
            .trim('_', '.')
            .take(64)
        return cleaned.ifEmpty { fallback }
    }

    private fun computeInSampleSize(width: Int, height: Int, maxDim: Int): Int {
        var sample = 1
        var longest = max(width, height)
        while (longest / 2 >= maxDim) {
            sample *= 2
            longest /= 2
        }
        return sample
    }

    private fun applyExifAndResize(
        source: Bitmap,
        orientation: Int,
        maxDim: Int
    ): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.preScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.preScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.preScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.preScale(-1f, 1f)
            }
        }

        val rotated = if (!matrix.isIdentity) {
            Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
        } else {
            source
        }

        val longest = max(rotated.width, rotated.height)
        if (longest <= maxDim) {
            return rotated
        }

        val scale = maxDim.toFloat() / longest.toFloat()
        val targetW = (rotated.width * scale).toInt().coerceAtLeast(1)
        val targetH = (rotated.height * scale).toInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(rotated, targetW, targetH, true)
        if (rotated !== source) {
            rotated.recycle()
        }
        return scaled
    }
}
