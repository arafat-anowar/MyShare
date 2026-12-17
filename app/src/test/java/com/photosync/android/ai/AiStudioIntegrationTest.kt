package com.photosync.android.ai

import com.photosync.android.data.SyncConverters
import com.photosync.android.pairing.PairingRepository
import com.photosync.android.security.createTestCredentialStore
import com.photosync.shared.hashing.Sha256Hasher
import com.photosync.shared.mock.MockPhotoSyncServer
import com.photosync.shared.protocol.AiCreateJobRequest
import com.photosync.shared.protocol.AiOperationType
import com.photosync.shared.protocol.AiRemoteJobStatus
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64

class AiStudioIntegrationTest {

    @Test
    fun `mask encoder target dimensions preserve aspect ratio and cap longest edge`() {
        assertEquals(1200 to 800, AiMaskEncoder.computeTargetDimensions(1200, 800, maxDimPx = 2048))
        val (scaledW, scaledH) = AiMaskEncoder.computeTargetDimensions(4096, 2048, maxDimPx = 2048)
        assertEquals(2048, scaledW)
        assertEquals(1024, scaledH)
        assertEquals(1 to 1, AiMaskEncoder.computeTargetDimensions(0, -10, maxDimPx = 2048))
    }

    @Test
    fun `Room SyncConverters round-trip all AI operation types and job statuses`() {
        val converters = SyncConverters()
        for (op in AiOperationType.entries) {
            assertEquals(op, converters.toAiOperationType(converters.fromAiOperationType(op)))
        }
        for (status in AiRemoteJobStatus.entries) {
            assertEquals(status, converters.toAiRemoteJobStatus(converters.fromAiRemoteJobStatus(status)))
        }
    }

    @Test
    fun `erase operation rejects missing mask and succeeds with valid mask over pinned TLS`() = runTest {
        val sourceBytes = ByteArray(16 * 1024) { i -> ((i * 7 + 13) % 251).toByte() }
        val expectedOutput = sourceBytes.reversedArray()
        val maskBytes = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x01, 0x02)

        MockPhotoSyncServer(
            serverName = "AI-Workstation",
            aiPollsBeforeComplete = 2,
            aiResultTransform = { req, _ ->
                if (req.operation == AiOperationType.ERASE_OBJECT) expectedOutput else sourceBytes
            },
        ).use { server ->
            server.start()
            val qr = server.issuePairingPayload(advertiseIp = "127.0.0.1")
            val creds = PairingRepository(createTestCredentialStore(), deviceNameProvider = { "Pixel" })
                .pairWithQr(qr)
                .getOrThrow()

            AiStudioClient().use { client ->
                val encoder = Base64.getEncoder()
                val sourceB64 = encoder.encodeToString(sourceBytes)
                val sourceHash = Sha256Hasher.hashBytes(sourceBytes)

                // ERASE_OBJECT without a mask must be rejected cleanly by PC API
                val missingMaskAttempt = runCatching {
                    client.submitJob(
                        creds = creds,
                        request = AiCreateJobRequest(
                            operation = AiOperationType.ERASE_OBJECT,
                            fileName = "beach.jpg",
                            imageBase64 = sourceB64,
                            imageSha256 = sourceHash,
                            maskPngBase64 = null,
                        ),
                    )
                }
                assertTrue(missingMaskAttempt.isFailure)

                // With a valid mask, server queues -> processes -> completes and passes SHA-256 download check
                val submitted = client.submitJob(
                    creds = creds,
                    request = AiCreateJobRequest(
                        operation = AiOperationType.ERASE_OBJECT,
                        fileName = "beach.jpg",
                        imageBase64 = sourceB64,
                        imageSha256 = sourceHash,
                        maskPngBase64 = encoder.encodeToString(maskBytes),
                    ),
                )
                assertEquals(AiRemoteJobStatus.QUEUED, submitted.status)
                assertFalse(submitted.status.isTerminal)

                val poll1 = client.getJobStatus(creds, submitted.jobId)
                assertEquals(AiRemoteJobStatus.PROCESSING, poll1.status)

                val poll2 = client.getJobStatus(creds, submitted.jobId)
                assertEquals(AiRemoteJobStatus.PROCESSING, poll2.status)
                assertTrue(poll2.progressPercent > poll1.progressPercent)

                val completed = client.getJobStatus(creds, submitted.jobId)
                assertEquals(AiRemoteJobStatus.COMPLETED, completed.status)
                assertEquals(100, completed.progressPercent)

                val downloaded = client.downloadResult(
                    creds = creds,
                    jobId = submitted.jobId,
                    expectedSha256 = completed.resultSha256,
                )
                assertArrayEquals(expectedOutput, downloaded)

                // Corrupted expected hash triggers verification failure
                val badHashCheck = runCatching {
                    client.downloadResult(
                        creds = creds,
                        jobId = submitted.jobId,
                        expectedSha256 = "f".repeat(64),
                    )
                }
                assertTrue(badHashCheck.isFailure)
            }
        }
    }

    @Test
    fun `all V4 enhancement, upscale, restore, colorize, deblur, cancel, and failure retry flows work`() = runTest {
        val sampleBytes = ByteArray(8 * 1024) { i -> (i % 199).toByte() }
        val sampleHash = Sha256Hasher.hashBytes(sampleBytes)
        val sampleB64 = Base64.getEncoder().encodeToString(sampleBytes)

        MockPhotoSyncServer(
            serverName = "GPU-PC",
            aiPollsBeforeComplete = 1,
        ).use { server ->
            server.start()
            val qr = server.issuePairingPayload(advertiseIp = "127.0.0.1")
            val creds = PairingRepository(createTestCredentialStore(), deviceNameProvider = { "TestPhone" })
                .pairWithQr(qr)
                .getOrThrow()

            AiStudioClient().use { client ->
                // 1. Cancel active job mid-flight
                val toCancel = client.submitJob(
                    creds = creds,
                    request = AiCreateJobRequest(
                        operation = AiOperationType.ENHANCE,
                        fileName = "portrait.jpg",
                        imageBase64 = sampleB64,
                        imageSha256 = sampleHash,
                    ),
                )
                val cancelled = client.cancelJob(creds, toCancel.jobId)
                assertEquals(AiRemoteJobStatus.CANCELLED, cancelled.status)
                assertTrue(cancelled.status.isTerminal)

                // 2. Simulated PC failure followed by retry succeeding
                server.failNextAiJob = true
                val failed = client.submitJob(
                    creds = creds,
                    request = AiCreateJobRequest(
                        operation = AiOperationType.DEBLUR,
                        fileName = "motion.jpg",
                        imageBase64 = sampleB64,
                        imageSha256 = sampleHash,
                    ),
                )
                assertEquals(AiRemoteJobStatus.FAILED, failed.status)
                assertTrue(!failed.errorMessage.isNullOrBlank())

                // 3. Every non-mask, non-prompt operation completes cleanly
                val nonMaskOps = AiOperationType.entries.filterNot { it.requiresMask || it.requiresPrompt }
                for (op in nonMaskOps) {
                    val created = client.submitJob(
                        creds = creds,
                        request = AiCreateJobRequest(
                            operation = op,
                            fileName = "${op.name.lowercase()}.jpg",
                            imageBase64 = sampleB64,
                            imageSha256 = sampleHash,
                            intensity = 0.8f,
                        ),
                    )
                    var status = client.getJobStatus(creds, created.jobId)
                    while (!status.status.isTerminal) {
                        status = client.getJobStatus(creds, created.jobId)
                    }
                    assertEquals(AiRemoteJobStatus.COMPLETED, status.status)
                    val result = client.downloadResult(creds, created.jobId, status.resultSha256)
                    assertArrayEquals(sampleBytes, result)
                }
            }
        }
    }
}
