package io.github.askjer.mygpslocation.export

import android.content.Context
import io.github.askjer.mygpslocation.data.AppPreferencesRepository
import io.github.askjer.mygpslocation.data.MediaStorageHelper
import io.github.askjer.mygpslocation.data.RecordsRepository
import io.github.askjer.mygpslocation.model.LocationTagRecord
import io.github.askjer.mygpslocation.model.MockConfig
import io.github.askjer.mygpslocation.model.SavedLocation
import io.github.askjer.mygpslocation.model.TrackingLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

@Serializable
data class BackupManifest(
    val schemaVersion: Int = 1,
    val exportedAtMs: Long = System.currentTimeMillis(),
    val config: MockConfig = MockConfig(),
    val favorites: List<SavedLocation> = emptyList(),
    val recents: List<SavedLocation> = emptyList(),
    val locationTags: List<LocationTagRecord> = emptyList(),
    val trackingLogs: List<TrackingLog> = emptyList()
)

data class BackupSummary(
    val tagsCount: Int,
    val tracksCount: Int,
    val favoritesCount: Int,
    val mediaFilesCount: Int
)

/**
 * 100% FOSS local ZIP backup & restore for Settings, Favorites, Recents,
 * Location Tag Records (with photos), and GPS Tracking Logs (with snapshots & waypoint photos).
 */
object BackupArchiveManager {
    private const val MANIFEST_ENTRY = "backup_manifest.json"
    private const val PHOTOS_PREFIX = "tag_photos/"
    private const val SNAPSHOTS_PREFIX = "map_snapshots/"

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = true
    }

    suspend fun exportBackup(
        context: Context,
        preferencesRepository: AppPreferencesRepository,
        recordsRepository: RecordsRepository,
        outputStream: OutputStream
    ): BackupSummary = withContext(Dispatchers.IO) {
        val manifest = BackupManifest(
            config = preferencesRepository.configFlow.first(),
            favorites = preferencesRepository.favoritesFlow.first(),
            recents = preferencesRepository.recentsFlow.first(),
            locationTags = recordsRepository.locationTagsFlow.value,
            trackingLogs = recordsRepository.trackingLogsFlow.value
        )

        var mediaCount = 0
        ZipOutputStream(outputStream).use { zip ->
            zip.putNextEntry(ZipEntry(MANIFEST_ENTRY))
            zip.write(json.encodeToString(BackupManifest.serializer(), manifest).toByteArray(Charsets.UTF_8))
            zip.closeEntry()

            val photoNames = linkedSetOf<String>()
            manifest.locationTags.forEach { tag -> tag.photos.forEach { photoNames.add(it.fileName) } }
            manifest.trackingLogs.forEach { log ->
                log.waypoints.mapNotNull { it.photoFileName }.forEach { photoNames.add(it) }
            }

            for (name in photoNames) {
                val safeName = safeEntryFileName(name) ?: continue
                val file = MediaStorageHelper.photoFile(context, safeName)
                if (file.isFile) {
                    zip.putNextEntry(ZipEntry("$PHOTOS_PREFIX$safeName"))
                    file.inputStream().use { it.copyTo(zip) }
                    zip.closeEntry()
                    mediaCount += 1
                }
            }

            val snapshotNames = linkedSetOf<String>()
            manifest.locationTags.mapNotNull { it.mapSnapshotFileName }.forEach { snapshotNames.add(it) }
            manifest.trackingLogs.mapNotNull { it.mapSnapshotFileName }.forEach { snapshotNames.add(it) }

            for (name in snapshotNames) {
                val safeName = safeEntryFileName(name) ?: continue
                val file = MediaStorageHelper.snapshotFile(context, safeName)
                if (file.isFile) {
                    zip.putNextEntry(ZipEntry("$SNAPSHOTS_PREFIX$safeName"))
                    file.inputStream().use { it.copyTo(zip) }
                    zip.closeEntry()
                    mediaCount += 1
                }
            }
        }

        BackupSummary(
            tagsCount = manifest.locationTags.size,
            tracksCount = manifest.trackingLogs.size,
            favoritesCount = manifest.favorites.size,
            mediaFilesCount = mediaCount
        )
    }

    suspend fun restoreBackup(
        context: Context,
        preferencesRepository: AppPreferencesRepository,
        recordsRepository: RecordsRepository,
        inputStream: InputStream
    ): BackupSummary = withContext(Dispatchers.IO) {
        var manifest: BackupManifest? = null
        var restoredMedia = 0

        ZipInputStream(inputStream).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                val entryName = entry.name
                if (!entry.isDirectory && isSafeZipEntryPath(entryName)) {
                    when {
                        entryName == MANIFEST_ENTRY -> {
                            val raw = zip.readBytes().toString(Charsets.UTF_8)
                            manifest = json.decodeFromString(BackupManifest.serializer(), raw)
                        }

                        entryName.startsWith(PHOTOS_PREFIX) -> {
                            val fileName = safeEntryFileName(entryName.removePrefix(PHOTOS_PREFIX))
                            if (fileName != null) {
                                val outFile = MediaStorageHelper.photoFile(context, fileName)
                                writeStreamToFile(zip, outFile)
                                restoredMedia += 1
                            }
                        }

                        entryName.startsWith(SNAPSHOTS_PREFIX) -> {
                            val fileName = safeEntryFileName(entryName.removePrefix(SNAPSHOTS_PREFIX))
                            if (fileName != null) {
                                val outFile = MediaStorageHelper.snapshotFile(context, fileName)
                                writeStreamToFile(zip, outFile)
                                restoredMedia += 1
                            }
                        }
                    }
                }
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }

        val parsed = manifest ?: throw IllegalArgumentException("Backup archive is missing backup_manifest.json.")

        preferencesRepository.updateConfig(parsed.config)
        preferencesRepository.replaceFavoritesAndRecents(parsed.favorites, parsed.recents)
        recordsRepository.replaceAll(parsed.locationTags, parsed.trackingLogs)

        BackupSummary(
            tagsCount = parsed.locationTags.size,
            tracksCount = parsed.trackingLogs.size,
            favoritesCount = parsed.favorites.size,
            mediaFilesCount = restoredMedia
        )
    }

    internal fun isSafeZipEntryPath(entryName: String): Boolean {
        if (entryName.isBlank()) return false
        if (entryName.startsWith("/") || entryName.startsWith("\\")) return false
        if (entryName.contains("..")) return false
        return true
    }

    private fun safeEntryFileName(raw: String): String? {
        if (raw.isBlank() || raw.contains('/') || raw.contains('\\') || raw.contains("..")) {
            return null
        }
        return raw
    }

    private fun writeStreamToFile(input: InputStream, dest: File) {
        dest.parentFile?.mkdirs()
        dest.outputStream().use { out ->
            input.copyTo(out)
        }
    }
}
