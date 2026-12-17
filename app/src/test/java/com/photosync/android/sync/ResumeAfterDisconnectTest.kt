package com.photosync.android.sync

import com.photosync.android.data.FakeAlbumSelectionDao
import com.photosync.android.data.FakeSyncMediaDao
import com.photosync.android.data.SyncRepository
import com.photosync.android.data.SyncStatus
import com.photosync.android.media.LocalMediaItem
import com.photosync.android.network.PinnedHttpClientFactory
import com.photosync.android.network.UploadClient
import com.photosync.android.pairing.PairingRepository
import com.photosync.android.security.InMemoryStorage
import com.photosync.android.security.createTestCredentialStore
import com.photosync.shared.hashing.Sha256Hasher
import com.photosync.shared.mock.MockPhotoSyncServer
import com.photosync.shared.protocol.ApiEndpoints
import com.photosync.shared.protocol.MediaListResponse
import com.photosync.shared.protocol.ProtocolConstants
import io.ktor.client.call.body
import io.ktor.client.request.get
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.IOException
import java.io.InputStream

/**
 * End-to-end tests covering Commit 39 (`test: resume after disconnect`).
 */
class ResumeAfterDisconnectTest {

    @Test
    fun `resumes batch and chunk checkpoint after disconnect and offline window without duplicating synced files`() = runTest {
        MockPhotoSyncServer(serverName = "Disconnect-PC").use { server ->
            val livePort = server.start()
            val qr = server.issuePairingPayload(advertiseIp = "127.0.0.1")
            val pairing = PairingRepository(createTestCredentialStore(), deviceNameProvider = { "Test" })
            val creds = pairing.pairWithQr(qr).getOrThrow()

            val file1Bytes = "small-photo-bytes".toByteArray()
            // 9 MB file -> 3 chunks (4 MB, 4 MB, 1 MB)
            val file2Bytes = ByteArray(9 * 1024 * 1024 + 123) { idx -> (idx % 251).toByte() }
            val file3Bytes = "trailing-photo-bytes".toByteArray()

            val payloads = mapOf(
                "content://media/1" to file1Bytes,
                "content://media/2" to file2Bytes,
                "content://media/3" to file3Bytes,
            )
            val discovered = listOf(
                sampleItem(1L, "content://media/1", "IMG_001.jpg", file1Bytes.size.toLong(), isVideo = false),
                sampleItem(2L, "content://media/2", "VID_002.mp4", file2Bytes.size.toLong(), isVideo = true),
                sampleItem(3L, "content://media/3", "IMG_003.jpg", file3Bytes.size.toLong(), isVideo = false),
            )

            var dropMidTransfer = true
            val streamOpenCounts = mutableMapOf<String, Int>()
            val syncRepo = SyncRepository(FakeSyncMediaDao(), FakeAlbumSelectionDao(), clockMillis = { 2_000L })
            val prefsStore = SyncPreferencesStore(InMemoryStorage())
            val uploadClient = UploadClient()

            val uploader = ResumableUploader(
                syncRepository = syncRepo,
                uploadClient = uploadClient,
                streamOpener = { uri ->
                    val data = payloads[uri] ?: return@ResumableUploader null
                    val openCount = (streamOpenCounts[uri] ?: 0) + 1
                    streamOpenCounts[uri] = openCount
                    val base = ByteArrayInputStream(data)
                    if (dropMidTransfer && uri == "content://media/2" && openCount == 2) {
                        failAfterBytesStream(base, ProtocolConstants.CHUNK_SIZE_BYTES)
                    } else {
                        base
                    }
                },
            )

            val engine = BackupEngine(
                mediaScanner = { _, _ -> discovered },
                syncRepository = syncRepo,
                pairingRepository = pairing,
                preferencesStore = prefsStore,
                uploadClient = uploadClient,
                resumableUploader = uploader,
                clockMillis = { 3_000L },
            )

            // Run 1: File 1 succeeds, File 2 drops after first 4 MB chunk, File 3 uploads after File 2 failure
            // OR simulate File 3 also dropping if network disconnected: drop File 2 cleanly here.
            val firstRun = engine.runBackup(fullScan = true)
            assertTrue(firstRun is BackupRunResult.Completed)
            assertEquals(BackupRunResult.Completed(uploadedCount = 2, failedCount = 1), firstRun)
            assertFalse(prefsStore.preferences.value.firstBackupCompleted)
            assertEquals(SyncStatus.SYNCED, syncRepo.getById(1L)?.syncStatus)
            assertEquals(SyncStatus.FAILED, syncRepo.getById(2L)?.syncStatus)
            assertEquals(ProtocolConstants.CHUNK_SIZE_BYTES.toLong(), syncRepo.getById(2L)?.uploadedBytes)
            assertEquals(SyncStatus.SYNCED, syncRepo.getById(3L)?.syncStatus)

            // Simulate PC temporarily unreachable on Wi-Fi disconnect.
            pairing.updateEndpoint("127.0.0.2", 59999)
            val offlineRun = engine.runBackup(fullScan = false)
            assertEquals(BackupRunResult.PcOffline, offlineRun)

            // Simulate reconnect on live endpoint and resume File 2 from 4 MB checkpoint.
            pairing.updateEndpoint("127.0.0.1", livePort)
            dropMidTransfer = false
            val progressOffsets = mutableListOf<Long>()
            val resumeRun = engine.runBackup(fullScan = false) { state ->
                if (state.currentFileName == "VID_002.mp4") {
                    progressOffsets += state.currentBytesUploaded
                }
            }

            assertEquals(BackupRunResult.Completed(uploadedCount = 1, failedCount = 0), resumeRun)
            assertTrue(prefsStore.preferences.value.firstBackupCompleted)
            assertTrue(progressOffsets.any { it == ProtocolConstants.CHUNK_SIZE_BYTES.toLong() })
            assertEquals(file2Bytes.size.toLong(), progressOffsets.last())

            val finalFile2 = syncRepo.getById(2L)!!
            assertEquals(SyncStatus.SYNCED, finalFile2.syncStatus)
            assertNull(finalFile2.uploadId)
            assertEquals(file2Bytes.size.toLong(), finalFile2.uploadedBytes)

            // Verify server stored exactly 3 unique items with matching hashes.
            val expectedHashes = listOf(
                Sha256Hasher.hashBytes(file1Bytes),
                Sha256Hasher.hashBytes(file2Bytes),
                Sha256Hasher.hashBytes(file3Bytes),
            )
            assertTrue(uploadClient.checkMissingHashes(creds, expectedHashes).isEmpty())
            val remoteMedia = PinnedHttpClientFactory.create(
                expectedFingerprint = creds.certFingerprint,
                deviceKeyProvider = { creds.deviceKey },
            ).use { client ->
                client.get("https://${creds.ip}:${creds.port}${ApiEndpoints.MEDIA}")
                    .body<MediaListResponse>()
            }
            assertEquals(3, remoteMedia.items.size)
            assertEquals(expectedHashes.toSet(), remoteMedia.items.map { it.sha256 }.toSet())
            assertEquals(BackupRunResult.NothingToUpload, engine.runBackup(fullScan = false))
        }
    }

    @Test
    fun `resumes paused backup cleanly from remaining queue items`() = runTest {
        MockPhotoSyncServer(serverName = "Pause-PC").use { server ->
            server.start()
            val qr = server.issuePairingPayload(advertiseIp = "127.0.0.1")
            val pairing = PairingRepository(createTestCredentialStore(), deviceNameProvider = { "Test" })
            val creds = pairing.pairWithQr(qr).getOrThrow()

            val payloads = mapOf(
                "content://media/10" to "first-item".toByteArray(),
                "content://media/11" to "second-item".toByteArray(),
            )
            val discovered = listOf(
                sampleItem(10L, "content://media/10", "IMG_10.jpg", payloads["content://media/10"]!!.size.toLong(), false),
                sampleItem(11L, "content://media/11", "IMG_11.jpg", payloads["content://media/11"]!!.size.toLong(), false),
            )

            val syncRepo = SyncRepository(FakeSyncMediaDao(), FakeAlbumSelectionDao(), clockMillis = { 1000L })
            val prefsStore = SyncPreferencesStore(InMemoryStorage())
            val uploadClient = UploadClient()
            val uploader = ResumableUploader(
                syncRepository = syncRepo,
                uploadClient = uploadClient,
                streamOpener = { uri -> payloads[uri]?.let(::ByteArrayInputStream) },
            )
            val engine = BackupEngine(
                mediaScanner = { _, _ -> discovered },
                syncRepository = syncRepo,
                pairingRepository = pairing,
                preferencesStore = prefsStore,
                uploadClient = uploadClient,
                resumableUploader = uploader,
                clockMillis = { 1000L },
            )

            // Pause immediately once the first queued file completes upload.
            val pausedRun = engine.runBackup(fullScan = true) { state ->
                if (state.isSyncing &&
                    state.completedCount == 0 &&
                    state.currentFileTotalBytes > 0L &&
                    state.currentBytesUploaded == state.currentFileTotalBytes
                ) {
                    prefsStore.setPaused(true)
                }
            }
            assertEquals(BackupRunResult.Paused, pausedRun)
            val statusesAfterPause = listOf(syncRepo.getById(10L)?.syncStatus, syncRepo.getById(11L)?.syncStatus)
            assertEquals(1, statusesAfterPause.count { it == SyncStatus.SYNCED })
            assertEquals(1, statusesAfterPause.count { it == SyncStatus.PENDING })

            // Unpause and finish remaining file without re-uploading the completed item.
            prefsStore.setPaused(false)
            val resumedRun = engine.runBackup(fullScan = false)
            assertEquals(BackupRunResult.Completed(uploadedCount = 1, failedCount = 0), resumedRun)
            assertEquals(SyncStatus.SYNCED, syncRepo.getById(10L)?.syncStatus)
            assertEquals(SyncStatus.SYNCED, syncRepo.getById(11L)?.syncStatus)
            val remoteMedia = PinnedHttpClientFactory.create(
                expectedFingerprint = creds.certFingerprint,
                deviceKeyProvider = { creds.deviceKey },
            ).use { client ->
                client.get("https://${creds.ip}:${creds.port}${ApiEndpoints.MEDIA}")
                    .body<MediaListResponse>()
            }
            assertEquals(2, remoteMedia.items.size)
        }
    }

    @Test
    fun `recovers cleanly when PC server restarts without temp upload session`() = runTest {
        val fileBytes = ByteArray(5 * 1024 * 1024 + 77) { i -> (i % 199).toByte() }
        val expectedHash = Sha256Hasher.hashBytes(fileBytes)
        val syncRepo = SyncRepository(FakeSyncMediaDao(), FakeAlbumSelectionDao(), clockMillis = { 1000L })
        val item = sampleItem(99L, "content://media/99", "VID_99.mp4", fileBytes.size.toLong(), isVideo = true)
        syncRepo.ingestDiscoveredMedia(listOf(item))

        var savedKey = ""
        var savedDeviceId = ""
        var firstAttemptOpen = 0

        val uploader = ResumableUploader(
            syncRepository = syncRepo,
            uploadClient = UploadClient(),
            streamOpener = {
                firstAttemptOpen += 1
                val base = ByteArrayInputStream(fileBytes)
                if (firstAttemptOpen == 2) {
                    failAfterBytesStream(base, ProtocolConstants.CHUNK_SIZE_BYTES)
                } else {
                    base
                }
            },
        )

        MockPhotoSyncServer(serverName = "Restart-PC").use { initialServer ->
            initialServer.start()
            val qr = initialServer.issuePairingPayload(advertiseIp = "127.0.0.1")
            val pairing = PairingRepository(createTestCredentialStore(), deviceNameProvider = { "Test" })
            val creds = pairing.pairWithQr(qr).getOrThrow()
            savedKey = creds.deviceKey
            savedDeviceId = creds.deviceId

            val failed = uploader.uploadItem(creds, syncRepo.getById(99L)!!)
            assertTrue(failed is ResumableUploadOutcome.Failed)
            assertEquals(ProtocolConstants.CHUNK_SIZE_BYTES.toLong(), syncRepo.getById(99L)?.uploadedBytes)
        }

        // Start a brand-new server instance without prior in-memory chunk buffers.
        MockPhotoSyncServer(serverName = "Restart-PC").use { freshServer ->
            val newPort = freshServer.start()
            freshServer.registerDeviceKey(savedKey, savedDeviceId)
            val newCreds = com.photosync.android.security.PairedPcCredentials(
                deviceId = savedDeviceId,
                deviceKey = savedKey,
                serverName = "Restart-PC",
                ip = "127.0.0.1",
                port = newPort,
                certFingerprint = freshServer.certFingerprintFormatted,
            )

            val outcome = uploader.uploadItem(newCreds, syncRepo.getById(99L)!!)
            assertTrue(outcome is ResumableUploadOutcome.Synced)
            val syncedEntity = syncRepo.getById(99L)!!
            assertEquals(SyncStatus.SYNCED, syncedEntity.syncStatus)
            assertEquals(expectedHash, syncedEntity.sha256)
            assertEquals(fileBytes.size.toLong(), syncedEntity.uploadedBytes)
            assertNull(syncedEntity.uploadId)
        }
    }

    private fun failAfterBytesStream(delegate: InputStream, limitBytes: Int): InputStream =
        object : InputStream() {
            private var totalRead = 0
            override fun read(): Int = delegate.read()
            override fun read(b: ByteArray, off: Int, len: Int): Int {
                if (totalRead >= limitBytes) {
                    throw IOException("Simulated disconnect after $limitBytes bytes")
                }
                val allowed = minOf(len, limitBytes - totalRead)
                val n = delegate.read(b, off, allowed)
                if (n > 0) totalRead += n
                return n
            }
        }

    private fun sampleItem(
        id: Long,
        uri: String,
        name: String,
        size: Long,
        isVideo: Boolean,
    ) = LocalMediaItem(
        mediaStoreId = id,
        contentUri = uri,
        displayName = name,
        albumName = "Camera",
        relativePath = "DCIM/Camera/",
        mimeType = if (isVideo) "video/mp4" else "image/jpeg",
        sizeBytes = size,
        dateTakenMillis = 10_000L + id,
        dateModifiedMillis = 10_000L + id,
        width = 1920,
        height = 1080,
        durationMillis = if (isVideo) 5000L else null,
        isVideo = isVideo,
    )
}
