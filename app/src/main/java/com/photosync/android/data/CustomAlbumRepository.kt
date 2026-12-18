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

data class AlbumGroupSummary(
    val groupId: Long,
    val name: String,
    val memberKeys: Set<String>,
    val parentGroupId: Long? = null,
) {
    val albumCount: Int get() = memberKeys.size
}

/**
 * Coordinates user-created virtual albums and album groups stored in Room
 * without modifying on-device MediaStore folders.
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

    fun observeAlbumGroups(): Flow<List<AlbumGroupSummary>> = combine(
        customAlbumDao.observeGroups(),
        customAlbumDao.observeAllGroupMembers(),
    ) { groups, members ->
        val membersByGroup = members.groupBy { it.groupId }
        groups.map { group ->
            AlbumGroupSummary(
                groupId = group.id,
                name = group.name,
                memberKeys = membersByGroup[group.id].orEmpty().map { it.memberKey }.toSet(),
                parentGroupId = group.parentGroupId,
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

    suspend fun createGroup(
        rawName: String,
        initialMemberKeys: Set<String> = emptySet(),
        parentGroupId: Long? = null,
    ): Long {
        val cleanName = rawName.trim()
        require(cleanName.isNotEmpty()) { "Group name cannot be blank." }
        val now = clockMillis()
        val groupId = customAlbumDao.insertGroup(
            AlbumGroupEntity(
                name = cleanName,
                parentGroupId = parentGroupId,
                createdAtMillis = now,
                updatedAtMillis = now,
            ),
        )
        if (initialMemberKeys.isNotEmpty()) {
            addMembersToGroup(groupId, initialMemberKeys)
        }
        return groupId
    }

    /**
     * Creates a nested sub-group inside [parentGroupId], migrating any [memberKeys]
     * away from [parentGroupId] so albums live cleanly inside the new sub-group.
     */
    suspend fun createSubGroup(
        parentGroupId: Long,
        rawName: String,
        memberKeys: Set<String> = emptySet(),
    ): Long {
        val subGroupId = createGroup(
            rawName = rawName,
            initialMemberKeys = memberKeys,
            parentGroupId = parentGroupId,
        )
        if (memberKeys.isNotEmpty()) {
            customAlbumDao.removeMembersFromGroup(parentGroupId, memberKeys.toList())
        }
        return subGroupId
    }

    suspend fun renameGroup(groupId: Long, rawName: String) {
        val cleanName = rawName.trim()
        require(cleanName.isNotEmpty()) { "Group name cannot be blank." }
        customAlbumDao.renameGroup(groupId, cleanName, clockMillis())
    }

    suspend fun deleteGroup(groupId: Long) {
        val target = customAlbumDao.getGroupById(groupId)
        customAlbumDao.reparentChildGroups(
            oldParentGroupId = groupId,
            newParentGroupId = target?.parentGroupId,
            updatedAtMillis = clockMillis(),
        )
        customAlbumDao.deleteGroup(groupId)
    }

    suspend fun addMembersToGroup(groupId: Long, memberKeys: Set<String>) {
        if (memberKeys.isEmpty()) return
        val now = clockMillis()
        customAlbumDao.addMembersToGroup(
            memberKeys.map { key ->
                AlbumGroupMemberEntity(
                    groupId = groupId,
                    memberKey = key,
                    addedAtMillis = now,
                )
            },
        )
    }

    suspend fun removeMembersFromGroup(groupId: Long, memberKeys: Set<String>) {
        if (memberKeys.isEmpty()) return
        customAlbumDao.removeMembersFromGroup(groupId, memberKeys.toList())
    }

    /**
     * Nests [groupId] inside [newParentGroupId] (or promotes to root when `null`),
     * guarding against self-nesting and circular ancestor loops.
     */
    suspend fun moveGroupToParent(groupId: Long, newParentGroupId: Long?): Boolean {
        if (groupId == newParentGroupId) return false
        var cursor = newParentGroupId
        val visited = HashSet<Long>()
        while (cursor != null) {
            if (cursor == groupId || !visited.add(cursor)) return false
            cursor = customAlbumDao.getGroupById(cursor)?.parentGroupId
        }
        customAlbumDao.updateGroupParent(groupId, newParentGroupId, clockMillis())
        return true
    }

    /**
     * Moves [memberKey] from [fromGroupId] into [toGroupId].
     */
    suspend fun moveMemberBetweenGroups(fromGroupId: Long, toGroupId: Long, memberKey: String) {
        if (fromGroupId == toGroupId) return
        addMembersToGroup(toGroupId, setOf(memberKey))
        removeMembersFromGroup(fromGroupId, setOf(memberKey))
    }

    companion object {
        fun deviceMemberKey(albumName: String): String = "device:$albumName"
        fun customMemberKey(albumId: Long): String = "custom:$albumId"
    }
}
