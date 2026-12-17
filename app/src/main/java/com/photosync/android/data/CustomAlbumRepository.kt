package com.photosync.android.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

data class CustomAlbumSummary(
    val albumId: Long,
    val name: String,
    val coverUri: String?,
    val mediaIds: Set<Long>,
    val itemCount: Int,
)

/**
 * Coordinates user-created virtual albums stored in Room without modifying on-device folders.
 */
class CustomAlbumRepository(
    private val customAlbumDao: CustomAlbumDao,
    private val clockMillis: () -> Long = { System.currentTimeMillis() },
) {
    fun observeCustomAlbumSummaries(
        mediaFlow: Flow<List<SyncMediaEntity>>,
    ): Flow<List<CustomAlbumSummary>> = combine(
        customAlbumDao.observeAlbums(),
        customAlbumDao.observeAllMemberships(),
        mediaFlow,
    ) { albums, memberships, allMedia ->
        val mediaById = allMedia.associateBy { it.mediaStoreId }
        val membershipsByAlbum = memberships.groupBy { it.albumId }
        albums.map { album ->
            val refs = membershipsByAlbum[album.id].orEmpty()
            val validMedia = refs.mapNotNull { mediaById[it.mediaStoreId] }
            CustomAlbumSummary(
                albumId = album.id,
                name = album.name,
                coverUri = validMedia.firstOrNull()?.contentUri,
                mediaIds = validMedia.map { it.mediaStoreId }.toSet(),
                itemCount = validMedia.size,
            )
        }
    }

    suspend fun createAlbum(
        rawName: String,
        initialMediaIds: Set<Long> = emptySet(),
    ): Long {
        val cleanName = rawName.trim()
        require(cleanName.isNotEmpty()) { "Album name cannot be blank." }
        val now = clockMillis()
        val id = customAlbumDao.insertAlbum(
            CustomAlbumEntity(
                name = cleanName,
                createdAtMillis = now,
                updatedAtMillis = now,
            ),
        )
        if (initialMediaIds.isNotEmpty()) {
            addItems(id, initialMediaIds)
        }
        return id
    }

    suspend fun renameAlbum(albumId: Long, rawName: String) {
        val cleanName = rawName.trim()
        require(cleanName.isNotEmpty()) { "Album name cannot be blank." }
        customAlbumDao.renameAlbum(albumId, cleanName, clockMillis())
    }

    suspend fun deleteAlbum(albumId: Long) {
        customAlbumDao.deleteAlbum(albumId)
    }

    suspend fun addItems(albumId: Long, mediaIds: Set<Long>) {
        if (mediaIds.isEmpty()) return
        val now = clockMillis()
        val refs = mediaIds.map { mediaId ->
            CustomAlbumMediaCrossRef(
                albumId = albumId,
                mediaStoreId = mediaId,
                addedAtMillis = now,
            )
        }
        customAlbumDao.addMediaToAlbum(refs)
    }

    suspend fun removeItem(albumId: Long, mediaId: Long) {
        customAlbumDao.removeMediaFromAlbum(albumId, mediaId)
    }
}
