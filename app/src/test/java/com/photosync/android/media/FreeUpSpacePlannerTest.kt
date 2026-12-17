package com.photosync.android.media

import com.photosync.android.data.SyncMediaEntity
import com.photosync.android.data.SyncStatus
import com.photosync.android.network.UploadClient
import com.photosync.android.pairing.PairingRepository
import com.photosync.android.security.createTestCredentialStore
import com.photosync.shared.hashing.Sha256Hasher
import com.photosync.shared.mock.MockPhotoSyncServer
import com.photosync.shared.protocol.RemoteMediaItem
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FreeUpSpacePlannerTest {

    @Test
    fun `never selects pending failed trashed unhashed or server-missing items`() {
        val verified = sampleEntity(id = 1L, status = SyncStatus.SYNCED, hash = "aaa111", size = 2_000L)
        val missingOnServer = sampleEntity(id = 2L, status = SyncStatus.SYNCED, hash = "bbb222", size = 3_000L)
        val pending = sampleEntity(id = 3L, status = SyncStatus.PENDING, hash = "ccc333", size = 4_000L)
        val uploading = sampleEntity(id = 4L, status = SyncStatus.UPLOADING, hash = "ddd444", size = 5_000L)
        val failed = sampleEntity(id = 5L, status = SyncStatus.FAILED, hash = "eee555", size = 6_000L)
        val noHash = sampleEntity(id = 6L, status = SyncStatus.SYNCED, hash = null, size = 7_000L)
        val trashed = sampleEntity(
            id = 7L,
            status = SyncStatus.SYNCED,
            hash = "fff666",
            size = 8_000L,
            trashedAtMillis = 1_700_000_000_000L,
        )

        val eligible = FreeUpSpacePlanner.findEligibleItems(
            items = listOf(verified, missingOnServer, pending, uploading, failed, noHash, trashed),
            missingHashesFromServer = setOf("BBB222"),
        )

        assertEquals(listOf(1L), eligible.map { it.mediaStoreId })
        assertEquals(2_000L, FreeUpSpacePlanner.totalBytes(eligible))
    }

    @Test
    fun `verifyEligibleWithPc checks paired server and excludes hashes absent from PC`() = runTest {
        MockPhotoSyncServer(serverName = "Space-PC").use { server ->
            server.start()
            val qr = server.issuePairingPayload(advertiseIp = "127.0.0.1")
            val creds = PairingRepository(createTestCredentialStore(), deviceNameProvider = { "Test" })
                .pairWithQr(qr)
                .getOrThrow()

            val presentBytes = "backed-up".encodeToByteArray()
            val presentHash = Sha256Hasher.hashBytes(presentBytes)
            val deletedOnPcHash = Sha256Hasher.hashBytes("missing-on-pc".encodeToByteArray())
            server.seedRemoteMedia(
                RemoteMediaItem(
                    id = "pc-10",
                    fileName = "IMG_10.jpg",
                    relativePath = "Camera/IMG_10.jpg",
                    mimeType = "image/jpeg",
                    sizeBytes = presentBytes.size.toLong(),
                    sha256 = presentHash,
                    takenAtMillis = 1_700_000_000_010L,
                    modifiedAtMillis = 1_700_000_000_010L,
                ),
                presentBytes,
            )

            val items = listOf(
                sampleEntity(id = 10L, status = SyncStatus.SYNCED, hash = presentHash, size = 4_096L),
                sampleEntity(id = 11L, status = SyncStatus.SYNCED, hash = deletedOnPcHash, size = 8_192L),
                sampleEntity(id = 12L, status = SyncStatus.PENDING, hash = presentHash, size = 1_024L),
            )

            UploadClient().use { client ->
                val verified = FreeUpSpacePlanner.verifyEligibleWithPc(
                    items = items,
                    uploadClient = client,
                    creds = creds,
                    chunkSize = 1,
                )
                assertEquals(listOf(10L), verified.map { it.mediaStoreId })
                assertEquals(4_096L, FreeUpSpacePlanner.totalBytes(verified))
            }
        }
    }

    @Test
    fun `formatBytes formats bytes kilobytes megabytes and gigabytes`() {
        assertEquals("512 B", FreeUpSpacePlanner.formatBytes(512L))
        assertEquals("2.0 KB", FreeUpSpacePlanner.formatBytes(2_048L))
        assertTrue(FreeUpSpacePlanner.formatBytes(5L * 1024L * 1024L).endsWith("MB"))
        assertTrue(FreeUpSpacePlanner.formatBytes(3L * 1024L * 1024L * 1024L).endsWith("GB"))
    }

    private fun sampleEntity(
        id: Long,
        status: SyncStatus,
        hash: String?,
        size: Long,
        trashedAtMillis: Long? = null,
    ): SyncMediaEntity = SyncMediaEntity(
        mediaStoreId = id,
        contentUri = "content://media/external/images/media/$id",
        displayName = "IMG_$id.jpg",
        albumName = "Camera",
        mimeType = "image/jpeg",
        sizeBytes = size,
        takenAtMillis = 1_700_000_000_000L + id,
        modifiedAtMillis = 1_700_000_000_000L + id,
        sha256 = hash,
        syncStatus = status,
        trashedAtMillis = trashedAtMillis,
    )
}
