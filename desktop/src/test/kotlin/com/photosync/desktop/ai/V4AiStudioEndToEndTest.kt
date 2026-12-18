package com.photosync.desktop.ai

import com.photosync.desktop.data.DesktopDatabaseFactory
import com.photosync.desktop.data.MediaRepository
import com.photosync.desktop.editor.DrawStrokeLayer
import com.photosync.desktop.editor.NormalizedPoint
import com.photosync.desktop.editor.PhotoEditEngine
import com.photosync.desktop.model.MediaItemRecord
import com.photosync.desktop.model.PairedDevice
import com.photosync.desktop.model.PairedDeviceStore
import com.photosync.desktop.server.PhotoSyncServer
import com.photosync.desktop.server.PinnedTestClient
import com.photosync.desktop.server.TlsCertificateManager
import com.photosync.desktop.storage.FileHashing
import com.photosync.desktop.storage.ThumbnailGenerator
import com.photosync.shared.hashing.Sha256Hasher
import com.photosync.shared.protocol.AiCapabilitiesResponse
import com.photosync.shared.protocol.AiCreateJobRequest
import com.photosync.shared.protocol.AiJobStatusResponse
import com.photosync.shared.protocol.AiOperationType
import com.photosync.shared.protocol.AiRemoteJobStatus
import com.photosync.shared.protocol.ApiEndpoints
import com.photosync.shared.protocol.MediaListResponse
import com.photosync.shared.protocol.ProtocolConstants
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.readRawBytes
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.awt.Color
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.nio.file.Files
import java.time.ZoneOffset
import java.util.Base64
import javax.imageio.ImageIO
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class V4AiStudioEndToEndTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun samplePhoto(w: Int = 60, h: Int = 40): BufferedImage {
        val img = BufferedImage(w, h, BufferedImage.TYPE_INT_RGB)
        val g = img.createGraphics()
        g.color = Color(180, 190, 200)
        g.fillRect(0, 0, w, h)
        g.color = Color(210, 40, 40)
        g.fillRect(20, 12, 20, 16)
        g.dispose()
        return img
    }

    @Test
    fun `full V4 AI workflow runs upscale and masked erase over HTTPS, saves copy, and keeps original untouched`() = runTest {
        val root = tempFolder.newFolder("v4-e2e").toPath()
        val backupRoot = root.resolve("backup")
        val yearMonth = backupRoot.resolve("2026").resolve("08")
        Files.createDirectories(yearMonth)

        val origPath = yearMonth.resolve("portrait.png")
        Files.newOutputStream(origPath).use { ImageIO.write(samplePhoto(60, 40), "png", it) }
        val origBytes = Files.readAllBytes(origPath)
        val origSha = FileHashing.sha256(origPath)

        val repo = MediaRepository(DesktopDatabaseFactory.open(root.resolve("photosync.db")))
        val thumbs = ThumbnailGenerator(cacheDir = root.resolve("thumbs"))
        val deviceStore = PairedDeviceStore(root.resolve("devices.json"))
        deviceStore.upsert(PairedDevice("phone-1", "Pixel 9", "dk_v4_1", 1000L))
        val certManager = TlsCertificateManager(root.resolve("tls"))
        val aiWorker = AiWorkerManager(
            workspaceDir = root.resolve("ai-work"),
            executor = LocalAiImageProcessor(),
        )

        val ts = 1_786_000_000_000L
        repo.saveMedia(
            MediaItemRecord(
                id = "orig-v4",
                fileName = "portrait.png",
                relativePath = "2026/08/portrait.png",
                mimeType = "image/png",
                sizeBytes = origBytes.size.toLong(),
                sha256 = origSha,
                takenAtMillis = ts,
                modifiedAtMillis = ts,
                deviceId = "phone-1",
                storedFilePath = origPath.toString(),
                createdAtMillis = ts,
            ),
            albumName = "Camera",
        )

        val server = PhotoSyncServer(
            host = "127.0.0.1",
            requestedPort = 0,
            serverName = "V4-PC",
            tlsCertificateManager = certManager,
            deviceStore = deviceStore,
            mediaRepository = repo,
            thumbnailGenerator = thumbs,
            aiWorkerManager = aiWorker,
        )
        val port = server.start()

        try {
            PinnedTestClient.create(server.tlsMaterial.certFingerprintFormatted).use { client ->
                val caps = client.get("https://127.0.0.1:$port${ApiEndpoints.AI_CAPABILITIES}") {
                    header(ProtocolConstants.HEADER_DEVICE_KEY, "dk_v4_1")
                }.body<AiCapabilitiesResponse>()
                assertTrue(AiOperationType.UPSCALE_2X in caps.supportedOperations)
                assertTrue(AiOperationType.ERASE_OBJECT in caps.supportedOperations)

                // Run real 2x upscale
                val upscaleJob = client.post("https://127.0.0.1:$port${ApiEndpoints.AI_JOBS}") {
                    header(ProtocolConstants.HEADER_DEVICE_KEY, "dk_v4_1")
                    contentType(ContentType.Application.Json)
                    setBody(
                        AiCreateJobRequest(
                            operation = AiOperationType.UPSCALE_2X,
                            fileName = "portrait.png",
                            imageBase64 = Base64.getEncoder().encodeToString(origBytes),
                            imageSha256 = origSha,
                        ),
                    )
                }.body<AiJobStatusResponse>()

                var status = upscaleJob
                var tries = 0
                while (!status.status.isTerminal && tries < 150) {
                    delay(20L)
                    status = client.get("https://127.0.0.1:$port${ApiEndpoints.aiJobStatus(upscaleJob.jobId)}") {
                        header(ProtocolConstants.HEADER_DEVICE_KEY, "dk_v4_1")
                    }.body()
                    tries++
                }
                assertEquals(AiRemoteJobStatus.COMPLETED, status.status)

                val upscaledBytes = client.get("https://127.0.0.1:$port${ApiEndpoints.aiJobResult(upscaleJob.jobId)}") {
                    header(ProtocolConstants.HEADER_DEVICE_KEY, "dk_v4_1")
                }.readRawBytes()
                assertEquals(status.resultSha256, Sha256Hasher.hashBytes(upscaledBytes))
                val upscaledImg = ByteArrayInputStream(upscaledBytes).use { ImageIO.read(it) }
                assertEquals(120, upscaledImg.width)
                assertEquals(80, upscaledImg.height)

                // Run masked Erase Object and save copy into PC library
                val maskBytes = LocalAiImageProcessor.encodeMaskPngFromStrokes(
                    width = 60,
                    height = 40,
                    strokes = listOf(
                        DrawStrokeLayer(
                            id = "s1",
                            points = listOf(NormalizedPoint(0.5f, 0.5f)),
                            colorArgb = 0xFFFFFFFF.toInt(),
                            widthFraction = 0.4f,
                        ),
                    ),
                )
                val eraseJob = client.post("https://127.0.0.1:$port${ApiEndpoints.AI_JOBS}") {
                    header(ProtocolConstants.HEADER_DEVICE_KEY, "dk_v4_1")
                    contentType(ContentType.Application.Json)
                    setBody(
                        AiCreateJobRequest(
                            operation = AiOperationType.ERASE_OBJECT,
                            fileName = "portrait.png",
                            imageBase64 = Base64.getEncoder().encodeToString(origBytes),
                            imageSha256 = origSha,
                            maskPngBase64 = Base64.getEncoder().encodeToString(maskBytes),
                        ),
                    )
                }.body<AiJobStatusResponse>()

                var eraseStatus = eraseJob
                var eTries = 0
                while (!eraseStatus.status.isTerminal && eTries < 150) {
                    delay(20L)
                    eraseStatus = client.get("https://127.0.0.1:$port${ApiEndpoints.aiJobStatus(eraseJob.jobId)}") {
                        header(ProtocolConstants.HEADER_DEVICE_KEY, "dk_v4_1")
                    }.body()
                    eTries++
                }
                assertEquals(AiRemoteJobStatus.COMPLETED, eraseStatus.status)

                val eraseBytes = client.get("https://127.0.0.1:$port${ApiEndpoints.aiJobResult(eraseJob.jobId)}") {
                    header(ProtocolConstants.HEADER_DEVICE_KEY, "dk_v4_1")
                }.readRawBytes()

                val sourceItem = repo.listLibraryMedia().single()
                val savedAiCopy = PhotoEditEngine.saveEncodedBytesAsCopy(
                    sourceItem = sourceItem,
                    encodedBytes = eraseBytes,
                    mimeType = "image/png",
                    suffixTag = "ai_erase",
                    backupRoot = backupRoot,
                    mediaRepository = repo,
                    thumbnailGenerator = thumbs,
                    zoneId = ZoneOffset.UTC,
                )

                // Original stays untouched and both items exist in /media
                assertContentEquals(origBytes, Files.readAllBytes(origPath))
                assertEquals("portrait_ai_erase.png", savedAiCopy.record.fileName)
                val remoteMedia = client.get("https://127.0.0.1:$port${ApiEndpoints.MEDIA}") {
                    header(ProtocolConstants.HEADER_DEVICE_KEY, "dk_v4_1")
                }.body<MediaListResponse>().items
                assertEquals(2, remoteMedia.size)

                // Paused worker rejects new remote jobs cleanly with 403
                aiWorker.setAcceptingJobs(false)
                val pausedResponse = client.post("https://127.0.0.1:$port${ApiEndpoints.AI_JOBS}") {
                    header(ProtocolConstants.HEADER_DEVICE_KEY, "dk_v4_1")
                    contentType(ContentType.Application.Json)
                    setBody(
                        AiCreateJobRequest(
                            operation = AiOperationType.ENHANCE,
                            fileName = "portrait.png",
                            imageBase64 = Base64.getEncoder().encodeToString(origBytes),
                            imageSha256 = origSha,
                        ),
                    )
                }
                assertEquals(HttpStatusCode.Forbidden, pausedResponse.status)
            }
        } finally {
            server.close()
            aiWorker.close()
            repo.close()
        }
    }
}
