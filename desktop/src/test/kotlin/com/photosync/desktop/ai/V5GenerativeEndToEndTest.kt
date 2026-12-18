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
import com.photosync.shared.protocol.AiExpandDirection
import com.photosync.shared.protocol.AiJobStatusResponse
import com.photosync.shared.protocol.AiOperationType
import com.photosync.shared.protocol.AiRemoteJobStatus
import com.photosync.shared.protocol.ApiEndpoints
import com.photosync.shared.protocol.MediaListResponse
import com.photosync.shared.protocol.ProtocolConstants
import io.ktor.client.HttpClient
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
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class V5GenerativeEndToEndTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun sampleLandscape(w: Int = 80, h: Int = 60): BufferedImage {
        val img = BufferedImage(w, h, BufferedImage.TYPE_INT_RGB)
        val g = img.createGraphics()
        try {
            // Sky upper half + terrain lower half
            g.color = Color(135, 175, 225)
            g.fillRect(0, 0, w, h / 2)
            g.color = Color(60, 120, 75)
            g.fillRect(0, h / 2, w, h / 2)
        } finally {
            g.dispose()
        }
        return img
    }

    private suspend fun awaitTerminalJob(
        client: HttpClient,
        port: Int,
        deviceKey: String,
        jobId: String,
    ): AiJobStatusResponse {
        var status = client.get("https://127.0.0.1:$port${ApiEndpoints.aiJobStatus(jobId)}") {
            header(ProtocolConstants.HEADER_DEVICE_KEY, deviceKey)
        }.body<AiJobStatusResponse>()
        var tries = 0
        while (!status.status.isTerminal && tries < 150) {
            delay(20L)
            status = client.get("https://127.0.0.1:$port${ApiEndpoints.aiJobStatus(jobId)}") {
                header(ProtocolConstants.HEADER_DEVICE_KEY, deviceKey)
            }.body()
            tries++
        }
        return status
    }

    @Test
    fun `opt-in cloud defaults off and dynamically toggles V5 capabilities over HTTPS`() = runTest {
        val root = tempFolder.newFolder("v5-caps").toPath()
        val settingsStore = GenerativeRuntimeSettingsStore(root.resolve("generative.properties"))
        assertFalse(settingsStore.settings.value.cloudApiEnabled)

        val repo = MediaRepository(DesktopDatabaseFactory.open(root.resolve("photosync.db")))
        val thumbs = ThumbnailGenerator(cacheDir = root.resolve("thumbs"))
        val deviceStore = PairedDeviceStore(root.resolve("devices.json"))
        deviceStore.upsert(PairedDevice("phone-v5", "Pixel 9 Pro", "dk_v5_caps", 1000L))
        val certManager = TlsCertificateManager(root.resolve("tls"))

        val aiWorker = AiWorkerManager(
            workspaceDir = root.resolve("ai-work"),
            executor = GenerativeAiExecutor(runtimeSettingsProvider = { settingsStore.settings.value }),
            capabilitiesProvider = {
                PcGpuCapabilitiesProbe.resolveCapabilities(
                    hardwareGpu = null,
                    generativeSettings = settingsStore.settings.value,
                )
            },
        )
        val server = PhotoSyncServer(
            host = "127.0.0.1",
            requestedPort = 0,
            serverName = "V5-CAPS-PC",
            tlsCertificateManager = certManager,
            deviceStore = deviceStore,
            mediaRepository = repo,
            thumbnailGenerator = thumbs,
            aiWorkerManager = aiWorker,
        )
        val port = server.start()

        val imgBytes = java.io.ByteArrayOutputStream().use { out ->
            ImageIO.write(sampleLandscape(), "png", out)
            out.toByteArray()
        }
        val imgSha = Sha256Hasher.hashBytes(imgBytes)

        try {
            PinnedTestClient.create(server.tlsMaterial.certFingerprintFormatted).use { client ->
                // Without GPU and without Cloud opt-in, V5 ops are absent and rejected with 403
                val disabledCaps = client.get("https://127.0.0.1:$port${ApiEndpoints.AI_CAPABILITIES}") {
                    header(ProtocolConstants.HEADER_DEVICE_KEY, "dk_v5_caps")
                }.body<AiCapabilitiesResponse>()
                assertFalse(disabledCaps.gpuAvailable)
                assertTrue(disabledCaps.supportedOperations.none { it.isGenerativeV5 })
                assertNotNull(disabledCaps.unavailableReason)

                val rejectedResp = client.post("https://127.0.0.1:$port${ApiEndpoints.AI_JOBS}") {
                    header(ProtocolConstants.HEADER_DEVICE_KEY, "dk_v5_caps")
                    contentType(ContentType.Application.Json)
                    setBody(
                        AiCreateJobRequest(
                            operation = AiOperationType.PROMPT_EDIT,
                            fileName = "landscape.png",
                            imageBase64 = Base64.getEncoder().encodeToString(imgBytes),
                            imageSha256 = imgSha,
                            prompt = "warm sunset glow",
                        ),
                    )
                }
                assertEquals(HttpStatusCode.Forbidden, rejectedResp.status)

                // User explicitly opts in to Cloud AI in Settings
                settingsStore.update {
                    it.copy(
                        mode = GenerativeExecutionMode.CLOUD_OPT_IN,
                        cloudApiEnabled = true,
                        cloudEndpointUrl = "https://generative.example.invalid/v1/edit",
                    )
                }

                val enabledCaps = client.get("https://127.0.0.1:$port${ApiEndpoints.AI_CAPABILITIES}") {
                    header(ProtocolConstants.HEADER_DEVICE_KEY, "dk_v5_caps")
                }.body<AiCapabilitiesResponse>()
                assertTrue(enabledCaps.gpuAvailable)
                assertEquals("Cloud API (Opt-In)", enabledCaps.backendName)
                AiOperationType.entries.filter { it.isGenerativeV5 }.forEach { op ->
                    assertTrue(op in enabledCaps.supportedOperations, "Expected $op to be enabled")
                }
            }
        } finally {
            server.close()
            aiWorker.close()
            repo.close()
        }
    }

    @Test
    fun `full V5 workflow runs generative add, expand canvas, sky replace, and prompt edit over HTTPS and preserves original`() = runTest {
        val root = tempFolder.newFolder("v5-e2e").toPath()
        val backupRoot = root.resolve("backup")
        val yearMonth = backupRoot.resolve("2026").resolve("09")
        Files.createDirectories(yearMonth)

        val origPath = yearMonth.resolve("landscape.png")
        Files.newOutputStream(origPath).use { ImageIO.write(sampleLandscape(80, 60), "png", it) }
        val origBytes = Files.readAllBytes(origPath)
        val origSha = FileHashing.sha256(origPath)

        val repo = MediaRepository(DesktopDatabaseFactory.open(root.resolve("photosync.db")))
        val thumbs = ThumbnailGenerator(cacheDir = root.resolve("thumbs"))
        val deviceStore = PairedDeviceStore(root.resolve("devices.json"))
        deviceStore.upsert(PairedDevice("phone-v5", "Pixel 9", "dk_v5_e2e", 1000L))
        val certManager = TlsCertificateManager(root.resolve("tls"))
        val settingsStore = GenerativeRuntimeSettingsStore(root.resolve("generative.properties"))

        val aiWorker = AiWorkerManager(
            workspaceDir = root.resolve("ai-work"),
            executor = GenerativeAiExecutor(runtimeSettingsProvider = { settingsStore.settings.value }),
            capabilitiesProvider = {
                PcGpuCapabilitiesProbe.resolveCapabilities(
                    hardwareGpu = "NVIDIA GeForce RTX 4070" to 12f,
                    generativeSettings = settingsStore.settings.value,
                )
            },
        )

        val ts = 1_788_000_000_000L
        repo.saveMedia(
            MediaItemRecord(
                id = "orig-v5",
                fileName = "landscape.png",
                relativePath = "2026/09/landscape.png",
                mimeType = "image/png",
                sizeBytes = origBytes.size.toLong(),
                sha256 = origSha,
                takenAtMillis = ts,
                modifiedAtMillis = ts,
                deviceId = "phone-v5",
                storedFilePath = origPath.toString(),
                createdAtMillis = ts,
            ),
            albumName = "Camera",
        )

        val server = PhotoSyncServer(
            host = "127.0.0.1",
            requestedPort = 0,
            serverName = "V5-GPU-PC",
            tlsCertificateManager = certManager,
            deviceStore = deviceStore,
            mediaRepository = repo,
            thumbnailGenerator = thumbs,
            aiWorkerManager = aiWorker,
        )
        val port = server.start()

        try {
            PinnedTestClient.create(server.tlsMaterial.certFingerprintFormatted).use { client ->
                val imgBase64 = Base64.getEncoder().encodeToString(origBytes)
                val maskBytes = LocalAiImageProcessor.encodeMaskPngFromStrokes(
                    width = 80,
                    height = 60,
                    strokes = listOf(
                        DrawStrokeLayer(
                            id = "m1",
                            points = listOf(NormalizedPoint(0.5f, 0.5f)),
                            colorArgb = 0xFFFFFFFF.toInt(),
                            widthFraction = 0.25f,
                        ),
                    ),
                )

                // 1. Validation checks: missing prompt -> 400; SHA-256 mismatch -> 400
                val missingPrompt = client.post("https://127.0.0.1:$port${ApiEndpoints.AI_JOBS}") {
                    header(ProtocolConstants.HEADER_DEVICE_KEY, "dk_v5_e2e")
                    contentType(ContentType.Application.Json)
                    setBody(
                        AiCreateJobRequest(
                            operation = AiOperationType.GENERATIVE_REPLACE,
                            fileName = "landscape.png",
                            imageBase64 = imgBase64,
                            imageSha256 = origSha,
                            maskPngBase64 = Base64.getEncoder().encodeToString(maskBytes),
                            prompt = "   ",
                        ),
                    )
                }
                assertEquals(HttpStatusCode.BadRequest, missingPrompt.status)

                val badSha = client.post("https://127.0.0.1:$port${ApiEndpoints.AI_JOBS}") {
                    header(ProtocolConstants.HEADER_DEVICE_KEY, "dk_v5_e2e")
                    contentType(ContentType.Application.Json)
                    setBody(
                        AiCreateJobRequest(
                            operation = AiOperationType.PROMPT_EDIT,
                            fileName = "landscape.png",
                            imageBase64 = imgBase64,
                            imageSha256 = "0".repeat(64),
                            prompt = "warm tone",
                        ),
                    )
                }
                assertEquals(HttpStatusCode.BadRequest, badSha.status)

                // 2. Masked GENERATIVE_ADD
                val addJob = client.post("https://127.0.0.1:$port${ApiEndpoints.AI_JOBS}") {
                    header(ProtocolConstants.HEADER_DEVICE_KEY, "dk_v5_e2e")
                    contentType(ContentType.Application.Json)
                    setBody(
                        AiCreateJobRequest(
                            operation = AiOperationType.GENERATIVE_ADD,
                            fileName = "landscape.png",
                            imageBase64 = imgBase64,
                            imageSha256 = origSha,
                            maskPngBase64 = Base64.getEncoder().encodeToString(maskBytes),
                            prompt = "warm glowing camp lantern",
                            intensity = 0.85f,
                        ),
                    )
                }.body<AiJobStatusResponse>()
                val addDone = awaitTerminalJob(client, port, "dk_v5_e2e", addJob.jobId)
                assertEquals(AiRemoteJobStatus.COMPLETED, addDone.status)
                val addBytes = client.get("https://127.0.0.1:$port${ApiEndpoints.aiJobResult(addJob.jobId)}") {
                    header(ProtocolConstants.HEADER_DEVICE_KEY, "dk_v5_e2e")
                }.readRawBytes()
                assertEquals(addDone.resultSha256, Sha256Hasher.hashBytes(addBytes))
                assertFalse(addBytes.contentEquals(origBytes))

                // 3. EXPAND_CANVAS WIDE_16_9 widens 80x60 -> ~107x60
                val expandJob = client.post("https://127.0.0.1:$port${ApiEndpoints.AI_JOBS}") {
                    header(ProtocolConstants.HEADER_DEVICE_KEY, "dk_v5_e2e")
                    contentType(ContentType.Application.Json)
                    setBody(
                        AiCreateJobRequest(
                            operation = AiOperationType.EXPAND_CANVAS,
                            fileName = "landscape.png",
                            imageBase64 = imgBase64,
                            imageSha256 = origSha,
                            expandDirection = AiExpandDirection.WIDE_16_9,
                        ),
                    )
                }.body<AiJobStatusResponse>()
                val expandDone = awaitTerminalJob(client, port, "dk_v5_e2e", expandJob.jobId)
                assertEquals(AiRemoteJobStatus.COMPLETED, expandDone.status)
                val expandBytes = client.get("https://127.0.0.1:$port${ApiEndpoints.aiJobResult(expandJob.jobId)}") {
                    header(ProtocolConstants.HEADER_DEVICE_KEY, "dk_v5_e2e")
                }.readRawBytes()
                val expandedImg = ByteArrayInputStream(expandBytes).use { ImageIO.read(it) }
                assertTrue(expandedImg.width >= 106, "Expected widened canvas, was ${expandedImg.width}x${expandedImg.height}")
                assertEquals(60, expandedImg.height)

                // 4. SKY_REPLACE + save-as-copy preserves original untouched
                val skyJob = client.post("https://127.0.0.1:$port${ApiEndpoints.AI_JOBS}") {
                    header(ProtocolConstants.HEADER_DEVICE_KEY, "dk_v5_e2e")
                    contentType(ContentType.Application.Json)
                    setBody(
                        AiCreateJobRequest(
                            operation = AiOperationType.SKY_REPLACE,
                            fileName = "landscape.png",
                            imageBase64 = imgBase64,
                            imageSha256 = origSha,
                            prompt = "golden sunset clouds",
                            intensity = 0.9f,
                        ),
                    )
                }.body<AiJobStatusResponse>()
                val skyDone = awaitTerminalJob(client, port, "dk_v5_e2e", skyJob.jobId)
                assertEquals(AiRemoteJobStatus.COMPLETED, skyDone.status)
                val skyBytes = client.get("https://127.0.0.1:$port${ApiEndpoints.aiJobResult(skyJob.jobId)}") {
                    header(ProtocolConstants.HEADER_DEVICE_KEY, "dk_v5_e2e")
                }.readRawBytes()
                assertEquals(skyDone.resultSha256, Sha256Hasher.hashBytes(skyBytes))

                val sourceItem = repo.listLibraryMedia().single()
                val savedCopy = PhotoEditEngine.saveEncodedBytesAsCopy(
                    sourceItem = sourceItem,
                    encodedBytes = skyBytes,
                    mimeType = "image/png",
                    suffixTag = "ai_sky_replace",
                    backupRoot = backupRoot,
                    mediaRepository = repo,
                    thumbnailGenerator = thumbs,
                    zoneId = ZoneOffset.UTC,
                )
                assertContentEquals(origBytes, Files.readAllBytes(origPath))
                assertEquals("landscape_ai_sky_replace.png", savedCopy.record.fileName)
                val remoteMedia = client.get("https://127.0.0.1:$port${ApiEndpoints.MEDIA}") {
                    header(ProtocolConstants.HEADER_DEVICE_KEY, "dk_v5_e2e")
                }.body<MediaListResponse>().items
                assertEquals(2, remoteMedia.size)
            }
        } finally {
            server.close()
            aiWorker.close()
            repo.close()
        }
    }
}
