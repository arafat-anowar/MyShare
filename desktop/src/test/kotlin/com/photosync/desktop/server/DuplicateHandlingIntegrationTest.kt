package com.photosync.desktop.server

import com.photosync.desktop.data.DesktopDatabaseFactory
import com.photosync.desktop.data.MediaRepository
import com.photosync.desktop.model.PairedDevice
import com.photosync.desktop.model.PairedDeviceStore
import com.photosync.desktop.storage.ThumbnailGenerator
import com.photosync.desktop.storage.UploadSessionManager
import com.photosync.shared.hashing.Sha256Hasher
import com.photosync.shared.protocol.ApiEndpoints
import com.photosync.shared.protocol.FilesCheckRequest
import com.photosync.shared.protocol.FilesCheckResponse
import com.photosync.shared.protocol.ProtocolConstants
import com.photosync.shared.protocol.UploadCompleteRequest
import com.photosync.shared.protocol.UploadCompleteResponse
import com.photosync.shared.protocol.UploadInitRequest
import com.photosync.shared.protocol.UploadInitResponse
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.contentType
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.nio.file.Files
import java.time.ZoneOffset
import java.time.ZonedDateTime
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DuplicateHandlingIntegrationTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `skips identical SHA-256 duplicates, renames same-name distinct content, and re-syncs deleted PC files`() = runTest {
        val root = tempFolder.newFolder("dups").toPath()
        val backupRoot = root.resolve("backup")
        val certManager = TlsCertificateManager(root.resolve("tls"))
        val deviceStore = PairedDeviceStore(root.resolve("devices.json"))
        deviceStore.upsert(PairedDevice("dev-1", "Pixel 9", "dk_dup_1", 1000L))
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
            val timestamp = ZonedDateTime.of(2026, 6, 15, 12, 0, 0, 0, ZoneOffset.UTC)
                .toInstant().toEpochMilli()
            val bytesA = "Original photo A".toByteArray()
            val shaA = Sha256Hasher.hashBytes(bytesA)
            val bytesB = "Different photo B with same filename".toByteArray()
            val shaB = Sha256Hasher.hashBytes(bytesB)

            PinnedTestClient.create(server.tlsMaterial.certFingerprintFormatted).use { client ->
                // 1. First upload succeeds
                val compA = uploadSingle(client, port, "dk_dup_1", "IMG_100.jpg", bytesA, shaA, timestamp)

                // 2. files/check skips shaA and asks only for shaB
                val check = client.post("https://127.0.0.1:$port${ApiEndpoints.FILES_CHECK}") {
                    header(ProtocolConstants.HEADER_DEVICE_KEY, "dk_dup_1")
                    contentType(ContentType.Application.Json)
                    setBody(FilesCheckRequest(hashes = listOf(shaA.uppercase(), shaB)))
                }.body<FilesCheckResponse>()
                assertEquals(listOf(shaB), check.missingHashes)

                // 3. Re-initializing shaA reports alreadyExists = true
                val dupInit = client.post("https://127.0.0.1:$port${ApiEndpoints.UPLOAD_INIT}") {
                    header(ProtocolConstants.HEADER_DEVICE_KEY, "dk_dup_1")
                    contentType(ContentType.Application.Json)
                    setBody(
                        UploadInitRequest(
                            fileName = "IMG_100_copy.jpg",
                            fileSize = bytesA.size.toLong(),
                            sha256 = shaA,
                            mimeType = "image/jpeg",
                            takenAtMillis = timestamp,
                            modifiedAtMillis = timestamp,
                        ),
                    )
                }.body<UploadInitResponse>()
                assertTrue(dupInit.alreadyExists)
                assertEquals(compA.mediaId, dupInit.uploadId)

                // 4. Different content with same filename IMG_100.jpg is renamed without overwriting A
                val compB = uploadSingle(client, port, "dk_dup_1", "IMG_100.jpg", bytesB, shaB, timestamp)
                val pathA = backupRoot.resolve(compA.storedRelativePath)
                val pathB = backupRoot.resolve(compB.storedRelativePath)
                assertTrue(pathB.fileName.toString().contains("(1)"))
                assertContentEquals(bytesA, Files.readAllBytes(pathA))
                assertContentEquals(bytesB, Files.readAllBytes(pathB))

                // 5. Deleting pathA from PC disk causes files/check & upload/init to treat shaA as missing again
                Files.delete(pathA)
                val checkAfterDelete = client.post("https://127.0.0.1:$port${ApiEndpoints.FILES_CHECK}") {
                    header(ProtocolConstants.HEADER_DEVICE_KEY, "dk_dup_1")
                    contentType(ContentType.Application.Json)
                    setBody(FilesCheckRequest(hashes = listOf(shaA, shaB)))
                }.body<FilesCheckResponse>()
                assertEquals(listOf(shaA), checkAfterDelete.missingHashes)

                val initAfterDelete = client.post("https://127.0.0.1:$port${ApiEndpoints.UPLOAD_INIT}") {
                    header(ProtocolConstants.HEADER_DEVICE_KEY, "dk_dup_1")
                    contentType(ContentType.Application.Json)
                    setBody(
                        UploadInitRequest(
                            fileName = "IMG_100.jpg",
                            fileSize = bytesA.size.toLong(),
                            sha256 = shaA,
                            mimeType = "image/jpeg",
                            takenAtMillis = timestamp,
                            modifiedAtMillis = timestamp,
                        ),
                    )
                }.body<UploadInitResponse>()
                assertFalse(initAfterDelete.alreadyExists)
            }
        } finally {
            server.close()
            repo.close()
        }
    }

    private suspend fun uploadSingle(
        client: HttpClient,
        port: Int,
        deviceKey: String,
        fileName: String,
        bytes: ByteArray,
        sha256: String,
        timestampMillis: Long,
    ): UploadCompleteResponse {
        val init = client.post("https://127.0.0.1:$port${ApiEndpoints.UPLOAD_INIT}") {
            header(ProtocolConstants.HEADER_DEVICE_KEY, deviceKey)
            contentType(ContentType.Application.Json)
            setBody(
                UploadInitRequest(
                    fileName = fileName,
                    fileSize = bytes.size.toLong(),
                    sha256 = sha256,
                    mimeType = "image/jpeg",
                    takenAtMillis = timestampMillis,
                    modifiedAtMillis = timestampMillis,
                ),
            )
        }.body<UploadInitResponse>()

        client.put("https://127.0.0.1:$port${ApiEndpoints.uploadChunk(init.uploadId)}") {
            header(ProtocolConstants.HEADER_DEVICE_KEY, deviceKey)
            header(ProtocolConstants.HEADER_CHUNK_OFFSET, "0")
            contentType(ContentType.Application.OctetStream)
            setBody(bytes)
        }

        return client.post("https://127.0.0.1:$port${ApiEndpoints.uploadComplete(init.uploadId)}") {
            header(ProtocolConstants.HEADER_DEVICE_KEY, deviceKey)
            contentType(ContentType.Application.Json)
            setBody(UploadCompleteRequest(sha256 = sha256))
        }.body()
    }
}
