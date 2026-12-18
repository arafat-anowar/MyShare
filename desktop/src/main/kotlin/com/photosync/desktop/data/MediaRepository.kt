package com.photosync.desktop.data

import com.photosync.desktop.model.MediaItemRecord
import com.photosync.desktop.model.SyncSessionRecord
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import java.nio.file.Files
import java.nio.file.Paths
import java.util.UUID

data class LibraryMediaItem(
    val record: MediaItemRecord,
    val albumName: String? = null,
    val isFavorite: Boolean = false,
    val isPrivate: Boolean = false,
    val latitude: Double? = null,
    val longitude: Double? = null,
) {
    val hasLocation: Boolean
        get() = latitude != null && longitude != null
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

data class CustomAlbumRecord(
    val id: String,
    val name: String,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
    val mediaIds: List<String> = emptyList(),
)

data class TrashedMediaItem(
    val item: LibraryMediaItem,
    val trashedAtMillis: Long,
    val originalPath: String,
)

/**
 * Coordinates Room persistence for backed-up media and sync history on the PC.
 */
class MediaRepository(
    private val database: PhotoSyncDesktopDatabase,
) : AutoCloseable {

    private val mediaDao = database.mediaDao()
    private val sessionDao = database.syncSessionDao()
    private val customAlbumDao = database.customAlbumDao()
    private val smartMediaIndexDao = database.smartMediaIndexDao()

    fun observeMedia(): Flow<List<MediaItemRecord>> =
        mediaDao.observeAll().map { entities -> entities.map { it.toRecord() } }

    fun observeLibraryMedia(): Flow<List<LibraryMediaItem>> =
        mediaDao.observeAll().map { entities ->
            entities.map { entity -> entity.toLibraryItem() }
        }

    fun observeSessions(): Flow<List<SyncSessionRecord>> =
        sessionDao.observeAll().map { entities -> entities.map { it.toRecord() } }

    fun observeCustomAlbums(): Flow<List<CustomAlbumRecord>> = combine(
        customAlbumDao.observeAlbums(),
        customAlbumDao.observeAllLinks(),
    ) { albums, links ->
        mapCustomAlbums(albums, links)
    }

    suspend fun listCustomAlbums(): List<CustomAlbumRecord> =
        mapCustomAlbums(customAlbumDao.listAlbums(), customAlbumDao.listAllLinks())

    suspend fun createCustomAlbum(
        name: String,
        initialMediaIds: List<String> = emptyList(),
    ): CustomAlbumRecord {
        val cleanName = name.trim()
        require(cleanName.isNotEmpty()) { "Album name cannot be blank" }
        val now = System.currentTimeMillis()
        val albumId = UUID.randomUUID().toString()
        val entity = CustomAlbumEntity(
            id = albumId,
            name = cleanName,
            createdAtMillis = now,
            updatedAtMillis = now,
        )
        customAlbumDao.upsertAlbum(entity)
        val cleanIds = initialMediaIds.distinct()
        if (cleanIds.isNotEmpty()) {
            addItemsToCustomAlbum(albumId, cleanIds)
        }
        return CustomAlbumRecord(
            id = albumId,
            name = cleanName,
            createdAtMillis = now,
            updatedAtMillis = now,
            mediaIds = cleanIds,
        )
    }

    suspend fun renameCustomAlbum(albumId: String, newName: String): Boolean {
        val cleanName = newName.trim()
        if (cleanName.isEmpty()) return false
        return customAlbumDao.renameAlbum(albumId, cleanName, System.currentTimeMillis()) > 0
    }

    suspend fun deleteCustomAlbum(albumId: String) {
        customAlbumDao.deleteAlbum(albumId)
    }

    suspend fun addItemsToCustomAlbum(albumId: String, mediaIds: List<String>) {
        val cleanIds = mediaIds.distinct()
        if (cleanIds.isEmpty()) return
        val now = System.currentTimeMillis()
        customAlbumDao.addItems(
            cleanIds.map { mediaId ->
                CustomAlbumItemEntity(
                    albumId = albumId,
                    mediaId = mediaId,
                    addedAtMillis = now,
                )
            },
        )
    }

    suspend fun removeItemsFromCustomAlbum(albumId: String, mediaIds: List<String>) {
        val cleanIds = mediaIds.distinct()
        if (cleanIds.isEmpty()) return
        for (chunk in cleanIds.chunked(500)) {
            customAlbumDao.removeItems(albumId, chunk)
        }
    }

    private fun mapCustomAlbums(
        albums: List<CustomAlbumEntity>,
        links: List<CustomAlbumItemEntity>,
    ): List<CustomAlbumRecord> {
        val linksByAlbum = links.groupBy { it.albumId }
        return albums.map { album ->
            CustomAlbumRecord(
                id = album.id,
                name = album.name,
                createdAtMillis = album.createdAtMillis,
                updatedAtMillis = album.updatedAtMillis,
                mediaIds = linksByAlbum[album.id].orEmpty().map { it.mediaId },
            )
        }
    }

    suspend fun saveMedia(
        record: MediaItemRecord,
        albumName: String? = null,
        latitude: Double? = null,
        longitude: Double? = null,
    ) {
        val existing = mediaDao.findById(record.id)
        mediaDao.upsert(
            record.toEntity(
                albumName = albumName,
                isFavorite = existing?.isFavorite == true,
                isPrivate = existing?.isPrivate == true,
                latitude = latitude ?: existing?.latitude,
                longitude = longitude ?: existing?.longitude,
            ),
        )
    }

    fun observePrivateMedia(): Flow<List<LibraryMediaItem>> =
        mediaDao.observePrivate().map { entities -> entities.map { it.toLibraryItem() } }

    suspend fun listPrivateMedia(): List<LibraryMediaItem> =
        mediaDao.listPrivate().map { it.toLibraryItem() }

    suspend fun setPrivateBatch(ids: List<String>, isPrivate: Boolean) {
        if (ids.isEmpty()) return
        for (chunk in ids.distinct().chunked(500)) {
            mediaDao.setPrivateBatch(chunk, isPrivate)
        }
    }

    fun observeTrashedMedia(): Flow<List<TrashedMediaItem>> =
        mediaDao.observeTrashed().map { entities -> entities.map { it.toTrashedItem() } }

    suspend fun listTrashedMedia(): List<TrashedMediaItem> =
        mediaDao.listTrashed().map { it.toTrashedItem() }

    suspend fun listExpiredTrash(cutoffMillis: Long): List<TrashedMediaItem> =
        mediaDao.listExpiredTrash(cutoffMillis).map { it.toTrashedItem() }

    suspend fun findTrashedOrActiveByIds(ids: List<String>): List<MediaEntity> {
        if (ids.isEmpty()) return emptyList()
        return ids.distinct().chunked(500).flatMap { mediaDao.findByIds(it) }
    }

    suspend fun markTrashed(id: String, trashedAtMillis: Long, originalPath: String, stagedPath: String) {
        mediaDao.markTrashed(id, trashedAtMillis, originalPath, stagedPath)
    }

    suspend fun restoreFromTrash(id: String, restoredPath: String) {
        mediaDao.restoreFromTrash(id, restoredPath)
    }

    suspend fun deleteByIds(ids: List<String>) {
        if (ids.isEmpty()) return
        for (chunk in ids.distinct().chunked(500)) {
            mediaDao.deleteByIds(chunk)
        }
    }

    private fun MediaEntity.toTrashedItem(): TrashedMediaItem = TrashedMediaItem(
        item = toLibraryItem(),
        trashedAtMillis = trashedAtMillis ?: createdAtMillis,
        originalPath = trashOriginalPath ?: storedFilePath,
    )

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
        isPrivate = isPrivate,
        latitude = latitude,
        longitude = longitude,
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

    suspend fun findActiveMediaById(id: String): MediaItemRecord? =
        mediaDao.findActiveById(id)?.toRecord()

    suspend fun saveSyncSession(session: SyncSessionRecord) {
        sessionDao.upsert(session.toEntity())
    }

    suspend fun listSyncSessions(): List<SyncSessionRecord> =
        sessionDao.listAll().map { it.toRecord() }

    fun observeSmartIndex(): Flow<List<SmartMediaIndexRecord>> =
        smartMediaIndexDao.observeAll().map { entries -> entries.map { it.toRecord() } }

    suspend fun listSmartIndex(): List<SmartMediaIndexRecord> =
        smartMediaIndexDao.listAll().map { it.toRecord() }

    suspend fun findSmartIndex(mediaId: String): SmartMediaIndexRecord? =
        smartMediaIndexDao.findByMediaId(mediaId)?.toRecord()

    suspend fun upsertSmartIndex(record: SmartMediaIndexRecord) {
        smartMediaIndexDao.upsert(record.toEntity())
    }

    suspend fun deleteSmartIndex(mediaId: String) {
        smartMediaIndexDao.deleteByMediaId(mediaId)
    }

    override fun close() {
        database.close()
    }
}
