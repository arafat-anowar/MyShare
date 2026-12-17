package com.photosync.android.sync

import com.photosync.android.data.FakeAlbumSelectionDao
import com.photosync.android.data.FakeSyncMediaDao
import com.photosync.android.data.SyncRepository
import com.photosync.android.data.SyncStatus
import com.photosync.android.media.LocalMediaItem
import com.photosync.android.network.UploadClient
import com.photosync.android.pairing.PairingRepository
import com.photosync.android.security.createTestCredentialStore
import com.photosync.shared.hashing.Sha256Hasher
import com.photosync.shared.mock.MockPhotoSyncServer
import com.photosync.shared.protocol.ProtocolConstants
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.IOException
import java.io.InputStream

class ResumableUploaderTest {

    @Test
    fun `resumes interrupted multi-chunk upload from exact byte offset`() = runTest {
        MockPhotoSyncServer(serverName = "Resume-PC").use { server ->
            server.start()
            val qr = server.issuePairingPayload(advertiseIp = "127.0.0.1")
            val creds = PairingRepository(createTestCredentialStore(), deviceNameProvider = { "Test" })
                .pairWithQr(qr)
                .getOrThrow()

            // 9 MB file -> 3 chunks (4 MB, 4 MB, 1 MB)
            val totalSize = 9 * 1024 * 1024 + 55
            val payload = ByteArray(totalSize) { i -> (i % 233).toByte() }
            val expectedHash = Sha256Hasher.hashBytes(payload)

            val syncRepo = SyncRepository(FakeSyncMediaDao(), FakeAlbumSelectionDao(), clockMillis = { 1000L })
            val item = LocalMediaItem(
                mediaStoreId = 42L,
                contentUri = "content://media/42",
                displayName = "VID_9MB.mp4",
                albumName = "Camera",
                relativePath = "DCIM/Camera/",
                mimeType = "video/mp4",
                sizeBytes = payload.size.toLong(),
                dateTakenMillis = 10_000L,
                dateModifiedMillis = 10_000L,
                width = 1920,
                height = 1080,
                durationMillis = 5000L,
                isVideo = true,
            )
            syncRepo.ingestDiscoveredMedia(listOf(item))

            // Simulate stream failure after reading the first 4 MB chunk during upload
            var failAfterFirstChunk = true
            var streamOpens = 0

            val uploader = ResumableUploader(
                syncRepository = syncRepo,
                uploadClient = UploadClient(),
                streamOpener = {
                    streamOpens += 1
                    val base = ByteArrayInputStream(payload)
                    // First open is for SHA-256 hashing; second open is for upload chunks.
                    if (failAfterFirstChunk && streamOpens == 2) {
                        object : InputStream() {
                            private var readCount = 0
                            override fun read(): Int = base.read()
                            override fun read(b: ByteArray, off: Int, len: Int): Int {
                                if (readCount >= ProtocolConstants.CHUNK_SIZE_BYTES) {
                                    throw IOException("Simulated Wi-Fi drop after first chunk")
                                }
                                val allowed = minOf(len, ProtocolConstants.CHUNK_SIZE_BYTES - readCount)
                                val n = base.read(b, off, allowed)
                                if (n > 0) readCount += n
                                return n
                            }
                        }
                    } else {
                        base
                    }
                },
            )

            val firstAttempt = uploader.uploadItem(creds, syncRepo.getById(42L)!!)
            assertTrue(firstAttempt is ResumableUploadOutcome.Failed)

            val partialEntity = syncRepo.getById(42L)!!
            assertEquals(SyncStatus.FAILED, partialEntity.syncStatus)
            assertEquals(ProtocolConstants.CHUNK_SIZE_BYTES.toLong(), partialEntity.uploadedBytes)
            assertNotNull(partialEntity.uploadId)
            assertEquals(expectedHash, partialEntity.sha256)

            // Resume after reconnect
            failAfterFirstChunk = false
            val resumeOffsets = mutableListOf<Long>()
            val secondAttempt = uploader.uploadItem(creds, partialEntity) { uploaded, _ ->
                resumeOffsets += uploaded
            }

            assertTrue(secondAttempt is ResumableUploadOutcome.Synced)
            assertEquals(false, (secondAttempt as ResumableUploadOutcome.Synced).alreadyExisted)
            // Started at 4 MB checkpoint, then uploaded remaining 4 MB and 1 MB chunks.
            assertEquals(ProtocolConstants.CHUNK_SIZE_BYTES.toLong(), resumeOffsets.first())
            assertEquals(payload.size.toLong(), resumeOffsets.last())

            val finalEntity = syncRepo.getById(42L)!!
            assertEquals(SyncStatus.SYNCED, finalEntity.syncStatus)
            assertNull(finalEntity.uploadId)
            assertEquals(payload.size.toLong(), finalEntity.uploadedBytes)
        }
    }
}
