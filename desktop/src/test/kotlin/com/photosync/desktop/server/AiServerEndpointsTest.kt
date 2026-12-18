package com.photosync.desktop.server

import com.photosync.desktop.ai.AiOperationExecutor
import com.photosync.desktop.ai.AiProcessedOutput
import com.photosync.desktop.ai.AiWorkerManager
import com.photosync.desktop.model.PairedDevice
import com.photosync.desktop.model.PairedDeviceStore
import com.photosync.shared.hashing.Sha256Hasher
import com.photosync.shared.protocol.AiCapabilitiesResponse
import com.photosync.shared.protocol.AiCreateJobRequest
import com.photosync.shared.protocol.AiJobStatusResponse
import com.photosync.shared.protocol.AiOperationType
import com.photosync.shared.protocol.AiRemoteJobStatus
import com.photosync.shared.protocol.ApiEndpoints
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
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.util.Base64
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class AiServerEndpointsTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `exposes authenticated AI capabilities, job queue, result download, and cancellation`() = runTest {
        val root = tempFolder.newFolder("ai-http").toPath()
        val certManager = TlsCertificateManager(root.resolve("tls"))
        val deviceStore = PairedDeviceStore(root.resolve("devices.json"))
        deviceStore.upsert(PairedDevice("phone-1", "Pixel 9", "dk_ai_1", 1000L))

        val inputBytes = "AI-INPUT-IMAGE".toByteArray(Charsets.UTF_8)
        val inputSha = Sha256Hasher.hashBytes(inputBytes)
        val outBytes = "AI-OUTPUT-PNG".toByteArray(Charsets.UTF_8)
        val cancelGate = CompletableDeferred<Unit>()
        val cancelStarted = CompletableDeferred<Unit>()

        val worker = AiWorkerManager(
            workspaceDir = root.resolve("ai-jobs"),
            capabilitiesProvider = {
                AiCapabilitiesResponse(
                    gpuAvailable = true,
                    gpuName = "Intel(R) Arc(TM) B580 Graphics",
                    vramGb = 12f,
                    backendName = "DirectML / OneAPI",
                    maxUpscaleFactor = 4,
                    supportedOperations = listOf(AiOperationType.ENHANCE, AiOperationType.DEBLUR),
                )
            },
            executor = AiOperationExecutor { input, _ ->
                if (input.operation == AiOperationType.DEBLUR) {
                    cancelStarted.complete(Unit)
                    cancelGate.await()
                }
                AiProcessedOutput(bytes = outBytes, mimeType = "image/png", statusMessage = "Done")
            },
        )
        val server = PhotoSyncServer(
            host = "127.0.0.1",
            requestedPort = 0,
            serverName = "Test-AI-PC",
            tlsCertificateManager = certManager,
            deviceStore = deviceStore,
            aiWorkerManager = worker,
        )
        val port = server.start()

        try {
            PinnedTestClient.create(server.tlsMaterial.certFingerprintFormatted).use { client ->
                // Unauthorized check
                assertEquals(
                    HttpStatusCode.Unauthorized,
                    client.get("https://127.0.0.1:$port${ApiEndpoints.AI_CAPABILITIES}").status,
                )

                // Capabilities
                val caps = client.get("https://127.0.0.1:$port${ApiEndpoints.AI_CAPABILITIES}") {
                    header(ProtocolConstants.HEADER_DEVICE_KEY, "dk_ai_1")
                }.body<AiCapabilitiesResponse>()
                assertTrue(caps.gpuAvailable)
                assertEquals("Intel(R) Arc(TM) B580 Graphics", caps.gpuName)

                // Submit ENHANCE job
                val submitted = client.post("https://127.0.0.1:$port${ApiEndpoints.AI_JOBS}") {
                    header(ProtocolConstants.HEADER_DEVICE_KEY, "dk_ai_1")
                    contentType(ContentType.Application.Json)
                    setBody(
                        AiCreateJobRequest(
                            operation = AiOperationType.ENHANCE,
                            fileName = "sunset.jpg",
                            imageBase64 = Base64.getEncoder().encodeToString(inputBytes),
                            imageSha256 = inputSha,
                        ),
                    )
                }
                assertEquals(HttpStatusCode.Accepted, submitted.status)
                val initial = submitted.body<AiJobStatusResponse>()

                // Poll status until COMPLETED
                var current = initial
                var tries = 0
                while (!current.status.isTerminal && tries < 100) {
                    delay(20L)
                    current = client.get("https://127.0.0.1:$port${ApiEndpoints.aiJobStatus(initial.jobId)}") {
                        header(ProtocolConstants.HEADER_DEVICE_KEY, "dk_ai_1")
                    }.body()
                    tries++
                }
                assertEquals(AiRemoteJobStatus.COMPLETED, current.status)

                // Download result + check SHA-256 header
                val resultRes = client.get("https://127.0.0.1:$port${ApiEndpoints.aiJobResult(initial.jobId)}") {
                    header(ProtocolConstants.HEADER_DEVICE_KEY, "dk_ai_1")
                }
                assertEquals(HttpStatusCode.OK, resultRes.status)
                assertEquals(Sha256Hasher.hashBytes(outBytes), resultRes.headers["X-File-Sha256"])
                assertContentEquals(outBytes, resultRes.readRawBytes())

                // Submit DEBLUR and cancel in flight
                val cancellable = client.post("https://127.0.0.1:$port${ApiEndpoints.AI_JOBS}") {
                    header(ProtocolConstants.HEADER_DEVICE_KEY, "dk_ai_1")
                    contentType(ContentType.Application.Json)
                    setBody(
                        AiCreateJobRequest(
                            operation = AiOperationType.DEBLUR,
                            fileName = "blur.jpg",
                            imageBase64 = Base64.getEncoder().encodeToString(inputBytes),
                            imageSha256 = inputSha,
                        ),
                    )
                }.body<AiJobStatusResponse>()
                cancelStarted.await()
                val cancelled = client.post("https://127.0.0.1:$port${ApiEndpoints.aiJobCancel(cancellable.jobId)}") {
                    header(ProtocolConstants.HEADER_DEVICE_KEY, "dk_ai_1")
                }.body<AiJobStatusResponse>()
                assertEquals(AiRemoteJobStatus.CANCELLED, cancelled.status)
                cancelGate.complete(Unit)
            }
        } finally {
            server.close()
            worker.close()
        }
    }
}
