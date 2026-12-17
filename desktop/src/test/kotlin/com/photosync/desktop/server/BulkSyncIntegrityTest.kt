package com.photosync.desktop.server

import com.photosync.desktop.data.DesktopDatabaseFactory
import com.photosync.desktop.data.MediaRepository
import com.photosync.desktop.model.PairedDevice
import com.photosync.desktop.model.PairedDeviceStore
import com.photosync.desktop.storage.FileHashing
import com.photosync.desktop.storage.ThumbnailGenerator
import com.photosync.desktop.storage.UploadSessionManager
import com.photosync.shared.hashing.Sha256Hasher
import com.photosync.shared.protocol.ApiEndpoints
import com.photosync.shared.protocol.FilesCheckRequest
import com.photosync.shared.protocol.FilesCheckResponse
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
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.nio.file.Files
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes

class BulkSyncIntegrityTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `1050-file HTTPS bulk sync finishes with none missing or corrupted`() = runTest(timeout = 3.minutes) {
        val root = tempFolder.newFolder("bulk-1050").toPath()
        val backupRoot = root.resolve("backup")
        val certManager = TlsCertificateManager(root.resolve("tls"))
        val deviceStore = PairedDeviceStore(root.resolve("devices.json"))
        deviceStore.upsert(PairedDevice("dev-1", "Pixel 9", "dk_bulk_1", 1000L))
        val repo = MediaRepository(DesktopDatabaseFactory.open(root.resolve("photosync.db")))
        val sessionManager = UploadSessionManager(
            backupRootProvider = { backupRoot },
            mediaRepository = repo,
            thumbnailGenerator = ThumbnailGenerator(cacheDir = root.resolve("thumbs")),
        )
        val server = PhotoSyncServer(
            host = "127.0.0.1",
            requestedPort = 0,
            serverName = "Test-PC",
            tlsCertificateManager = certManager,
            deviceStore = deviceStore,
            mediaRepository = repo,
            uploadSessionManager = sessionManager,
        )
        val port = server.start()
        try {
            val totalFiles = 1050
            val expectedItems = (1..totalFiles).map { index ->
                val content = "PhotoSync-v1.0-bulk-item-$index".toByteArray(Charsets.UTF_8)
                val sha = Sha256Hasher.hashBytes(content)
                Triple("IMG_%04d.jpg".format(index), content, sha)
            }

            PinnedTestClient.create(server.tlsMaterial.certFingerprintFormatted).use { client ->
                expectedItems.forEachIndexed { idx, (fileName, bytes, sha) ->
                    val ts = 1_700_000_000_000L + idx * 1000L
                    val init = client.post("https://127.0.0.1:$port${ApiEndpoints.UPLOAD_INIT}") {
                        header(ProtocolConstants.HEADER_DEVICE_KEY, "dk_bulk_1")
                        contentType(ContentType.Application.Json)
                        setBody(
                            UploadInitRequest(
                                fileName = fileName,
                                albumName = "Camera",
                                fileSize = bytes.size.toLong(),
                                sha256 = sha,
                                mimeType = "application/octet-stream",
                                takenAtMillis = ts,
                                modifiedAtMillis = ts,
                            ),
                        )
                    }.body<UploadInitResponse>()

                    val chunkRes = client.put("https://127.0.0.1:$port${ApiEndpoints.uploadChunk(init.uploadId)}") {
                        header(ProtocolConstants.HEADER_DEVICE_KEY, "dk_bulk_1")
                        header(ProtocolConstants.HEADER_CHUNK_OFFSET, "0")
                        contentType(ContentType.Application.OctetStream)
                        setBody(bytes)
                    }
                    assertEquals(HttpStatusCode.OK, chunkRes.status)

                    val completeRes = client.post("https://127.0.0.1:$port${ApiEndpoints.uploadComplete(init.uploadId)}") {
                        header(ProtocolConstants.HEADER_DEVICE_KEY, "dk_bulk_1")
                        contentType(ContentType.Application.Json)
                        setBody(UploadCompleteRequest(sha256 = sha))
                    }
                    assertEquals(HttpStatusCode.OK, completeRes.status)
                    val completed = completeRes.body<UploadCompleteResponse>()
                    assertEquals(sha, completed.sha256)
                }

                // Verify all 1,050 hashes are reported present by /files/check
                val allHashes = expectedItems.map { it.third }
                val missing = client.post("https://127.0.0.1:$port${ApiEndpoints.FILES_CHECK}") {
                    header(ProtocolConstants.HEADER_DEVICE_KEY, "dk_bulk_1")
                    contentType(ContentType.Application.Json)
                    setBody(FilesCheckRequest(hashes = allHashes))
                }.body<FilesCheckResponse>().missingHashes
                assertTrue(missing.isEmpty(), "Expected 0 missing hashes, found ${missing.size}")

                // Verify GET /media returns all 1,050 items and every file on disk matches its SHA-256
                val remoteMedia = client.get("https://127.0.0.1:$port${ApiEndpoints.MEDIA}") {
                    header(ProtocolConstants.HEADER_DEVICE_KEY, "dk_bulk_1")
                }.body<MediaListResponse>().items
                assertEquals(totalFiles, remoteMedia.size)

                remoteMedia.forEach { item ->
                    val storedPath = backupRoot.resolve(item.relativePath)
                    assertTrue(Files.isRegularFile(storedPath), "Missing file on disk: $storedPath")
                    assertTrue(FileHashing.verifyFile(storedPath, item.sha256), "Corrupted file on disk: $storedPath")
                }
            }
        } finally {
            server.close()
            repo.close()
        }
    }
}
