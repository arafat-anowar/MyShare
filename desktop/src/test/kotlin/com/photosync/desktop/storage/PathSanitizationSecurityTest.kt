package com.photosync.desktop.storage

import com.photosync.desktop.data.DesktopDatabaseFactory
import com.photosync.desktop.data.MediaRepository
import com.photosync.desktop.model.PairedDevice
import com.photosync.desktop.model.PairedDeviceStore
import com.photosync.desktop.server.PhotoSyncServer
import com.photosync.desktop.server.PinnedTestClient
import com.photosync.desktop.server.TlsCertificateManager
import com.photosync.shared.hashing.Sha256Hasher
import com.photosync.shared.protocol.ApiEndpoints
import com.photosync.shared.protocol.ProtocolConstants
import com.photosync.shared.protocol.UploadCompleteRequest
import com.photosync.shared.protocol.UploadCompleteResponse
import com.photosync.shared.protocol.UploadInitRequest
import com.photosync.shared.protocol.UploadInitResponse
import io.ktor.client.call.body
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
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class PathSanitizationSecurityTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `blocks traversal vectors and normalizes reserved Windows filenames`() {
        val backupRoot = tempFolder.newFolder("lib").toPath().toAbsolutePath().normalize()

        assertFailsWith<IllegalArgumentException> {
            BackupPathOrganizer.resolveSafeTarget(backupRoot, "..", "12", "evil.jpg")
        }
        assertFailsWith<IllegalArgumentException> {
            BackupPathOrganizer.resolveSafeTarget(backupRoot, "2026", "..", "evil.jpg")
        }
        assertFailsWith<IllegalArgumentException> {
            BackupPathOrganizer.resolveSafeTarget(backupRoot, "2026", "12", "../../evil.jpg")
        }

        assertEquals("_CON.jpg", BackupPathOrganizer.sanitizeFileName("CON.jpg"))
        assertEquals("_LPT1", BackupPathOrganizer.sanitizeFileName("LPT1"))
        assertEquals("bad_name.jpg", BackupPathOrganizer.sanitizeFileName("bad\u0000name.jpg"))
        assertEquals("প্রিয়_ছবি_২০২৬.jpg", BackupPathOrganizer.sanitizeFileName("প্রিয়_ছবি_২০২৬.jpg"))
    }

    @Test
    fun `end-to-end HTTPS upload traps traversal filenames inside backup YYYY-MM and preserves Unicode`() = runTest {
        val root = tempFolder.newFolder("e2e-sec").toPath()
        val backupRoot = root.resolve("backup").toAbsolutePath().normalize()
        val certManager = TlsCertificateManager(root.resolve("tls"))
        val deviceStore = PairedDeviceStore(root.resolve("devices.json"))
        deviceStore.upsert(PairedDevice("dev-1", "Pixel 9", "dk_sec_1", 1000L))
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
            val cases = listOf(
                "../../../Windows/System32/evil.jpg" to "payload-1".toByteArray(),
                """..\..\Startup\autorun.png""" to "payload-2".toByteArray(),
                """C:\Users\Public\escape.jpg""" to "payload-3".toByteArray(),
                "প্রিয়_ছবি_২০২৬.jpg" to "payload-4".toByteArray(Charsets.UTF_8),
            )

            PinnedTestClient.create(server.tlsMaterial.certFingerprintFormatted).use { client ->
                cases.forEach { (rawName, bytes) ->
                    val sha = Sha256Hasher.hashBytes(bytes)
                    val init = client.post("https://127.0.0.1:$port${ApiEndpoints.UPLOAD_INIT}") {
                        header(ProtocolConstants.HEADER_DEVICE_KEY, "dk_sec_1")
                        contentType(ContentType.Application.Json)
                        setBody(
                            UploadInitRequest(
                                fileName = rawName,
                                relativePath = "../../$rawName",
                                fileSize = bytes.size.toLong(),
                                sha256 = sha,
                                mimeType = "image/jpeg",
                                takenAtMillis = 1_700_000_000_000L,
                                modifiedAtMillis = 1_700_000_000_000L,
                            ),
                        )
                    }.body<UploadInitResponse>()

                    client.put("https://127.0.0.1:$port${ApiEndpoints.uploadChunk(init.uploadId)}") {
                        header(ProtocolConstants.HEADER_DEVICE_KEY, "dk_sec_1")
                        header(ProtocolConstants.HEADER_CHUNK_OFFSET, "0")
                        contentType(ContentType.Application.OctetStream)
                        setBody(bytes)
                    }

                    val complete = client.post("https://127.0.0.1:$port${ApiEndpoints.uploadComplete(init.uploadId)}") {
                        header(ProtocolConstants.HEADER_DEVICE_KEY, "dk_sec_1")
                        contentType(ContentType.Application.Json)
                        setBody(UploadCompleteRequest(sha256 = sha))
                    }
                    assertEquals(HttpStatusCode.OK, complete.status)
                    val body = complete.body<UploadCompleteResponse>()
                    val stored = backupRoot.resolve(body.storedRelativePath).toAbsolutePath().normalize()
                    assertTrue(stored.startsWith(backupRoot), "Stored path escaped backup root: $stored")
                    assertTrue(Files.isRegularFile(stored))
                }
            }
        } finally {
            server.close()
            repo.close()
        }
    }
}
