package com.photosync.android.sync

import com.photosync.android.data.FakeAlbumSelectionDao
import com.photosync.android.data.FakeSyncMediaDao
import com.photosync.android.data.SyncRepository
import com.photosync.android.data.SyncStatus
import com.photosync.android.media.LocalMediaItem
import com.photosync.android.network.UploadClient
import com.photosync.android.pairing.PairingRepository
import com.photosync.android.security.InMemoryStorage
import com.photosync.android.security.createTestCredentialStore
import com.photosync.shared.mock.MockPhotoSyncServer
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream

class BackupEngineTest {

    @Test
    fun `first full backup uploads all discovered media and skips on second run`() = runTest {
        MockPhotoSyncServer(serverName = "Backup-PC").use { server ->
            server.start()
            val qr = server.issuePairingPayload(advertiseIp = "127.0.0.1")
            val pairing = PairingRepository(createTestCredentialStore(), deviceNameProvider = { "Test" })
            pairing.pairWithQr(qr).getOrThrow()

            val payloads = mapOf(
                "content://media/1" to "photo-one".toByteArray(),
                "content://media/2" to "photo-two".toByteArray(),
            )
            val discovered = listOf(
                sampleItem(1L, "content://media/1", "IMG_1.jpg", payloads["content://media/1"]!!.size.toLong()),
                sampleItem(2L, "content://media/2", "IMG_2.jpg", payloads["content://media/2"]!!.size.toLong()),
            )

            val syncRepo = SyncRepository(FakeSyncMediaDao(), FakeAlbumSelectionDao(), clockMillis = { 5000L })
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
                clockMillis = { 5000L },
            )

            val firstResult = engine.runBackup(fullScan = true)
            assertEquals(BackupRunResult.Completed(uploadedCount = 2, failedCount = 0), firstResult)
            assertTrue(prefsStore.preferences.value.firstBackupCompleted)
            assertEquals(SyncStatus.SYNCED, syncRepo.getById(1L)?.syncStatus)
            assertEquals(SyncStatus.SYNCED, syncRepo.getById(2L)?.syncStatus)

            val secondResult = engine.runBackup(fullScan = false)
            assertEquals(BackupRunResult.NothingToUpload, secondResult)
        }
    }

    @Test
    fun `disabled albums are excluded from backup queue`() = runTest {
        MockPhotoSyncServer(serverName = "Album-PC").use { server ->
            server.start()
            val qr = server.issuePairingPayload(advertiseIp = "127.0.0.1")
            val pairing = PairingRepository(createTestCredentialStore(), deviceNameProvider = { "Test" })
            pairing.pairWithQr(qr).getOrThrow()

            val payloads = mapOf(
                "content://media/1" to "cam".toByteArray(),
                "content://media/2" to "shot".toByteArray(),
            )
            val discovered = listOf(
                sampleItem(1L, "content://media/1", "IMG_1.jpg", payloads["content://media/1"]!!.size.toLong(), album = "Camera"),
                sampleItem(2L, "content://media/2", "SCR_2.png", payloads["content://media/2"]!!.size.toLong(), album = "Screenshots"),
            )

            val syncRepo = SyncRepository(FakeSyncMediaDao(), FakeAlbumSelectionDao(), clockMillis = { 5000L })
            syncRepo.ingestDiscoveredMedia(discovered)
            syncRepo.setAlbumEnabled("Screenshots", false)

            val prefsStore = SyncPreferencesStore(InMemoryStorage())
            val uploadClient = UploadClient()
            val engine = BackupEngine(
                mediaScanner = { _, _ -> discovered },
                syncRepository = syncRepo,
                pairingRepository = pairing,
                preferencesStore = prefsStore,
                uploadClient = uploadClient,
                resumableUploader = ResumableUploader(
                    syncRepository = syncRepo,
                    uploadClient = uploadClient,
                    streamOpener = { uri -> payloads[uri]?.let(::ByteArrayInputStream) },
                ),
            )

            val result = engine.runBackup(fullScan = true)
            assertEquals(BackupRunResult.Completed(uploadedCount = 1, failedCount = 0), result)
            assertEquals(SyncStatus.SYNCED, syncRepo.getById(1L)?.syncStatus)
            assertEquals(SyncStatus.PENDING, syncRepo.getById(2L)?.syncStatus)
        }
    }

    @Test
    fun `video sync toggle skips videos when disabled and uploads when enabled`() = runTest {
        MockPhotoSyncServer(serverName = "Video-PC").use { server ->
            server.start()
            val qr = server.issuePairingPayload(advertiseIp = "127.0.0.1")
            val pairing = PairingRepository(createTestCredentialStore(), deviceNameProvider = { "Test" })
            pairing.pairWithQr(qr).getOrThrow()

            val payloads = mapOf(
                "content://media/1" to "photo".toByteArray(),
                "content://media/2" to "video".toByteArray(),
            )
            val photo = sampleItem(1L, "content://media/1", "IMG_1.jpg", payloads["content://media/1"]!!.size.toLong())
            val video = LocalMediaItem(
                mediaStoreId = 2L,
                contentUri = "content://media/2",
                displayName = "VID_2.mp4",
                albumName = "Camera",
                relativePath = "DCIM/Camera/",
                mimeType = "video/mp4",
                sizeBytes = payloads["content://media/2"]!!.size.toLong(),
                dateTakenMillis = 1_700_000_000_000L,
                dateModifiedMillis = 1_700_000_000_000L,
                width = 1920,
                height = 1080,
                durationMillis = 4000L,
                isVideo = true,
            )

            val syncRepo = SyncRepository(FakeSyncMediaDao(), FakeAlbumSelectionDao(), clockMillis = { 5000L })
            val prefsStore = SyncPreferencesStore(InMemoryStorage())
            prefsStore.setBackupVideos(false)

            val uploadClient = UploadClient()
            val engine = BackupEngine(
                mediaScanner = { includeVideos, _ -> if (includeVideos) listOf(photo, video) else listOf(photo) },
                syncRepository = syncRepo,
                pairingRepository = pairing,
                preferencesStore = prefsStore,
                uploadClient = uploadClient,
                resumableUploader = ResumableUploader(
                    syncRepository = syncRepo,
                    uploadClient = uploadClient,
                    streamOpener = { uri -> payloads[uri]?.let(::ByteArrayInputStream) },
                ),
            )

            val first = engine.runBackup(fullScan = true)
            assertEquals(BackupRunResult.Completed(uploadedCount = 1, failedCount = 0), first)
            assertEquals(SyncStatus.SYNCED, syncRepo.getById(1L)?.syncStatus)
            assertEquals(null, syncRepo.getById(2L))

            prefsStore.setBackupVideos(true)
            val second = engine.runBackup(fullScan = true)
            assertEquals(BackupRunResult.Completed(uploadedCount = 1, failedCount = 0), second)
            assertEquals(SyncStatus.SYNCED, syncRepo.getById(2L)?.syncStatus)
        }
    }

    @Test
    fun `pause halts backup cleanly and resume completes pending uploads`() = runTest {
        MockPhotoSyncServer(serverName = "Pause-PC").use { server ->
            server.start()
            val qr = server.issuePairingPayload(advertiseIp = "127.0.0.1")
            val pairing = PairingRepository(createTestCredentialStore(), deviceNameProvider = { "Test" })
            pairing.pairWithQr(qr).getOrThrow()

            val payloads = mapOf("content://media/1" to "data".toByteArray())
            val item = sampleItem(1L, "content://media/1", "IMG_1.jpg", payloads["content://media/1"]!!.size.toLong())
            val syncRepo = SyncRepository(FakeSyncMediaDao(), FakeAlbumSelectionDao())
            val prefsStore = SyncPreferencesStore(InMemoryStorage())
            val controller = SyncController(context = null, preferencesStore = prefsStore, syncRepository = syncRepo)
            val uploadClient = UploadClient()
            val engine = BackupEngine(
                mediaScanner = { _, _ -> listOf(item) },
                syncRepository = syncRepo,
                pairingRepository = pairing,
                preferencesStore = prefsStore,
                uploadClient = uploadClient,
                resumableUploader = ResumableUploader(
                    syncRepository = syncRepo,
                    uploadClient = uploadClient,
                    streamOpener = { uri -> payloads[uri]?.let(::ByteArrayInputStream) },
                ),
            )

            controller.pauseBackup()
            assertEquals(BackupRunResult.Paused, engine.runBackup(fullScan = true))

            controller.resumeBackup()
            assertEquals(BackupRunResult.Completed(uploadedCount = 1, failedCount = 0), engine.runBackup(fullScan = true))
            assertEquals(SyncStatus.SYNCED, syncRepo.getById(1L)?.syncStatus)
        }
    }

    @Test
    fun `drains and syncs more than 1000 files without truncation or corruption`() = runTest {
        MockPhotoSyncServer(serverName = "Bulk-PC").use { server ->
            server.start()
            val qr = server.issuePairingPayload(advertiseIp = "127.0.0.1")
            val pairing = PairingRepository(createTestCredentialStore(), deviceNameProvider = { "Test" })
            val creds = pairing.pairWithQr(qr).getOrThrow()

            val totalFiles = 1_050
            val payloads = (1..totalFiles).associate { index ->
                "content://media/$index" to "payload-$index".toByteArray()
            }
            val discovered = (1..totalFiles).map { index ->
                val bytes = payloads.getValue("content://media/$index")
                sampleItem(
                    id = index.toLong(),
                    uri = "content://media/$index",
                    name = "IMG_$index.jpg",
                    size = bytes.size.toLong(),
                )
            }

            val syncRepo = SyncRepository(FakeSyncMediaDao(), FakeAlbumSelectionDao(), clockMillis = { 1000L })
            val prefsStore = SyncPreferencesStore(InMemoryStorage())
            val uploadClient = UploadClient()
            val engine = BackupEngine(
                mediaScanner = { _, _ -> discovered },
                syncRepository = syncRepo,
                pairingRepository = pairing,
                preferencesStore = prefsStore,
                uploadClient = uploadClient,
                resumableUploader = ResumableUploader(
                    syncRepository = syncRepo,
                    uploadClient = uploadClient,
                    streamOpener = { uri -> payloads[uri]?.let(::ByteArrayInputStream) },
                ),
            )

            val result = engine.runBackup(fullScan = true)
            assertEquals(BackupRunResult.Completed(uploadedCount = totalFiles, failedCount = 0), result)
            assertTrue(prefsStore.preferences.value.firstBackupCompleted)
            assertEquals(BackupRunResult.NothingToUpload, engine.runBackup(fullScan = false))

            val expectedHashes = payloads.values.map { com.photosync.shared.hashing.Sha256Hasher.hashBytes(it) }
            assertTrue(uploadClient.checkMissingHashes(creds, expectedHashes).isEmpty())
        }
    }

    @Test
    fun `scanLibrary populates gallery media even when PC is not paired`() = runTest {
        val pairing = PairingRepository(createTestCredentialStore(), deviceNameProvider = { "Test" })
        val syncRepo = SyncRepository(FakeSyncMediaDao(), FakeAlbumSelectionDao(), clockMillis = { 1000L })
        val prefsStore = SyncPreferencesStore(InMemoryStorage())
        val uploadClient = UploadClient()
        val discovered = listOf(
            sampleItem(101L, "content://media/101", "IMG_101.jpg", 2048L),
            sampleItem(102L, "content://media/102", "IMG_102.jpg", 4096L, album = "Screenshots"),
        )
        val engine = BackupEngine(
            mediaScanner = { _, _ -> discovered },
            syncRepository = syncRepo,
            pairingRepository = pairing,
            preferencesStore = prefsStore,
            uploadClient = uploadClient,
            resumableUploader = ResumableUploader(syncRepo, uploadClient) { null },
        )

        val inserted = engine.scanLibrary(sinceModifiedSeconds = null)
        assertEquals(2, inserted)
        assertEquals("IMG_101.jpg", syncRepo.getById(101L)?.displayName)
        assertEquals("IMG_102.jpg", syncRepo.getById(102L)?.displayName)
    }

    @Test
    fun `full scan prunes media deleted externally while incremental scan keeps existing rows`() = runTest {
        val pairing = PairingRepository(createTestCredentialStore(), deviceNameProvider = { "Test" })
        val syncRepo = SyncRepository(FakeSyncMediaDao(), FakeAlbumSelectionDao(), clockMillis = { 1000L })
        val prefsStore = SyncPreferencesStore(InMemoryStorage())
        val uploadClient = UploadClient()
        var currentDeviceItems = listOf(
            sampleItem(201L, "content://media/201", "IMG_201.jpg", 1024L),
            sampleItem(202L, "content://media/202", "IMG_202.jpg", 2048L),
        )
        val engine = BackupEngine(
            mediaScanner = { _, _ -> currentDeviceItems },
            syncRepository = syncRepo,
            pairingRepository = pairing,
            preferencesStore = prefsStore,
            uploadClient = uploadClient,
            resumableUploader = ResumableUploader(syncRepo, uploadClient) { null },
        )

        engine.scanLibrary(sinceModifiedSeconds = null)
        assertEquals("IMG_201.jpg", syncRepo.getById(201L)?.displayName)
        assertEquals("IMG_202.jpg", syncRepo.getById(202L)?.displayName)

        // Incremental scan returning only newly modified subset must NOT prune 201L.
        currentDeviceItems = listOf(sampleItem(202L, "content://media/202", "IMG_202.jpg", 2048L))
        engine.scanLibrary(sinceModifiedSeconds = 1_699_999_900L)
        assertEquals("IMG_201.jpg", syncRepo.getById(201L)?.displayName)

        // Full scan removes 201L because it was deleted externally from MediaStore.
        engine.scanLibrary(sinceModifiedSeconds = null)
        assertEquals(null, syncRepo.getById(201L))
        assertEquals("IMG_202.jpg", syncRepo.getById(202L)?.displayName)
    }

    private fun sampleItem(
        id: Long,
        uri: String,
        name: String,
        size: Long,
        album: String = "Camera",
    ) = LocalMediaItem(
        mediaStoreId = id,
        contentUri = uri,
        displayName = name,
        albumName = album,
        relativePath = "DCIM/$album/",
        mimeType = "image/jpeg",
        sizeBytes = size,
        dateTakenMillis = 1_700_000_000_000L,
        dateModifiedMillis = 1_700_000_000_000L,
        width = 1000,
        height = 1000,
    )
}
