package com.photosync.android.ai

import com.photosync.android.network.PinnedHttpClientFactory
import com.photosync.android.security.PairedPcCredentials
import com.photosync.shared.hashing.Sha256Hasher
import com.photosync.shared.protocol.AiCapabilitiesResponse
import com.photosync.shared.protocol.AiCreateJobRequest
import com.photosync.shared.protocol.AiJobStatusResponse
import com.photosync.shared.protocol.ApiEndpoints
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.readRawBytes
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.isSuccess

/**
 * Authenticated, certificate-pinned client for PC-executed V4 AI Studio jobs.
 */
class AiStudioClient(
    private val clientFactory: (PairedPcCredentials) -> HttpClient = { creds ->
        PinnedHttpClientFactory.create(
            expectedFingerprint = creds.certFingerprint,
            deviceKeyProvider = { creds.deviceKey },
        )
    },
) : AutoCloseable {

    private var cachedCredsKey: String? = null
    private var cachedClient: HttpClient? = null

    @Synchronized
    private fun clientFor(creds: PairedPcCredentials): HttpClient {
        val key = "${creds.ip}:${creds.port}|${creds.certFingerprint}|${creds.deviceKey}"
        val existing = cachedClient
        if (existing != null && cachedCredsKey == key) {
            return existing
        }
        existing?.close()
        return clientFactory(creds).also { created ->
            cachedCredsKey = key
            cachedClient = created
        }
    }

    private fun baseUrl(creds: PairedPcCredentials): String = "https://${creds.ip}:${creds.port}"

    suspend fun getCapabilities(creds: PairedPcCredentials): AiCapabilitiesResponse {
        val response = clientFor(creds).get("${baseUrl(creds)}${ApiEndpoints.AI_CAPABILITIES}")
        check(response.status.isSuccess()) {
            "PC GPU capability check failed with HTTP ${response.status.value}"
        }
        return response.body()
    }

    suspend fun submitJob(
        creds: PairedPcCredentials,
        request: AiCreateJobRequest,
    ): AiJobStatusResponse {
        val response = clientFor(creds).post("${baseUrl(creds)}${ApiEndpoints.AI_JOBS}") {
            contentType(ContentType.Application.Json)
            setBody(request)
        }
        check(response.status.isSuccess()) {
            "AI job submission failed with HTTP ${response.status.value}"
        }
        return response.body()
    }

    suspend fun getJobStatus(
        creds: PairedPcCredentials,
        jobId: String,
    ): AiJobStatusResponse {
        val response = clientFor(creds).get("${baseUrl(creds)}${ApiEndpoints.aiJobStatus(jobId)}")
        check(response.status.isSuccess()) {
            "AI job status check failed with HTTP ${response.status.value}"
        }
        return response.body()
    }

    suspend fun downloadResult(
        creds: PairedPcCredentials,
        jobId: String,
        expectedSha256: String? = null,
    ): ByteArray {
        val response = clientFor(creds).get("${baseUrl(creds)}${ApiEndpoints.aiJobResult(jobId)}")
        check(response.status.isSuccess()) {
            "AI job result download failed with HTTP ${response.status.value}"
        }
        val bytes = response.readRawBytes()
        if (!expectedSha256.isNullOrBlank()) {
            val actualHash = Sha256Hasher.hashBytes(bytes)
            check(actualHash.equals(expectedSha256, ignoreCase = true)) {
                "AI result failed SHA-256 verification"
            }
        }
        return bytes
    }

    suspend fun cancelJob(
        creds: PairedPcCredentials,
        jobId: String,
    ): AiJobStatusResponse {
        val response = clientFor(creds).post("${baseUrl(creds)}${ApiEndpoints.aiJobCancel(jobId)}")
        check(response.status.isSuccess()) {
            "AI job cancel failed with HTTP ${response.status.value}"
        }
        return response.body()
    }

    override fun close() {
        cachedClient?.close()
        cachedClient = null
        cachedCredsKey = null
    }
}
