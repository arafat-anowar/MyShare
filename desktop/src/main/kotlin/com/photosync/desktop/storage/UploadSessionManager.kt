package com.photosync.desktop.storage

import com.photosync.desktop.data.MediaRepository
import com.photosync.desktop.model.MediaItemRecord
import com.photosync.desktop.model.SyncSessionRecord
import com.photosync.desktop.model.SyncSessionStatus
import com.photosync.shared.protocol.ProtocolConstants
import com.photosync.shared.protocol.UploadCompleteResponse
import com.photosync.shared.protocol.UploadInitRequest
import com.photosync.shared.protocol.UploadInitResponse
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import java.nio.file.StandardCopyOption
import java.nio.file.StandardOpenOption
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

@Serializable
data class PersistedUploadMeta(
    val uploadId: String,
    val deviceId: String,
    val init: UploadInitRequest,
    val createdAtMillis: Long,
)

data class ActiveUploadSession(
    val uploadId: String,
    val deviceId: String,
    val init: UploadInitRequest,
    val tempFile: Path,
    val metaFile: Path,
    val createdAtMillis: Long,
    @Volatile var bytesReceived: Long = 0L,
)

data class LiveUploadProgress(
    val activeCount: Int = 0,
    val bytesReceived: Long = 0L,
    val totalBytes: Long = 0L,
) {
    val visible: Boolean get() = activeCount > 0 && totalBytes > 0L
    val fraction: Float
        get() = if (totalBytes <= 0L) 0f else (bytesReceived.toDouble() / totalBytes.toDouble()).toFloat().coerceIn(0f, 1f)
}

sealed class UploadOutcomeEvent {
    data class Finished(val fileName: String, val relativePath: String) : UploadOutcomeEvent()
    data class Failed(val fileName: String, val reason: String) : UploadOutcomeEvent()
}

class InsufficientDiskSpaceException(message: String) : IllegalStateException(message)

sealed class ChunkWriteResult {
    data class Success(val bytesReceived: Long) : ChunkWriteResult()
    data object NotFound : ChunkWriteResult()
    data class OffsetConflict(val requestedOffset: Long, val currentSize: Long) : ChunkWriteResult()
    data class SizeExceeded(val expectedMax: Long, val attemptedTotal: Long) : ChunkWriteResult()
}

sealed class UploadCompleteResult {
    data class Success(val response: UploadCompleteResponse) : UploadCompleteResult()
    data object NotFound : UploadCompleteResult()
    data class HashMismatch(val reason: String) : UploadCompleteResult()
}

fun interface UploadDestinationMover {
    /**
     * Moves verified [tempFile] into [backupRoot] and returns `(targetPath, relativePath, effectiveTakenAtMillis)`.
     */
    fun finalizeToLibrary(
        tempFile: Path,
        backupRoot: Path,
        init: UploadInitRequest,
    ): Triple<Path, String, Long?>
}

object DefaultDestinationMover : UploadDestinationMover {
    override fun finalizeToLibrary(
        tempFile: Path,
        backupRoot: Path,
        init: UploadInitRequest,
    ): Triple<Path, String, Long?> {
        val safeName = init.fileName
            .substringAfterLast('/')
            .substringAfterLast('\\')
            .trim()
            .ifBlank { "upload_${System.currentTimeMillis()}" }
        Files.createDirectories(backupRoot)
        val target = backupRoot.resolve(safeName)
        Files.move(tempFile, target, StandardCopyOption.ATOMIC_MOVE)
        return Triple(target, safeName, init.takenAtMillis)
    }
}

object BackupFolderDefaults {
    fun defaultBackupRoot(): Path =
        Paths.get(System.getProperty("user.home"), "Pictures", "PhotoSync")
}

/**
 * Manages temporary staged upload sessions and resumable checkpoints on disk.
 */
class UploadSessionManager(
    private val backupRootProvider: () -> Path = { BackupFolderDefaults.defaultBackupRoot() },
    private val mediaRepository: MediaRepository? = null,
    private val destinationMover: UploadDestinationMover = YearMonthDestinationMover(),
    private val thumbnailGenerator: ThumbnailGenerator = ThumbnailGenerator(),
    private val usableSpaceProvider: (Path) -> Long = { StorageUsageMonitor.usableBytesAt(it) },
    private val uploadReserveBytes: Long = StorageUsageMonitor.DEFAULT_UPLOAD_RESERVE_BYTES,
    private val deviceNameResolver: (String) -> String = { it },
    private val clockMillis: () -> Long = { System.currentTimeMillis() },
) {
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true }
    private val sessions = ConcurrentHashMap<String, ActiveUploadSession>()
    private val deviceSyncBatches = ConcurrentHashMap<String, SyncSessionRecord>()
    private val _liveProgress = MutableStateFlow(LiveUploadProgress())
    val liveProgress: StateFlow<LiveUploadProgress> = _liveProgress.asStateFlow()
    private val _events = MutableSharedFlow<UploadOutcomeEvent>(extraBufferCapacity = 32)
    val events: SharedFlow<UploadOutcomeEvent> = _events.asSharedFlow()

    init {
        restorePersistedSessions()
    }

    fun tempDir(): Path = backupRootProvider().resolve(TEMP_DIR_NAME)

    suspend fun initUpload(deviceId: String, request: UploadInitRequest): UploadInitResponse {
        val normalizedHash = FileHashing.normalizeHex(request.sha256)
            ?: throw IllegalArgumentException("Invalid SHA-256 hash")
        require(request.fileName.isNotBlank()) { "File name cannot be blank" }
        require(request.fileSize >= 0L) { "File size cannot be negative" }

        val existing = mediaRepository?.findExistingBySha256(normalizedHash)
        if (existing != null) {
            return UploadInitResponse(
                uploadId = existing.id,
                chunkSizeBytes = ProtocolConstants.CHUNK_SIZE_BYTES,
                uploadedBytes = request.fileSize,
                alreadyExists = true,
            )
        }

        val normalizedRequest = request.copy(sha256 = normalizedHash)
        val partial = sessions.values.firstOrNull {
            it.init.sha256.equals(normalizedHash, ignoreCase = true)
        }
        if (partial != null && Files.isRegularFile(partial.tempFile)) {
            val currentSize = Files.size(partial.tempFile)
            if (currentSize <= normalizedRequest.fileSize) {
                partial.bytesReceived = currentSize
                publishProgress()
                return UploadInitResponse(
                    uploadId = partial.uploadId,
                    chunkSizeBytes = ProtocolConstants.CHUNK_SIZE_BYTES,
                    uploadedBytes = currentSize,
                    alreadyExists = false,
                )
            }
            // Corrupt oversize partial; discard and start clean
            removeSession(partial.uploadId, deleteTempFile = true)
        }

        val stagingDir = tempDir()
        val backupRoot = backupRootProvider()
        val usableBytes = usableSpaceProvider(backupRoot)
        if (!StorageUsageMonitor.hasSpaceForUpload(usableBytes, normalizedRequest.fileSize, uploadReserveBytes)) {
            recordSyncFailure(deviceId)
            _events.tryEmit(UploadOutcomeEvent.Failed(normalizedRequest.fileName, "Backup drive is full"))
            throw InsufficientDiskSpaceException("Backup drive is almost full. Free up space or change folder.")
        }
        Files.createDirectories(stagingDir)

        ensureActiveSyncBatch(deviceId)

        val uploadId = UUID.randomUUID().toString()
        val tempFile = stagingDir.resolve("$uploadId.part")
        val metaFile = stagingDir.resolve("$uploadId.meta.json")
        val now = clockMillis()

        Files.createFile(tempFile)
        val meta = PersistedUploadMeta(
            uploadId = uploadId,
            deviceId = deviceId,
            init = normalizedRequest,
            createdAtMillis = now,
        )
        Files.writeString(metaFile, json.encodeToString(meta))

        val session = ActiveUploadSession(
            uploadId = uploadId,
            deviceId = deviceId,
            init = normalizedRequest,
            tempFile = tempFile,
            metaFile = metaFile,
            createdAtMillis = now,
            bytesReceived = 0L,
        )
        sessions[uploadId] = session
        publishProgress()

        return UploadInitResponse(
            uploadId = uploadId,
            chunkSizeBytes = ProtocolConstants.CHUNK_SIZE_BYTES,
            uploadedBytes = 0L,
            alreadyExists = false,
        )
    }

    fun getSession(uploadId: String): ActiveUploadSession? = sessions[uploadId]

    fun appendChunk(uploadId: String, offset: Long?, bytes: ByteArray): ChunkWriteResult {
        val session = sessions[uploadId] ?: return ChunkWriteResult.NotFound
        return synchronized(session) {
            val currentSize = if (Files.isRegularFile(session.tempFile)) Files.size(session.tempFile) else 0L
            val effectiveOffset = offset ?: currentSize
            if (effectiveOffset < 0L || effectiveOffset > currentSize) {
                return@synchronized ChunkWriteResult.OffsetConflict(effectiveOffset, currentSize)
            }
            val attemptedEnd = effectiveOffset + bytes.size.toLong()
            if (attemptedEnd > session.init.fileSize) {
                return@synchronized ChunkWriteResult.SizeExceeded(session.init.fileSize, attemptedEnd)
            }

            val overlap = (currentSize - effectiveOffset).toInt()
            if (bytes.size > overlap) {
                FileChannel.open(
                    session.tempFile,
                    StandardOpenOption.CREATE,
                    StandardOpenOption.WRITE,
                    StandardOpenOption.APPEND,
                ).use { channel ->
                    val slice = ByteBuffer.wrap(bytes, overlap, bytes.size - overlap)
                    while (slice.hasRemaining()) {
                        channel.write(slice)
                    }
                }
            }
            val updatedSize = Files.size(session.tempFile)
            updateSessionProgress(session, updatedSize)
            ChunkWriteResult.Success(updatedSize)
        }
    }

    suspend fun completeUpload(uploadId: String, requestedSha256: String): UploadCompleteResult {
        val session = sessions[uploadId] ?: return UploadCompleteResult.NotFound
        val expectedHex = FileHashing.normalizeHex(requestedSha256)
        if (expectedHex == null || !expectedHex.equals(session.init.sha256, ignoreCase = true)) {
            removeSession(uploadId, deleteTempFile = true)
            recordSyncFailure(session.deviceId)
            _events.tryEmit(UploadOutcomeEvent.Failed(session.init.fileName, "Declared SHA-256 mismatch"))
            return UploadCompleteResult.HashMismatch("Declared SHA-256 does not match upload session")
        }

        if (!Files.isRegularFile(session.tempFile)) {
            removeSession(uploadId, deleteTempFile = true)
            recordSyncFailure(session.deviceId)
            _events.tryEmit(UploadOutcomeEvent.Failed(session.init.fileName, "Staged upload file missing"))
            return UploadCompleteResult.HashMismatch("Staged upload file missing")
        }

        val actualSize = Files.size(session.tempFile)
        if (actualSize != session.init.fileSize) {
            removeSession(uploadId, deleteTempFile = true)
            recordSyncFailure(session.deviceId)
            _events.tryEmit(UploadOutcomeEvent.Failed(session.init.fileName, "Uploaded size mismatch"))
            return UploadCompleteResult.HashMismatch(
                "Uploaded size $actualSize does not match expected ${session.init.fileSize}",
            )
        }

        val actualHash = FileHashing.sha256(session.tempFile)
        if (!actualHash.equals(expectedHex, ignoreCase = true)) {
            removeSession(uploadId, deleteTempFile = true)
            recordSyncFailure(session.deviceId)
            _events.tryEmit(UploadOutcomeEvent.Failed(session.init.fileName, "SHA-256 mismatch after upload"))
            return UploadCompleteResult.HashMismatch("SHA-256 mismatch after upload")
        }

        val backupRoot = backupRootProvider()
        val (targetPath, relativePath, effectiveTakenAt) = synchronized(session) {
            destinationMover.finalizeToLibrary(session.tempFile, backupRoot, session.init)
        }

        val mediaId = UUID.randomUUID().toString()
        val now = clockMillis()
        val record = MediaItemRecord(
            id = mediaId,
            fileName = targetPath.fileName.toString(),
            relativePath = relativePath,
            mimeType = session.init.mimeType,
            sizeBytes = actualSize,
            sha256 = actualHash,
            takenAtMillis = effectiveTakenAt,
            modifiedAtMillis = session.init.modifiedAtMillis,
            deviceId = session.deviceId,
            storedFilePath = targetPath.toAbsolutePath().toString(),
            createdAtMillis = now,
        )
        val gps = if (session.init.mimeType.startsWith("image/", ignoreCase = true)) {
            MediaMetadataPreserver.extractExifLocation(targetPath)
        } else {
            null
        }
        mediaRepository?.saveMedia(
            record = record,
            albumName = session.init.albumName,
            latitude = gps?.latitude,
            longitude = gps?.longitude,
        )
        thumbnailGenerator.getOrCreateThumbnail(
            mediaId = mediaId,
            sourcePath = targetPath,
            mimeType = session.init.mimeType,
        )
        removeSession(uploadId, deleteTempFile = false)
        recordSyncSuccess(session.deviceId, actualSize)
        _events.tryEmit(UploadOutcomeEvent.Finished(record.fileName, relativePath))

        return UploadCompleteResult.Success(
            UploadCompleteResponse(
                mediaId = mediaId,
                storedRelativePath = relativePath,
                sha256 = actualHash,
            ),
        )
    }

    fun removeSession(uploadId: String, deleteTempFile: Boolean): ActiveUploadSession? {
        val removed = sessions.remove(uploadId)
        if (removed != null) {
            runCatching { Files.deleteIfExists(removed.metaFile) }
            if (deleteTempFile) {
                runCatching { Files.deleteIfExists(removed.tempFile) }
            }
            publishProgress()
        }
        return removed
    }

    fun cancelSessionsForDevice(deviceId: String): Int {
        val matchingIds = sessions.values
            .filter { it.deviceId == deviceId }
            .map { it.uploadId }
        matchingIds.forEach { removeSession(it, deleteTempFile = true) }
        return matchingIds.size
    }

    fun updateSessionProgress(session: ActiveUploadSession, bytesReceived: Long) {
        session.bytesReceived = bytesReceived
        publishProgress()
    }

    private suspend fun ensureActiveSyncBatch(deviceId: String): SyncSessionRecord {
        val now = clockMillis()
        val existing = deviceSyncBatches[deviceId]
        val batch = if (existing != null && (now - (existing.finishedAtMillis ?: existing.startedAtMillis)) <= SYNC_BATCH_WINDOW_MILLIS) {
            existing.copy(status = SyncSessionStatus.RUNNING, finishedAtMillis = now)
        } else {
            SyncSessionRecord(
                id = UUID.randomUUID().toString(),
                deviceId = deviceId,
                deviceName = deviceNameResolver(deviceId),
                startedAtMillis = now,
                finishedAtMillis = now,
                fileCount = 0,
                totalBytes = 0L,
                status = SyncSessionStatus.RUNNING,
            )
        }
        deviceSyncBatches[deviceId] = batch
        mediaRepository?.saveSyncSession(batch)
        return batch
    }

    private suspend fun recordSyncSuccess(deviceId: String, fileBytes: Long) {
        val now = clockMillis()
        val current = deviceSyncBatches[deviceId] ?: ensureActiveSyncBatch(deviceId)
        val hasMoreActive = sessions.values.any { it.deviceId == deviceId }
        val updated = current.copy(
            deviceName = deviceNameResolver(deviceId),
            finishedAtMillis = now,
            fileCount = current.fileCount + 1,
            totalBytes = current.totalBytes + fileBytes,
            status = if (hasMoreActive) SyncSessionStatus.RUNNING else SyncSessionStatus.COMPLETED,
        )
        deviceSyncBatches[deviceId] = updated
        mediaRepository?.saveSyncSession(updated)
    }

    private suspend fun recordSyncFailure(deviceId: String) {
        val now = clockMillis()
        val current = deviceSyncBatches[deviceId] ?: ensureActiveSyncBatch(deviceId)
        val updated = current.copy(
            deviceName = deviceNameResolver(deviceId),
            finishedAtMillis = now,
            status = SyncSessionStatus.FAILED,
        )
        deviceSyncBatches[deviceId] = updated
        mediaRepository?.saveSyncSession(updated)
    }

    private fun publishProgress() {
        val active = sessions.values.toList()
        _liveProgress.value = LiveUploadProgress(
            activeCount = active.size,
            bytesReceived = active.sumOf { it.bytesReceived },
            totalBytes = active.sumOf { it.init.fileSize },
        )
    }

    private fun restorePersistedSessions() {
        val stagingDir = tempDir()
        if (!Files.isDirectory(stagingDir)) return
        runCatching {
            Files.list(stagingDir).use { stream ->
                stream.filter { it.fileName.toString().endsWith(".meta.json") }
                    .forEach { metaFile ->
                        runCatching {
                            val meta = json.decodeFromString<PersistedUploadMeta>(Files.readString(metaFile))
                            val partFile = stagingDir.resolve("${meta.uploadId}.part")
                            if (Files.isRegularFile(partFile)) {
                                val size = Files.size(partFile)
                                sessions[meta.uploadId] = ActiveUploadSession(
                                    uploadId = meta.uploadId,
                                    deviceId = meta.deviceId,
                                    init = meta.init,
                                    tempFile = partFile,
                                    metaFile = metaFile,
                                    createdAtMillis = meta.createdAtMillis,
                                    bytesReceived = size,
                                )
                            } else {
                                Files.deleteIfExists(metaFile)
                            }
                        }
                    }
            }
        }
        publishProgress()
    }

    companion object {
        const val TEMP_DIR_NAME = ".photosync_tmp"
        const val SYNC_BATCH_WINDOW_MILLIS = 60_000L
    }
}
