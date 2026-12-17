package com.photosync.android

import com.photosync.android.data.CustomAlbumRepository
import com.photosync.android.data.FakeAlbumSelectionDao
import com.photosync.android.data.FakeCustomAlbumDao
import com.photosync.android.data.FakeSyncMediaDao
import com.photosync.android.data.SyncRepository
import com.photosync.android.data.SyncStatus
import com.photosync.android.media.FreeUpSpacePlanner
import com.photosync.android.media.GpsCoordinateExtractor
import com.photosync.android.media.GpsExtractionOutcome
import com.photosync.android.media.LocalMediaItem
import com.photosync.android.network.UploadClient
import com.photosync.android.pairing.PairingRepository
import com.photosync.android.search.MediaSearchEngine
import com.photosync.android.search.MediaSearchQuery
import com.photosync.android.search.MediaTypeFilter
import com.photosync.android.security.AppLockPolicy
import com.photosync.android.security.InMemoryStorage
import com.photosync.android.security.createTestCredentialStore
import com.photosync.android.sync.BackupEngine
import com.photosync.android.sync.BackupRunResult
import com.photosync.android.sync.ResumableUploader
import com.photosync.android.sync.SyncPreferencesStore
import com.photosync.android.ui.home.DateGrouping
import com.photosync.android.ui.home.TimelineIndex
import com.photosync.shared.mock.MockPhotoSyncServer
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.time.Instant
import java.time.ZoneId

/**
 * End-to-end integration test exercising the complete V2.0 workflow across:
 * backup + GPS indexing, search, favorites, custom albums, safe trash,
 * biometric policy + Private album, restore from PC, free-up-space, and timeline index.
 */
class V2EndToEndIntegrationTest {

    @Test
    fun `complete V2 workflow preserves PC backups across favorites, albums, trash, private, restore, and free space`() = runTest {
        MockPhotoSyncServer(serverName = "V2-Station").use { server ->
            server.start()
            val qr = server.issuePairingPayload(advertiseIp = "127.0.0.1")
            val pairing = PairingRepository(createTestCredentialStore(), deviceNameProvider = { "Pixel-V2" })
            val creds = pairing.pairWithQr(qr).getOrThrow()

            val payloads = mapOf(
                "content://media/1" to ByteArray(4096) { i -> (i % 131).toByte() },
                "content://media/2" to ByteArray(2048) { i -> (i % 73).toByte() },
                "content://media/3" to ByteArray(8192) { i -> (i % 59).toByte() },
            )
            val discovered = listOf(
                localItem(1L, "content://media/1", "SUNSET_SF.jpg", "Camera", 4096L, 1_765_900_000_000L),
                localItem(2L, "content://media/2", "CLIP_TRIP.mp4", "Trips", 2048L, 1_760_000_000_000L, isVideo = true),
                localItem(3L, "content://media/3", "SECRET_DOC.jpg", "Camera", 8192L, 1_750_000_000_000L),
            )

            var now = 1_766_000_000_000L
            val syncRepo = SyncRepository(FakeSyncMediaDao(), FakeAlbumSelectionDao(), clockMillis = { now })
            val albumRepo = CustomAlbumRepository(FakeCustomAlbumDao(), clockMillis = { now })
            val prefsStore = SyncPreferencesStore(InMemoryStorage())
            val uploadClient = UploadClient()

            try {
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
                    locationExtractor = { entity ->
                        when (entity.mediaStoreId) {
                            1L -> GpsExtractionOutcome.Indexed(37.7749, -122.4194)
                            2L -> GpsExtractionOutcome.Indexed(37.7720, -122.4150)
                            else -> GpsExtractionOutcome.Indexed(23.8103, 90.4125)
                        }
                    },
                    clockMillis = { now },
                )

                // 1. Scan + GPS index + full backup to PC.
                val backupResult = engine.runBackup(fullScan = true)
                assertEquals(BackupRunResult.Completed(uploadedCount = 3, failedCount = 0), backupResult)
                assertEquals(3, syncRepo.observeLocatedMedia().first().size)

                // 2. Favorite + custom album + search filters.
                syncRepo.toggleFavorite(1L, isFavorite = true)
                val albumId = albumRepo.createAlbum("Golden Hour", initialMediaIds = setOf(1L, 2L))
                val customSummary = albumRepo.observeCustomAlbumSummaries(syncRepo.observeAllMedia()).first().single {
                    it.albumId == albumId
                }
                assertEquals(2, customSummary.itemCount)

                val allActive = syncRepo.observeAllMedia().first()
                val cameraSyncedSearch = MediaSearchEngine.filter(
                    items = allActive,
                    query = MediaSearchQuery(
                        text = "sunset",
                        typeFilter = MediaTypeFilter.PHOTOS,
                        albumName = "Camera",
                        syncStatus = SyncStatus.SYNCED,
                    ),
                )
                assertEquals(listOf(1L), cameraSyncedSearch.map { it.mediaStoreId })

                // 3. Timeline scrubber anchors span multiple months cleanly.
                val dateGroups = DateGrouping.groupByDate(allActive, ZoneId.of("UTC"), currentYear = 2025)
                val monthAnchors = TimelineIndex.buildMonthAnchors(dateGroups)
                assertTrue(monthAnchors.size >= 2)

                // 4. Safe Trash hides item locally without deleting PC backup; Restore brings it back.
                syncRepo.moveToTrash(setOf(1L))
                assertEquals(listOf(2L, 3L), syncRepo.observeAllMedia().first().map { it.mediaStoreId })
                assertEquals(listOf(1L), syncRepo.observeTrash().first().map { it.mediaStoreId })
                assertEquals(3, uploadClient.listRemoteMedia(creds).size)

                syncRepo.restoreFromTrash(setOf(1L))
                assertEquals(listOf(1L), syncRepo.observeFavorites().first().map { it.mediaStoreId })

                // 5. Biometric app lock policy + Private album isolates item #3 from gallery & places.
                prefsStore.setAppLockEnabled(true)
                assertTrue(
                    AppLockPolicy.shouldLockOnBackground(
                        appLockEnabled = prefsStore.preferences.value.appLockEnabled,
                        lockOnBackground = prefsStore.preferences.value.lockOnBackground,
                        isAlreadyLocked = false,
                        isAuthenticating = false,
                        suppressBackgroundLock = false,
                    ),
                )
                syncRepo.moveToPrivate(setOf(3L))
                assertEquals(listOf(1L, 2L), syncRepo.observeAllMedia().first().map { it.mediaStoreId })
                assertEquals(1, GpsCoordinateExtractor.clusterByArea(syncRepo.observeLocatedMedia().first()).size)
                assertEquals(listOf(3L), syncRepo.observeHidden().first().map { it.mediaStoreId })

                // 6. Free Up Space verifies SYNCED items with PC before permitting local delete;
                //    hidden item #3 stays untouched in active check and item #1 stays downloadable after delete.
                val verifiedForCleanup = FreeUpSpacePlanner.verifyEligibleWithPc(
                    items = syncRepo.observeAllMedia().first(),
                    uploadClient = uploadClient,
                    creds = creds,
                )
                assertEquals(setOf(1L, 2L), verifiedForCleanup.map { it.mediaStoreId }.toSet())
                assertEquals(4096L + 2048L, FreeUpSpacePlanner.totalBytes(verifiedForCleanup))

                syncRepo.deleteLocallyForever(setOf(1L))
                assertFalse(syncRepo.observeAllMedia().first().any { it.mediaStoreId == 1L })

                // 7. Restore deleted local photo from PC and verify SHA-256 integrity.
                val remoteItems = uploadClient.listRemoteMedia(creds)
                val sunsetRemote = remoteItems.single { it.fileName == "SUNSET_SF.jpg" }
                val restoredBytes = uploadClient.downloadRemoteFile(
                    creds = creds,
                    mediaId = sunsetRemote.id,
                    expectedSha256 = sunsetRemote.sha256,
                )
                assertArrayEquals(payloads["content://media/1"], restoredBytes)
            } finally {
                uploadClient.close()
            }
        }
    }

    private fun localItem(
        id: Long,
        uri: String,
        name: String,
        album: String,
        size: Long,
        takenMillis: Long,
        isVideo: Boolean = false,
    ): LocalMediaItem = LocalMediaItem(
        mediaStoreId = id,
        contentUri = uri,
        displayName = name,
        albumName = album,
        relativePath = if (isVideo) "Movies/$album/" else "DCIM/$album/",
        mimeType = if (isVideo) "video/mp4" else "image/jpeg",
        sizeBytes = size,
        dateTakenMillis = takenMillis,
        dateModifiedMillis = Instant.ofEpochMilli(takenMillis).toEpochMilli(),
        width = 1920,
        height = 1080,
        durationMillis = if (isVideo) 12_000L else null,
        isVideo = isVideo,
    )
}
