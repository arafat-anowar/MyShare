package com.photosync.desktop.ai

import com.photosync.shared.hashing.Sha256Hasher
import com.photosync.shared.protocol.AiCreateJobRequest
import com.photosync.shared.protocol.AiExpandDirection
import com.photosync.shared.protocol.AiOperationType
import com.photosync.shared.protocol.AiRemoteJobStatus
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.util.Base64
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class AiWorkerManagerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `queues job, executes asynchronously, stores SHA-256 verified output, and enforces mask validation`() = runTest {
        val workspace = tempFolder.newFolder("ai-work").toPath()
        val samplePayload = "TEST-IMAGE-BYTES".toByteArray(Charsets.UTF_8)
        val sampleSha = Sha256Hasher.hashBytes(samplePayload)
        val expectedOut = "PROCESSED-AI-BYTES".toByteArray(Charsets.UTF_8)

        val manager = AiWorkerManager(
            workspaceDir = workspace,
            executor = AiOperationExecutor { _, onProgress ->
                onProgress(50, "Halfway")
                AiProcessedOutput(bytes = expectedOut, mimeType = "image/png", statusMessage = "Enhanced")
            },
        )
        try {
            // Mask required check
            val invalidErase = manager.submit(
                AiCreateJobRequest(
                    operation = AiOperationType.ERASE_OBJECT,
                    fileName = "photo.jpg",
                    imageBase64 = Base64.getEncoder().encodeToString(samplePayload),
                    imageSha256 = sampleSha,
                    maskPngBase64 = null,
                ),
            )
            assertTrue(invalidErase.isFailure)

            val submitted = manager.submit(
                AiCreateJobRequest(
                    operation = AiOperationType.ENHANCE,
                    fileName = "photo.jpg",
                    imageBase64 = Base64.getEncoder().encodeToString(samplePayload),
                    imageSha256 = sampleSha,
                ),
            ).getOrThrow()

            var status = manager.getStatus(submitted.jobId)!!
            var attempts = 0
            while (!status.status.isTerminal && attempts < 100) {
                delay(20L)
                status = manager.getStatus(submitted.jobId)!!
                attempts++
            }
            assertEquals(AiRemoteJobStatus.COMPLETED, status.status)
            assertEquals(100, status.progressPercent)
            assertEquals(Sha256Hasher.hashBytes(expectedOut), status.resultSha256)

            val loaded = manager.readResult(submitted.jobId)
            assertNotNull(loaded)
            assertContentEquals(expectedOut, loaded.first)
        } finally {
            manager.close()
        }
    }

    @Test
    fun `cancelling in-flight job transitions status cleanly to CANCELLED`() = runTest {
        val workspace = tempFolder.newFolder("ai-cancel").toPath()
        val payload = "CANCEL-TEST".toByteArray(Charsets.UTF_8)
        val sha = Sha256Hasher.hashBytes(payload)
        val started = CompletableDeferred<Unit>()
        val gate = CompletableDeferred<Unit>()

        val manager = AiWorkerManager(
            workspaceDir = workspace,
            executor = AiOperationExecutor { _, _ ->
                started.complete(Unit)
                gate.await()
                AiProcessedOutput(bytes = payload)
            },
        )
        try {
            val job = manager.submit(
                AiCreateJobRequest(
                    operation = AiOperationType.DEBLUR,
                    fileName = "blur.jpg",
                    imageBase64 = Base64.getEncoder().encodeToString(payload),
                    imageSha256 = sha,
                ),
            ).getOrThrow()

            started.await()
            val cancelled = manager.cancel(job.jobId)
            assertNotNull(cancelled)
            assertEquals(AiRemoteJobStatus.CANCELLED, cancelled.status)
            gate.complete(Unit)

            manager.setAcceptingJobs(false)
            val pausedSubmit = manager.submit(
                AiCreateJobRequest(
                    operation = AiOperationType.ENHANCE,
                    fileName = "paused.jpg",
                    imageBase64 = Base64.getEncoder().encodeToString(payload),
                    imageSha256 = sha,
                ),
            )
            assertTrue(pausedSubmit.isFailure)

            manager.clearFinishedJobs()
            assertTrue(manager.jobSnapshots.value.isEmpty())
        } finally {
            manager.close()
        }
    }

    @Test
    fun `validates V5 generative prompts, style preset fallback, and expandDirection defaults`() = runTest {
        val workspace = tempFolder.newFolder("ai-v5-val").toPath()
        val payload = "V5-VALIDATION-BYTES".toByteArray(Charsets.UTF_8)
        val sha = Sha256Hasher.hashBytes(payload)
        var capturedDirection: AiExpandDirection? = null
        var capturedPrompt: String? = null

        val manager = AiWorkerManager(
            workspaceDir = workspace,
            capabilitiesProvider = {
                PcGpuCapabilitiesProbe.resolveCapabilities(
                    hardwareGpu = "Intel(R) Arc(TM) B580 Graphics" to 12f,
                    generativeSettings = GenerativeRuntimeSettings(),
                )
            },
            executor = AiOperationExecutor { input, _ ->
                capturedDirection = input.expandDirection
                capturedPrompt = input.prompt
                AiProcessedOutput(bytes = payload)
            },
        )
        try {
            val missingPrompt = manager.submit(
                AiCreateJobRequest(
                    operation = AiOperationType.PROMPT_EDIT,
                    fileName = "x.jpg",
                    imageBase64 = Base64.getEncoder().encodeToString(payload),
                    imageSha256 = sha,
                ),
            )
            assertTrue(missingPrompt.isFailure)

            // STYLE_TRANSFER accepts stylePreset even without prompt
            val styleOk = manager.submit(
                AiCreateJobRequest(
                    operation = AiOperationType.STYLE_TRANSFER,
                    fileName = "x.jpg",
                    imageBase64 = Base64.getEncoder().encodeToString(payload),
                    imageSha256 = sha,
                    stylePreset = "Cyberpunk",
                ),
            ).getOrThrow()
            while (!manager.getStatus(styleOk.jobId)!!.status.isTerminal) delay(15L)
            assertEquals("Cyberpunk", capturedPrompt)

            // EXPAND_CANVAS defaults expandDirection to ALL when null
            val expandOk = manager.submit(
                AiCreateJobRequest(
                    operation = AiOperationType.EXPAND_CANVAS,
                    fileName = "x.jpg",
                    imageBase64 = Base64.getEncoder().encodeToString(payload),
                    imageSha256 = sha,
                ),
            ).getOrThrow()
            while (!manager.getStatus(expandOk.jobId)!!.status.isTerminal) delay(15L)
            assertEquals(AiExpandDirection.ALL, capturedDirection)
        } finally {
            manager.close()
        }
    }
}
