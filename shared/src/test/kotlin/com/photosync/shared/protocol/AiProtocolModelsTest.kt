package com.photosync.shared.protocol

import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AiProtocolModelsTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `round-trips AI capabilities, job request, status response, and endpoints`() {
        assertEquals("/ai/capabilities", ApiEndpoints.AI_CAPABILITIES)
        assertEquals("/ai/jobs", ApiEndpoints.AI_JOBS)
        assertEquals("/ai/jobs/job-1", ApiEndpoints.aiJobStatus("job-1"))
        assertEquals("/ai/jobs/job-1/result", ApiEndpoints.aiJobResult("job-1"))
        assertEquals("/ai/jobs/job-1/cancel", ApiEndpoints.aiJobCancel("job-1"))

        val caps = AiCapabilitiesResponse(
            gpuAvailable = true,
            gpuName = "Intel(R) Arc(TM) B580 Graphics",
            vramGb = 12f,
            backendName = "DirectML",
            maxUpscaleFactor = 4,
            supportedOperations = listOf(AiOperationType.ENHANCE, AiOperationType.UPSCALE_4X),
        )
        assertEquals(caps, json.decodeFromString<AiCapabilitiesResponse>(json.encodeToString(caps)))

        val req = AiCreateJobRequest(
            operation = AiOperationType.ERASE_OBJECT,
            fileName = "beach.jpg",
            imageBase64 = "AAEC",
            imageSha256 = "a".repeat(64),
            maskPngBase64 = "BAUG",
            intensity = 0.8f,
        )
        assertEquals(req, json.decodeFromString<AiCreateJobRequest>(json.encodeToString(req)))

        val status = AiJobStatusResponse(
            jobId = "j-1",
            operation = AiOperationType.ERASE_OBJECT,
            status = AiRemoteJobStatus.COMPLETED,
            progressPercent = 100,
            resultSha256 = "b".repeat(64),
            resultSizeBytes = 4096L,
        )
        assertEquals(status, json.decodeFromString<AiJobStatusResponse>(json.encodeToString(status)))
        assertTrue(status.status.isTerminal)
        assertFalse(AiRemoteJobStatus.PROCESSING.isTerminal)
    }

    @Test
    fun `validates approved SPDX licenses for all built-in AI components`() {
        AiModelLicenseRegistry.BUILTIN_V4_COMPONENTS.forEach { entry ->
            assertTrue(AiModelLicenseRegistry.isPermitted(entry))
        }
        assertFailsWith<IllegalArgumentException> {
            AiModelLicenseRegistry.requirePermitted(
                AiModelLicenseEntry("proprietary-net", "Blocked Net", "GPL-3.0-only"),
            )
        }
    }
}
