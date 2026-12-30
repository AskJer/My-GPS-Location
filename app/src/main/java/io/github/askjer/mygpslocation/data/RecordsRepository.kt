package io.github.askjer.mygpslocation.data

import android.content.Context
import io.github.askjer.mygpslocation.model.LocationTagRecord
import io.github.askjer.mygpslocation.model.TrackingLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File

/**
 * Atomic JSON file repository for GPS tracking logs and tagged location records.
 * Keeps large track histories out of Preferences DataStore while staying 100% FOSS
 * with zero extra database/annotation-processor overhead.
 */
class RecordsRepository(
    private val context: Context
) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val mutex = Mutex()
    private val recordsDir = File(context.filesDir, "records").apply { mkdirs() }
    private val trackingLogsFile = File(recordsDir, "tracking_logs.json")
    private val locationTagsFile = File(recordsDir, "location_tags.json")

    private val trackingListSerializer = ListSerializer(TrackingLog.serializer())
    private val tagListSerializer = ListSerializer(LocationTagRecord.serializer())

    private val _trackingLogs = MutableStateFlow<List<TrackingLog>>(loadTrackingLogsSync())
    val trackingLogsFlow: StateFlow<List<TrackingLog>> = _trackingLogs.asStateFlow()

    private val _locationTags = MutableStateFlow<List<LocationTagRecord>>(loadLocationTagsSync())
    val locationTagsFlow: StateFlow<List<LocationTagRecord>> = _locationTags.asStateFlow()

    suspend fun upsertTrackingLog(log: TrackingLog) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val current = _trackingLogs.value.filterNot { it.id == log.id }.toMutableList()
            current.add(0, log)
            val sorted = current.sortedByDescending { it.startedAtMs }
            writeAtomically(trackingLogsFile, json.encodeToString(trackingListSerializer, sorted))
            _trackingLogs.value = sorted
        }
    }

    suspend fun updateTrackingLogSnapshot(id: String, snapshotFileName: String) =
        withContext(Dispatchers.IO) {
            mutex.withLock {
                val updated = _trackingLogs.value.map { log ->
                    if (log.id == id) log.copy(mapSnapshotFileName = snapshotFileName) else log
                }
                writeAtomically(trackingLogsFile, json.encodeToString(trackingListSerializer, updated))
                _trackingLogs.value = updated
            }
        }

    suspend fun replaceAll(
        locationTags: List<LocationTagRecord>,
        trackingLogs: List<TrackingLog>
    ) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val sortedTags = locationTags.sortedByDescending { it.createdAtMs }
            val sortedLogs = trackingLogs.sortedByDescending { it.startedAtMs }
            writeAtomically(locationTagsFile, json.encodeToString(tagListSerializer, sortedTags))
            writeAtomically(trackingLogsFile, json.encodeToString(trackingListSerializer, sortedLogs))
            _locationTags.value = sortedTags
            _trackingLogs.value = sortedLogs
        }
    }

    suspend fun deleteTrackingLog(id: String) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val removed = _trackingLogs.value.firstOrNull { it.id == id }
            val updated = _trackingLogs.value.filterNot { it.id == id }
            writeAtomically(trackingLogsFile, json.encodeToString(trackingListSerializer, updated))
            _trackingLogs.value = updated
            removed?.mapSnapshotFileName?.let { MediaStorageHelper.deleteSnapshotFile(context, it) }
            removed?.waypoints?.forEach { wp ->
                MediaStorageHelper.deletePhotoFile(context, wp.photoFileName)
            }
        }
    }

    suspend fun upsertLocationTag(record: LocationTagRecord) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val previous = _locationTags.value.firstOrNull { it.id == record.id }
            val current = _locationTags.value.filterNot { it.id == record.id }.toMutableList()
            current.add(0, record)
            val sorted = current.sortedByDescending { it.createdAtMs }
            writeAtomically(locationTagsFile, json.encodeToString(tagListSerializer, sorted))
            _locationTags.value = sorted

            // Clean up any photos removed during editing.
            if (previous != null) {
                val keptFiles = record.photos.map { it.fileName }.toSet()
                previous.photos
                    .filterNot { it.fileName in keptFiles }
                    .forEach { MediaStorageHelper.deletePhotoFile(context, it.fileName) }
            }
        }
    }

    suspend fun updateLocationTagSnapshot(id: String, snapshotFileName: String) =
        withContext(Dispatchers.IO) {
            mutex.withLock {
                val updated = _locationTags.value.map { tag ->
                    if (tag.id == id) tag.copy(mapSnapshotFileName = snapshotFileName) else tag
                }
                writeAtomically(locationTagsFile, json.encodeToString(tagListSerializer, updated))
                _locationTags.value = updated
            }
        }

    suspend fun deleteLocationTag(id: String) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val removed = _locationTags.value.firstOrNull { it.id == id }
            val updated = _locationTags.value.filterNot { it.id == id }
            writeAtomically(locationTagsFile, json.encodeToString(tagListSerializer, updated))
            _locationTags.value = updated

            removed?.photos?.forEach { photo ->
                MediaStorageHelper.deletePhotoFile(context, photo.fileName)
            }
            removed?.mapSnapshotFileName?.let { MediaStorageHelper.deleteSnapshotFile(context, it) }
        }
    }

    private fun loadTrackingLogsSync(): List<TrackingLog> {
        if (!trackingLogsFile.isFile) return emptyList()
        return try {
            val raw = trackingLogsFile.readText(Charsets.UTF_8)
            json.decodeFromString(trackingListSerializer, raw)
                .sortedByDescending { it.startedAtMs }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun loadLocationTagsSync(): List<LocationTagRecord> {
        if (!locationTagsFile.isFile) return emptyList()
        return try {
            val raw = locationTagsFile.readText(Charsets.UTF_8)
            json.decodeFromString(tagListSerializer, raw)
                .sortedByDescending { it.createdAtMs }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun writeAtomically(target: File, content: String) {
        val temp = File(target.parentFile, "${target.name}.tmp")
        temp.writeText(content, Charsets.UTF_8)
        if (!temp.renameTo(target)) {
            target.writeText(content, Charsets.UTF_8)
            temp.delete()
        }
    }
}
