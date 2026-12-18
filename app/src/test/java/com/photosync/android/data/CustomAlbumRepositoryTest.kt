package com.photosync.android.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

internal class FakeCustomAlbumDao : CustomAlbumDao {
    private var nextId = 1L
    private var nextGroupId = 1L
    private val albums = linkedMapOf<Long, CustomAlbumEntity>()
    private val refs = mutableListOf<CustomAlbumMediaCrossRef>()
    private val groups = linkedMapOf<Long, AlbumGroupEntity>()
    private val groupMembers = mutableListOf<AlbumGroupMemberEntity>()
    private val albumsFlow = MutableStateFlow<List<CustomAlbumEntity>>(emptyList())
    private val refsFlow = MutableStateFlow<List<CustomAlbumMediaCrossRef>>(emptyList())
    private val groupsFlow = MutableStateFlow<List<AlbumGroupEntity>>(emptyList())
    private val groupMembersFlow = MutableStateFlow<List<AlbumGroupMemberEntity>>(emptyList())

    override fun observeAlbums(): Flow<List<CustomAlbumEntity>> = albumsFlow

    override fun observeAllMemberships(): Flow<List<CustomAlbumMediaCrossRef>> = refsFlow

    override suspend fun insertAlbum(album: CustomAlbumEntity): Long {
        val id = if (album.id == 0L) nextId++ else album.id
        albums[id] = album.copy(id = id)
        publish()
        return id
    }

    override suspend fun renameAlbum(albumId: Long, newName: String, updatedAtMillis: Long) {
        albums[albumId]?.let { existing ->
            albums[albumId] = existing.copy(name = newName, updatedAtMillis = updatedAtMillis)
            publish()
        }
    }

    override suspend fun deleteAlbum(albumId: Long) {
        albums.remove(albumId)
        refs.removeAll { it.albumId == albumId }
        publish()
    }

    override suspend fun addMediaToAlbum(refs: List<CustomAlbumMediaCrossRef>) {
        refs.forEach { candidate ->
            val exists = this.refs.any { it.albumId == candidate.albumId && it.mediaStoreId == candidate.mediaStoreId }
            if (!exists) {
                this.refs += candidate
            }
        }
        publish()
    }

    override suspend fun removeMediaFromAlbum(albumId: Long, mediaStoreId: Long) {
        refs.removeAll { it.albumId == albumId && it.mediaStoreId == mediaStoreId }
        publish()
    }

    override fun observeGroups(): Flow<List<AlbumGroupEntity>> = groupsFlow

    override fun observeAllGroupMembers(): Flow<List<AlbumGroupMemberEntity>> = groupMembersFlow

    override suspend fun insertGroup(group: AlbumGroupEntity): Long {
        val id = if (group.id == 0L) nextGroupId++ else group.id
        groups[id] = group.copy(id = id)
        publish()
        return id
    }

    override suspend fun renameGroup(groupId: Long, newName: String, updatedAtMillis: Long) {
        groups[groupId]?.let { existing ->
            groups[groupId] = existing.copy(name = newName, updatedAtMillis = updatedAtMillis)
            publish()
        }
    }

    override suspend fun deleteGroup(groupId: Long) {
        groups.remove(groupId)
        groupMembers.removeAll { it.groupId == groupId }
        publish()
    }

    override suspend fun getGroupById(groupId: Long): AlbumGroupEntity? = groups[groupId]

    override suspend fun reparentChildGroups(
        oldParentGroupId: Long,
        newParentGroupId: Long?,
        updatedAtMillis: Long,
    ) {
        groups.entries.forEach { (id, entity) ->
            if (entity.parentGroupId == oldParentGroupId) {
                groups[id] = entity.copy(
                    parentGroupId = newParentGroupId,
                    updatedAtMillis = updatedAtMillis,
                )
            }
        }
        publish()
    }

    override suspend fun updateGroupParent(
        groupId: Long,
        parentGroupId: Long?,
        updatedAtMillis: Long,
    ) {
        groups[groupId]?.let { existing ->
            groups[groupId] = existing.copy(
                parentGroupId = parentGroupId,
                updatedAtMillis = updatedAtMillis,
            )
            publish()
        }
    }

    override suspend fun addMembersToGroup(members: List<AlbumGroupMemberEntity>) {
        members.forEach { candidate ->
            val exists = groupMembers.any { it.groupId == candidate.groupId && it.memberKey == candidate.memberKey }
            if (!exists) {
                groupMembers += candidate
            }
        }
        publish()
    }

    override suspend fun removeMembersFromGroup(groupId: Long, memberKeys: List<String>) {
        val keysToRemove = memberKeys.toSet()
        groupMembers.removeAll { it.groupId == groupId && it.memberKey in keysToRemove }
        publish()
    }

    private fun publish() {
        albumsFlow.value = albums.values.sortedByDescending { it.updatedAtMillis }
        refsFlow.value = refs.sortedByDescending { it.addedAtMillis }
        groupsFlow.value = groups.values.sortedByDescending { it.updatedAtMillis }
        groupMembersFlow.value = groupMembers.sortedByDescending { it.addedAtMillis }
    }
}

class CustomAlbumRepositoryTest {

    @Test
    fun `creates renames adds removes and deletes custom albums without duplicating items`() = runTest {
        val dao = FakeCustomAlbumDao()
        var now = 1_000L
        val repo = CustomAlbumRepository(dao, clockMillis = { now++ })
        val media = MutableStateFlow(
            listOf(
                sampleMedia(1L, "content://media/1"),
                sampleMedia(2L, "content://media/2"),
                sampleMedia(3L, "content://media/3"),
            ),
        )

        val albumId = repo.createAlbum("  Weekend Trip ", initialMediaIds = setOf(1L, 2L))
        var summaries = repo.observeCustomAlbumSummaries(media).first()
        assertEquals(1, summaries.size)
        assertEquals("Weekend Trip", summaries.first().name)
        assertEquals(2, summaries.first().itemCount)

        // Adding duplicate 2L plus new 3L keeps unique count at 3.
        repo.addItems(albumId, setOf(2L, 3L))
        summaries = repo.observeCustomAlbumSummaries(media).first()
        assertEquals(3, summaries.first().itemCount)

        // Remove 1L and rename album.
        repo.removeItem(albumId, 1L)
        repo.renameAlbum(albumId, "Beach Memories")
        summaries = repo.observeCustomAlbumSummaries(media).first()
        assertEquals("Beach Memories", summaries.first().name)
        assertEquals(setOf(2L, 3L), summaries.first().mediaIds)

        // Deleting custom album cascades memberships only.
        repo.deleteAlbum(albumId)
        summaries = repo.observeCustomAlbumSummaries(media).first()
        assertEquals(0, summaries.size)
        assertEquals(3, media.value.size)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `rejects blank album names`() = runTest {
        val repo = CustomAlbumRepository(FakeCustomAlbumDao())
        repo.createAlbum("   ")
        assertNull(null)
    }

    @Test
    fun `creates renames adds removes and ungroups album groups cleanly`() = runTest {
        val dao = FakeCustomAlbumDao()
        var now = 2_000L
        val repo = CustomAlbumRepository(dao, clockMillis = { now++ })

        val camKey = CustomAlbumRepository.deviceMemberKey("Camera")
        val dlKey = CustomAlbumRepository.deviceMemberKey("Downloads")
        val customKey = CustomAlbumRepository.customMemberKey(7L)

        val groupId = repo.createGroup("  Travel Folders  ", setOf(camKey, dlKey))
        var groups = repo.observeAlbumGroups().first()
        assertEquals(1, groups.size)
        assertEquals("Travel Folders", groups.first().name)
        assertEquals(2, groups.first().albumCount)
        assertEquals(setOf(camKey, dlKey), groups.first().memberKeys)

        // Adding duplicate camKey plus new customKey keeps unique count at 3.
        repo.addMembersToGroup(groupId, setOf(camKey, customKey))
        groups = repo.observeAlbumGroups().first()
        assertEquals(3, groups.first().albumCount)

        // Remove Downloads and rename group.
        repo.removeMembersFromGroup(groupId, setOf(dlKey))
        repo.renameGroup(groupId, "Vacations")
        groups = repo.observeAlbumGroups().first()
        assertEquals("Vacations", groups.first().name)
        assertEquals(setOf(camKey, customKey), groups.first().memberKeys)

        // Deleting group removes group metadata cleanly.
        repo.deleteGroup(groupId)
        groups = repo.observeAlbumGroups().first()
        assertEquals(0, groups.size)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `rejects blank album group names`() = runTest {
        val repo = CustomAlbumRepository(FakeCustomAlbumDao())
        repo.createGroup("   ")
        assertNull(null)
    }

    @Test
    fun `creates nested sub-groups moves parent albums and reparents safely on ungroup`() = runTest {
        val dao = FakeCustomAlbumDao()
        var now = 3_000L
        val repo = CustomAlbumRepository(dao, clockMillis = { now++ })

        val camKey = CustomAlbumRepository.deviceMemberKey("Camera")
        val tripKey = CustomAlbumRepository.deviceMemberKey("Trip")

        val parentId = repo.createGroup("Memories", setOf(camKey, tripKey))
        val subId = repo.createSubGroup(parentId, "2026 Trips", setOf(tripKey))

        var allGroups = repo.observeAlbumGroups().first()
        val parentAfter = allGroups.first { it.groupId == parentId }
        val subAfter = allGroups.first { it.groupId == subId }
        assertNull(parentAfter.parentGroupId)
        assertEquals(parentId, subAfter.parentGroupId)
        assertEquals(setOf(camKey), parentAfter.memberKeys)
        assertEquals(setOf(tripKey), subAfter.memberKeys)

        // Ungrouping parent promotes child sub-group cleanly instead of orphaning/deleting it.
        repo.deleteGroup(parentId)
        allGroups = repo.observeAlbumGroups().first()
        assertEquals(1, allGroups.size)
        assertEquals(subId, allGroups.first().groupId)
        assertNull(allGroups.first().parentGroupId)
    }

    @Test
    fun `moves group inside another group and rejects cycles`() = runTest {
        val dao = FakeCustomAlbumDao()
        var now = 4_000L
        val repo = CustomAlbumRepository(dao, clockMillis = { now++ })

        val groupA = repo.createGroup("Travel")
        val groupB = repo.createGroup("2026")
        assertTrue(repo.moveGroupToParent(groupB, groupA))

        var groups = repo.observeAlbumGroups().first()
        assertEquals(groupA, groups.first { it.groupId == groupB }.parentGroupId)

        // Prevent nesting parent into its own descendant or self
        assertFalse(repo.moveGroupToParent(groupA, groupB))
        assertFalse(repo.moveGroupToParent(groupA, groupA))

        groups = repo.observeAlbumGroups().first()
        assertNull(groups.first { it.groupId == groupA }.parentGroupId)
    }

    private fun sampleMedia(id: Long, uri: String) = SyncMediaEntity(
        mediaStoreId = id,
        contentUri = uri,
        displayName = "IMG_$id.jpg",
        albumName = "Camera",
        mimeType = "image/jpeg",
        sizeBytes = 1024L,
        takenAtMillis = 5000L + id,
        modifiedAtMillis = 5000L + id,
    )
}
