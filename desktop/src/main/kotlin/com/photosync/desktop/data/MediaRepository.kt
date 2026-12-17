package com.photosync.desktop.data

import com.photosync.desktop.model.MediaItemRecord
import com.photosync.desktop.model.SyncSessionRecord
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.nio.file.Files
import java.nio.file.Paths

data class LibraryMediaItem(
    val record: MediaItemRecord,
    val albumName: String? = null,
    val isFavorite: Boolean = false,
) {
    val isVideo: Boolean
        get() = record.mimeType.startsWith("video/", ignoreCase = true)

    val effectiveTimestampMillis: Long
        get() = record.takenAtMillis ?: record.modifiedAtMillis

    fun resolvedAlbumName(fallback: String = DEFAULT_ALBUM_NAME): String =
        albumName?.trim()?.takeIf { it.isNotEmpty() } ?: fallback

    companion object {
        const val DEFAULT_ALBUM_NAME = "Other"
    }
}

/**
 * Coordinates Room persistence for backed-up media and sync history on the PC.
 */
class MediaRepository(
    private val database: PhotoSyncDesktopDatabase,
) : AutoCloseable {

    private val mediaDao = database.mediaDao()
    private val sessionDao = database.syncSessionDao()

    fun observeMedia(): Flow<List<MediaItemRecord>> =
        mediaDao.observeAll().map { entities -> entities.map { it.toRecord() } }

    fun observeLibraryMedia(): Flow<List<LibraryMediaItem>> =
        mediaDao.observeAll().map { entities ->
            entities.map { entity -> entity.toLibraryItem() }
        }

    fun observeSessions(): Flow<List<SyncSessionRecord>> =
        sessionDao.observeAll().map { entities -> entities.map { it.toRecord() } }

    suspend fun saveMedia(record: MediaItemRecord, albumName: String? = null) {
        val existingFavorite = mediaDao.findById(record.id)?.isFavorite == true
        mediaDao.upsert(record.toEntity(albumName = albumName, isFavorite = existingFavorite))
    }

    suspend fun setFavorite(id: String, favorite: Boolean) {
        mediaDao.setFavorite(id, favorite)
    }

    suspend fun setFavoriteBatch(ids: List<String>, favorite: Boolean) {
        if (ids.isEmpty()) return
        for (chunk in ids.distinct().chunked(500)) {
            mediaDao.setFavoriteBatch(chunk, favorite)
        }
    }

    suspend fun listLibraryMedia(): List<LibraryMediaItem> =
        mediaDao.listAll().map { it.toLibraryItem() }

    private fun MediaEntity.toLibraryItem(): LibraryMediaItem = LibraryMediaItem(
        record = toRecord(),
        albumName = albumName,
        isFavorite = isFavorite,
    )

    suspend fun findExistingBySha256(sha256: String): MediaItemRecord? {
        val normalized = sha256.trim().lowercase()
        val found = mediaDao.findBySha256(normalized) ?: return null
        val path = Paths.get(found.storedFilePath)
        return if (Files.isRegularFile(path)) found.toRecord() else null
    }

    /**
     * Returns hashes from [hashes] that are not yet backed up on disk.
     * Preserves caller casing and order.
     */
    suspend fun findMissingHashes(hashes: List<String>): List<String> {
        if (hashes.isEmpty()) return emptyList()
        val normalized = hashes.map { it.trim().lowercase() }.distinct()
        val existingOnDisk = mutableSetOf<String>()
        for (chunk in normalized.chunked(500)) {
            val found = mediaDao.findBySha256In(chunk)
            for (entity in found) {
                if (Files.isRegularFile(Paths.get(entity.storedFilePath))) {
                    existingOnDisk.add(entity.sha256.lowercase())
                }
            }
        }
        return hashes.filter { candidate -> candidate.trim().lowercase() !in existingOnDisk }
    }

    suspend fun listAllMedia(): List<MediaItemRecord> =
        mediaDao.listAll().map { it.toRecord() }

    suspend fun findMediaById(id: String): MediaItemRecord? =
        mediaDao.findById(id)?.toRecord()

    suspend fun saveSyncSession(session: SyncSessionRecord) {
        sessionDao.upsert(session.toEntity())
    }

    suspend fun listSyncSessions(): List<SyncSessionRecord> =
        sessionDao.listAll().map { it.toRecord() }

    override fun close() {
        database.close()
    }
}
