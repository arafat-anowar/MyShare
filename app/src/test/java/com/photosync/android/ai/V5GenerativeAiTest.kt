package com.photosync.android.ai

import com.photosync.android.pairing.PairingRepository
import com.photosync.android.security.createTestCredentialStore
import com.photosync.shared.hashing.Sha256Hasher
import com.photosync.shared.mock.MockPhotoSyncServer
import com.photosync.shared.protocol.AiCapabilitiesResponse
import com.photosync.shared.protocol.AiCreateJobRequest
import com.photosync.shared.protocol.AiExpandDirection
import com.photosync.shared.protocol.AiOperationType
import com.photosync.shared.protocol.AiRemoteJobStatus
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64

class V5GenerativeAiTest {

    @Test
    fun `GPU capabilities check returns hardware profile and enforces V5 GPU requirement`() = runTest {
        val sampleBytes = ByteArray(4 * 1024) { i -> ((i * 11) % 241).toByte() }
        val sampleHash = Sha256Hasher.hashBytes(sampleBytes)
        val sampleB64 = Base64.getEncoder().encodeToString(sampleBytes)

        MockPhotoSyncServer(
            serverName = "GPU-Check-PC",
            aiPollsBeforeComplete = 0,
        ).use { server ->
            server.start()
            val qr = server.issuePairingPayload(advertiseIp = "127.0.0.1")
            val creds = PairingRepository(createTestCredentialStore(), deviceNameProvider = { "Phone" })
                .pairWithQr(qr)
                .getOrThrow()

            AiStudioClient().use { client ->
                // Default GPU profile supports all V4 & V5 models
                val caps = client.getCapabilities(creds)
                assertTrue(caps.gpuAvailable)
                assertTrue(caps.vramGb >= 8f)
                assertTrue(caps.supportedOperations.contains(AiOperationType.GENERATIVE_ADD))
                assertTrue(caps.supportedOperations.contains(AiOperationType.PROMPT_EDIT))

                // Switch server to CPU-only / no compatible GPU
                server.gpuCapabilities = AiCapabilitiesResponse(
                    gpuAvailable = false,
                    gpuName = "Integrated Graphics",
                    vramGb = 0f,
                    backendName = "CPU",
                    supportedOperations = AiOperationType.entries.filterNot { it.isGenerativeV5 },
                    unavailableReason = "Discrete GPU with 6+ GB VRAM required for V5 tools",
                )
                val cpuCaps = client.getCapabilities(creds)
                assertFalse(cpuCaps.gpuAvailable)

                // V5 generative job must fail when GPU is unavailable
                val blockedV5 = runCatching {
                    client.submitJob(
                        creds = creds,
                        request = AiCreateJobRequest(
                            operation = AiOperationType.PROMPT_EDIT,
                            fileName = "city.jpg",
                            imageBase64 = sampleB64,
                            imageSha256 = sampleHash,
                            prompt = "Golden hour glow",
                        ),
                    )
                }
                assertTrue(blockedV5.isFailure)

                // V4 non-generative operation still runs
                val allowedV4 = client.submitJob(
                    creds = creds,
                    request = AiCreateJobRequest(
                        operation = AiOperationType.ENHANCE,
                        fileName = "city.jpg",
                        imageBase64 = sampleB64,
                        imageSha256 = sampleHash,
                    ),
                )
                assertEquals(AiRemoteJobStatus.COMPLETED, allowedV4.status)
            }
        }
    }

    @Test
    fun `generative add and replace enforce mask and prompt and complete roundtrip`() = runTest {
        val sampleBytes = ByteArray(6 * 1024) { i -> ((i * 5 + 3) % 251).toByte() }
        val sampleHash = Sha256Hasher.hashBytes(sampleBytes)
        val encoder = Base64.getEncoder()
        val sampleB64 = encoder.encodeToString(sampleBytes)
        val fakeMaskB64 = encoder.encodeToString(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 1, 2, 3))
        val transformed = sampleBytes.map { (it.toInt() xor 0x2A).toByte() }.toByteArray()

        MockPhotoSyncServer(
            serverName = "Gen-PC",
            aiPollsBeforeComplete = 1,
            aiResultTransform = { req, _ ->
                if (req.operation == AiOperationType.GENERATIVE_ADD || req.operation == AiOperationType.GENERATIVE_REPLACE) {
                    transformed
                } else {
                    sampleBytes
                }
            },
        ).use { server ->
            server.start()
            val qr = server.issuePairingPayload(advertiseIp = "127.0.0.1")
            val creds = PairingRepository(createTestCredentialStore(), deviceNameProvider = { "Phone" })
                .pairWithQr(qr)
                .getOrThrow()

            AiStudioClient().use { client ->
                // Missing prompt rejected
                val noPrompt = runCatching {
                    client.submitJob(
                        creds = creds,
                        request = AiCreateJobRequest(
                            operation = AiOperationType.GENERATIVE_ADD,
                            fileName = "park.jpg",
                            imageBase64 = sampleB64,
                            imageSha256 = sampleHash,
                            maskPngBase64 = fakeMaskB64,
                            prompt = "   ",
                        ),
                    )
                }
                assertTrue(noPrompt.isFailure)

                // Missing mask rejected
                val noMask = runCatching {
                    client.submitJob(
                        creds = creds,
                        request = AiCreateJobRequest(
                            operation = AiOperationType.GENERATIVE_REPLACE,
                            fileName = "park.jpg",
                            imageBase64 = sampleB64,
                            imageSha256 = sampleHash,
                            maskPngBase64 = null,
                            prompt = "Wooden oak bench",
                        ),
                    )
                }
                assertTrue(noMask.isFailure)

                // Valid mask + prompt succeeds end to end
                for (op in listOf(AiOperationType.GENERATIVE_ADD, AiOperationType.GENERATIVE_REPLACE)) {
                    val created = client.submitJob(
                        creds = creds,
                        request = AiCreateJobRequest(
                            operation = op,
                            fileName = "park.jpg",
                            imageBase64 = sampleB64,
                            imageSha256 = sampleHash,
                            maskPngBase64 = fakeMaskB64,
                            prompt = "Red vintage umbrella",
                        ),
                    )
                    var status = client.getJobStatus(creds, created.jobId)
                    while (!status.status.isTerminal) {
                        status = client.getJobStatus(creds, created.jobId)
                    }
                    assertEquals(AiRemoteJobStatus.COMPLETED, status.status)
                    val out = client.downloadResult(creds, created.jobId, status.resultSha256)
                    assertArrayEquals(transformed, out)
                }
            }
        }
    }

    @Test
    fun `expand canvas, sky replacement, style transfer, and prompt edit succeed over pinned TLS`() = runTest {
        val sampleBytes = ByteArray(5 * 1024) { i -> ((i * 13) % 239).toByte() }
        val sampleHash = Sha256Hasher.hashBytes(sampleBytes)
        val sampleB64 = Base64.getEncoder().encodeToString(sampleBytes)

        MockPhotoSyncServer(
            serverName = "Creative-PC",
            aiPollsBeforeComplete = 0,
        ).use { server ->
            server.start()
            val qr = server.issuePairingPayload(advertiseIp = "127.0.0.1")
            val creds = PairingRepository(createTestCredentialStore(), deviceNameProvider = { "Phone" })
                .pairWithQr(qr)
                .getOrThrow()

            AiStudioClient().use { client ->
                val expand = client.submitJob(
                    creds = creds,
                    request = AiCreateJobRequest(
                        operation = AiOperationType.EXPAND_CANVAS,
                        fileName = "horizon.jpg",
                        imageBase64 = sampleB64,
                        imageSha256 = sampleHash,
                        expandDirection = AiExpandDirection.WIDE_16_9,
                        prompt = "Continue sand and calm waves",
                    ),
                )
                assertEquals(AiRemoteJobStatus.COMPLETED, expand.status)

                val sky = client.submitJob(
                    creds = creds,
                    request = AiCreateJobRequest(
                        operation = AiOperationType.SKY_REPLACE,
                        fileName = "street.jpg",
                        imageBase64 = sampleB64,
                        imageSha256 = sampleHash,
                        prompt = "Golden hour warm sunset clouds",
                        intensity = 0.85f,
                    ),
                )
                assertEquals(AiRemoteJobStatus.COMPLETED, sky.status)

                val style = client.submitJob(
                    creds = creds,
                    request = AiCreateJobRequest(
                        operation = AiOperationType.STYLE_TRANSFER,
                        fileName = "portrait.jpg",
                        imageBase64 = sampleB64,
                        imageSha256 = sampleHash,
                        stylePreset = "Watercolor",
                        prompt = "Soft luminous watercolor wash",
                        intensity = 0.7f,
                    ),
                )
                assertEquals(AiRemoteJobStatus.COMPLETED, style.status)

                val promptEdit = client.submitJob(
                    creds = creds,
                    request = AiCreateJobRequest(
                        operation = AiOperationType.PROMPT_EDIT,
                        fileName = "room.jpg",
                        imageBase64 = sampleB64,
                        imageSha256 = sampleHash,
                        prompt = "Warm evening lamp ambiance",
                        intensity = 0.8f,
                    ),
                )
                assertEquals(AiRemoteJobStatus.COMPLETED, promptEdit.status)

                val downloaded = client.downloadResult(creds, promptEdit.jobId, promptEdit.resultSha256)
                assertArrayEquals(sampleBytes, downloaded)
            }
        }
    }
}
