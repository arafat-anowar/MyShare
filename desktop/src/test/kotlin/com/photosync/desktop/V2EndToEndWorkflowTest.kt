package com.photosync.desktop

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import com.photosync.desktop.data.DesktopDatabaseFactory
import com.photosync.desktop.data.MediaRepository
import com.photosync.desktop.data.MediaSearchEngine
import com.photosync.desktop.data.MediaSearchFilter
import com.photosync.desktop.data.MediaTypeFilter
import com.photosync.desktop.data.SafeTrashManager
import com.photosync.desktop.model.PairedDevice
import com.photosync.desktop.model.PairedDeviceStore
import com.photosync.desktop.security.AppLockManager
import com.photosync.desktop.security.PinSetupResult
import com.photosync.desktop.security.UnlockResult
import com.photosync.desktop.server.PhotoSyncServer
import com.photosync.desktop.server.PinnedTestClient
import com.photosync.desktop.server.TlsCertificateManager
import com.photosync.desktop.storage.ThumbnailGenerator
import com.photosync.desktop.storage.UploadSessionManager
import com.photosync.desktop.ui.screens.AlbumGrouping
import com.photosync.desktop.ui.screens.AlbumKind
import com.photosync.desktop.ui.screens.DateGrouping
import com.photosync.desktop.ui.screens.PhotoLocationsOrganizer
import com.photosync.shared.hashing.Sha256Hasher
import com.photosync.shared.protocol.ApiEndpoints
import com.photosync.shared.protocol.MediaListResponse
import com.photosync.shared.protocol.ProtocolConstants
import com.photosync.shared.protocol.UploadCompleteRequest
import com.photosync.shared.protocol.UploadCompleteResponse
import com.photosync.shared.protocol.UploadInitRequest
import com.photosync.shared.protocol.UploadInitResponse
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.client.statement.readRawBytes
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class V2EndToEndWorkflowTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun buildJpegWithGps(
        latDms: Triple<Int, Int, Int>,
        lonDms: Triple<Int, Int, Int>,
    ): ByteArray {
        val tiff = ByteBuffer.allocate(220).order(ByteOrder.LITTLE_ENDIAN)
        tiff.put('I'.code.toByte()); tiff.put('I'.code.toByte())
        tiff.putShort(42)
        tiff.putInt(8)

        // IFD0: 1 entry (GPSInfoIFDPointer 0x8825 -> offset 32)
        tiff.position(8)
        tiff.putShort(1)
        tiff.putShort(0x8825.toShort()); tiff.putShort(4); tiff.putInt(1); tiff.putInt(32)
        tiff.putInt(0)

        // GPS IFD at 32: 4 entries
        tiff.position(32)
        tiff.putShort(4)
        tiff.putShort(1); tiff.putShort(2); tiff.putInt(2); tiff.put(byteArrayOf('N'.code.toByte(), 0, 0, 0))
        tiff.putShort(2); tiff.putShort(5); tiff.putInt(3); tiff.putInt(96)
        tiff.putShort(3); tiff.putShort(2); tiff.putInt(2); tiff.put(byteArrayOf('E'.code.toByte(), 0, 0, 0))
        tiff.putShort(4); tiff.putShort(5); tiff.putInt(3); tiff.putInt(120)
        tiff.putInt(0)

        tiff.position(96)
        tiff.putInt(latDms.first); tiff.putInt(1)
        tiff.putInt(latDms.second); tiff.putInt(1)
        tiff.putInt(latDms.third); tiff.putInt(1)

        tiff.position(120)
        tiff.putInt(lonDms.first); tiff.putInt(1)
        tiff.putInt(lonDms.second); tiff.putInt(1)
        tiff.putInt(lonDms.third); tiff.putInt(1)

        val tiffBytes = tiff.array()
        val app1Len = 2 + 6 + tiffBytes.size
        val out = ByteArrayOutputStream()
        out.write(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE1.toByte()))
        out.write((app1Len shr 8) and 0xFF)
        out.write(app1Len and 0xFF)
        out.write("Exif\u0000\u0000".toByteArray(Charsets.US_ASCII))
        out.write(tiffBytes)
        out.write(byteArrayOf(0xFF.toByte(), 0xD9.toByte()))
        return out.toByteArray()
    }

    @Test
    fun `migrates V1 schema all the way to V6 without losing existing data`() = runTest {
        val dbPath = tempFolder.newFolder("mig-v1-v6").toPath().resolve("legacy.db")
        val conn = BundledSQLiteDriver().open(dbPath.toString())
        try {
            conn.execSQL(
                """
                CREATE TABLE IF NOT EXISTS media_items (
                    id TEXT NOT NULL PRIMARY KEY,
                    fileName TEXT NOT NULL,
                    relativePath TEXT NOT NULL,
                    mimeType TEXT NOT NULL,
                    sizeBytes INTEGER NOT NULL,
                    sha256 TEXT NOT NULL,
                    takenAtMillis INTEGER,
                    modifiedAtMillis INTEGER NOT NULL,
                    deviceId TEXT NOT NULL,
                    storedFilePath TEXT NOT NULL,
                    createdAtMillis INTEGER NOT NULL,
                    albumName TEXT
                )
                """.trimIndent(),
            )
            conn.execSQL("CREATE INDEX IF NOT EXISTS index_media_items_sha256 ON media_items (sha256)")
            conn.execSQL("CREATE INDEX IF NOT EXISTS index_media_items_createdAtMillis ON media_items (createdAtMillis)")
            conn.execSQL(
                """
                CREATE TABLE IF NOT EXISTS sync_sessions (
                    id TEXT NOT NULL PRIMARY KEY,
                    deviceId TEXT NOT NULL,
                    deviceName TEXT NOT NULL,
                    startedAtMillis INTEGER NOT NULL,
                    finishedAtMillis INTEGER,
                    fileCount INTEGER NOT NULL,
                    totalBytes INTEGER NOT NULL,
                    status TEXT NOT NULL
                )
                """.trimIndent(),
            )
            conn.execSQL(
                """
                INSERT INTO media_items VALUES (
                    'legacy-1', 'FIRST.jpg', '2024/05/FIRST.jpg', 'image/jpeg', 10,
                    '${"a".repeat(64)}', 1000, 1000, 'pixel-8', 'C:/FIRST.jpg', 1000, 'Camera'
                )
                """.trimIndent(),
            )
            conn.execSQL("PRAGMA user_version = 1")
        } finally {
            conn.close()
        }

        val repo = MediaRepository(DesktopDatabaseFactory.open(dbPath))
        try {
            val loaded = repo.listLibraryMedia().single()
            assertEquals("legacy-1", loaded.record.id)
            assertFalse(loaded.isFavorite)
            assertFalse(loaded.isPrivate)
            assertEquals(null, loaded.latitude)
        } finally {
            repo.close()
        }
    }

    @Test
    fun `V2 full workflow covers multi-device sync, GPS extraction, search, albums, lock, trash, and restore download`() = runTest {
        val root = tempFolder.newFolder("v2-e2e").toPath()
        val backupRoot = root.resolve("backup")
        val certManager = TlsCertificateManager(root.resolve("tls"))
        val deviceStore = PairedDeviceStore(root.resolve("devices.json"))
        deviceStore.upsert(PairedDevice("phone-1", "Pixel 9 Pro", "dk_phone_1", 1000L))
        deviceStore.upsert(PairedDevice("phone-2", "Galaxy S25", "dk_phone_2", 2000L))

        val repo = MediaRepository(DesktopDatabaseFactory.open(root.resolve("photosync.db")))
        val thumbs = ThumbnailGenerator(cacheDir = root.resolve("thumbs"))
        val sessionManager = UploadSessionManager(
            backupRootProvider = { backupRoot },
            mediaRepository = repo,
            thumbnailGenerator = thumbs,
        )
        val trashManager = SafeTrashManager(repo, backupRootProvider = { backupRoot }, thumbnailGenerator = thumbs)
        val lockManager = AppLockManager(root.resolve("security").resolve("lock.properties"))

        val server = PhotoSyncServer(
            host = "127.0.0.1",
            requestedPort = 0,
            serverName = "V2-Test-PC",
            tlsCertificateManager = certManager,
            deviceStore = deviceStore,
            mediaRepository = repo,
            thumbnailGenerator = thumbs,
            uploadSessionManager = sessionManager,
        )
        val port = server.start()

        try {
            val photoBytes = buildJpegWithGps(Triple(48, 51, 24), Triple(2, 21, 7)) // Paris
            val photoSha = Sha256Hasher.hashBytes(photoBytes)
            val videoBytes = "MP4-VIDEO-BYTES-123".toByteArray(Charsets.UTF_8)
            val videoSha = Sha256Hasher.hashBytes(videoBytes)

            lateinit var uploadedPhotoId: String
            lateinit var uploadedVideoId: String

            PinnedTestClient.create(server.tlsMaterial.certFingerprintFormatted).use { client ->
                // Upload photo from phone-1 (Paris GPS)
                val init1 = client.post("https://127.0.0.1:$port${ApiEndpoints.UPLOAD_INIT}") {
                    header(ProtocolConstants.HEADER_DEVICE_KEY, "dk_phone_1")
                    contentType(ContentType.Application.Json)
                    setBody(
                        UploadInitRequest(
                            fileName = "eiffel.jpg",
                            albumName = "Trips",
                            fileSize = photoBytes.size.toLong(),
                            sha256 = photoSha,
                            mimeType = "image/jpeg",
                            takenAtMillis = 1_750_000_000_000L,
                            modifiedAtMillis = 1_750_000_000_000L,
                        ),
                    )
                }.body<UploadInitResponse>()
                client.put("https://127.0.0.1:$port${ApiEndpoints.uploadChunk(init1.uploadId)}") {
                    header(ProtocolConstants.HEADER_DEVICE_KEY, "dk_phone_1")
                    header(ProtocolConstants.HEADER_CHUNK_OFFSET, "0")
                    contentType(ContentType.Application.OctetStream)
                    setBody(photoBytes)
                }
                uploadedPhotoId = client.post("https://127.0.0.1:$port${ApiEndpoints.uploadComplete(init1.uploadId)}") {
                    header(ProtocolConstants.HEADER_DEVICE_KEY, "dk_phone_1")
                    contentType(ContentType.Application.Json)
                    setBody(UploadCompleteRequest(sha256 = photoSha))
                }.body<UploadCompleteResponse>().mediaId

                // Upload video from phone-2
                val init2 = client.post("https://127.0.0.1:$port${ApiEndpoints.UPLOAD_INIT}") {
                    header(ProtocolConstants.HEADER_DEVICE_KEY, "dk_phone_2")
                    contentType(ContentType.Application.Json)
                    setBody(
                        UploadInitRequest(
                            fileName = "clip.mp4",
                            albumName = "Camera",
                            fileSize = videoBytes.size.toLong(),
                            sha256 = videoSha,
                            mimeType = "video/mp4",
                            takenAtMillis = 1_760_000_000_000L,
                            modifiedAtMillis = 1_760_000_000_000L,
                        ),
                    )
                }.body<UploadInitResponse>()
                client.put("https://127.0.0.1:$port${ApiEndpoints.uploadChunk(init2.uploadId)}") {
                    header(ProtocolConstants.HEADER_DEVICE_KEY, "dk_phone_2")
                    header(ProtocolConstants.HEADER_CHUNK_OFFSET, "0")
                    contentType(ContentType.Application.OctetStream)
                    setBody(videoBytes)
                }
                uploadedVideoId = client.post("https://127.0.0.1:$port${ApiEndpoints.uploadComplete(init2.uploadId)}") {
                    header(ProtocolConstants.HEADER_DEVICE_KEY, "dk_phone_2")
                    contentType(ContentType.Application.Json)
                    setBody(UploadCompleteRequest(sha256 = videoSha))
                }.body<UploadCompleteResponse>().mediaId

                val library = repo.listLibraryMedia()
                assertEquals(2, library.size)

                // Search filters + multi-device counts + timeline + map clusters
                val photoItem = library.first { it.record.id == uploadedPhotoId }
                assertNotNull(photoItem.latitude)
                assertEquals(48.8567, photoItem.latitude!!, 0.01)
                assertEquals(2.3519, photoItem.longitude!!, 0.01)

                val deviceNames = deviceStore.listAll().associate { it.deviceId to it.deviceName }
                val filteredByPhone1 = MediaSearchEngine.filter(
                    items = library,
                    filter = MediaSearchFilter(
                        query = "pixel",
                        mediaType = MediaTypeFilter.PHOTOS,
                        deviceId = "phone-1",
                    ),
                    deviceNamesById = deviceNames,
                )
                assertEquals(listOf(uploadedPhotoId), filteredByPhone1.map { it.record.id })
                assertEquals(1, MediaSearchEngine.countItemsByDevice(library)["phone-1"])
                assertEquals(1, MediaSearchEngine.countItemsByDevice(library)["phone-2"])
                assertTrue(DateGrouping.buildTimelineBuckets(DateGrouping.groupByDate(library)).isNotEmpty())
                assertEquals(1, PhotoLocationsOrganizer.clusterByLocation(library).size)

                // Favorites + Custom albums + Private folder gating + AppLock
                repo.setFavorite(uploadedPhotoId, true)
                val europeAlbum = repo.createCustomAlbum("Europe", listOf(uploadedPhotoId))
                assertIs<PinSetupResult.Success>(lockManager.setPin("2580"))
                repo.setPrivateBatch(listOf(uploadedPhotoId), isPrivate = true)

                // Hidden item stays out of public library until unhidden
                assertEquals(listOf(uploadedVideoId), repo.listLibraryMedia().map { it.record.id })
                lockManager.lockNow()
                assertTrue(lockManager.state.value.isAppLocked)
                assertIs<UnlockResult.Unlocked>(lockManager.unlockApp("2580"))

                val cards = AlbumGrouping.buildAllAlbumCards(
                    mediaItems = repo.listLibraryMedia(),
                    customAlbums = repo.listCustomAlbums(),
                    privateItems = repo.listPrivateMedia(),
                    privateLocked = false,
                )
                assertEquals(listOf(uploadedPhotoId), cards.first { it.kind == AlbumKind.PRIVATE }.items.map { it.record.id })
                assertEquals(europeAlbum.name, cards.first { it.kind == AlbumKind.CUSTOM }.name)

                repo.setPrivateBatch(listOf(uploadedPhotoId), isPrivate = false)

                // Trash -> restores cleanly, download endpoint returns exact bytes when active & 404 when trashed
                assertEquals(1, trashManager.moveToTrash(listOf(uploadedPhotoId)))
                val trashedDownload = client.get("https://127.0.0.1:$port${ApiEndpoints.mediaDownload(uploadedPhotoId)}") {
                    header(ProtocolConstants.HEADER_DEVICE_KEY, "dk_phone_1")
                }
                assertEquals(HttpStatusCode.NotFound, trashedDownload.status)

                assertEquals(1, trashManager.restoreFromTrash(listOf(uploadedPhotoId)))
                val restoredDownload = client.get("https://127.0.0.1:$port${ApiEndpoints.mediaDownload(uploadedPhotoId)}") {
                    header(ProtocolConstants.HEADER_DEVICE_KEY, "dk_phone_1")
                }
                assertEquals(HttpStatusCode.OK, restoredDownload.status)
                assertContentEquals(photoBytes, restoredDownload.readRawBytes())

                val listed = client.get("https://127.0.0.1:$port${ApiEndpoints.MEDIA}") {
                    header(ProtocolConstants.HEADER_DEVICE_KEY, "dk_phone_2")
                }.body<MediaListResponse>()
                assertEquals(2, listed.items.size)
            }
        } finally {
            server.close()
            repo.close()
        }
    }
}
