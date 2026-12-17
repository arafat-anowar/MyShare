package com.photosync.android.network

import com.photosync.android.security.PairedPcCredentials
import com.photosync.shared.hashing.Sha256Hasher
import com.photosync.shared.protocol.ApiEndpoints
import com.photosync.shared.protocol.FilesCheckRequest
import com.photosync.shared.protocol.FilesCheckResponse
import com.photosync.shared.protocol.MediaListResponse
import com.photosync.shared.protocol.ProtocolConstants
import com.photosync.shared.protocol.RemoteMediaItem
import com.photosync.shared.protocol.UploadChunkResponse
import com.photosync.shared.protocol.UploadCompleteRequest
import com.photosync.shared.protocol.UploadCompleteResponse
import com.photosync.shared.protocol.UploadInitRequest
import com.photosync.shared.protocol.UploadInitResponse
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.client.statement.readRawBytes
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import java.io.InputStream

/**
 * Authenticated, certificate-pinned Ktor client for PhotoSync's chunked upload API.
 */
class UploadClient(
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

    suspend fun checkMissingHashes(
        creds: PairedPcCredentials,
        hashes: List<String>,
    ): Set<String> {
        if (hashes.isEmpty()) return emptySet()
        val response = clientFor(creds).post("${baseUrl(creds)}${ApiEndpoints.FILES_CHECK}") {
            contentType(ContentType.Application.Json)
            setBody(FilesCheckRequest(hashes = hashes))
        }
        check(response.status.isSuccess()) {
            "File check failed with HTTP ${response.status.value}"
        }
        return response.body<FilesCheckResponse>().missingHashes.toSet()
    }

    suspend fun initUpload(
        creds: PairedPcCredentials,
        request: UploadInitRequest,
    ): UploadInitResponse {
        val response = clientFor(creds).post("${baseUrl(creds)}${ApiEndpoints.UPLOAD_INIT}") {
            contentType(ContentType.Application.Json)
            setBody(request)
        }
        check(response.status.isSuccess()) {
            "Upload init failed with HTTP ${response.status.value}"
        }
        return response.body()
    }

    suspend fun uploadChunk(
        creds: PairedPcCredentials,
        uploadId: String,
        offset: Long,
        bytes: ByteArray,
        length: Int,
    ): UploadChunkResponse {
        val payload = if (length == bytes.size) bytes else bytes.copyOf(length)
        val path = ApiEndpoints.uploadChunk(uploadId)
        val response = clientFor(creds).put("${baseUrl(creds)}$path") {
            contentType(ContentType.Application.OctetStream)
            header(ProtocolConstants.HEADER_CHUNK_OFFSET, offset.toString())
            setBody(payload)
        }
        check(response.status.isSuccess()) {
            "Chunk upload failed with HTTP ${response.status.value}"
        }
        return response.body()
    }

    suspend fun completeUpload(
        creds: PairedPcCredentials,
        uploadId: String,
        sha256: String,
    ): UploadCompleteResponse {
        val path = ApiEndpoints.uploadComplete(uploadId)
        val response = clientFor(creds).post("${baseUrl(creds)}$path") {
            contentType(ContentType.Application.Json)
            setBody(UploadCompleteRequest(sha256 = sha256))
        }
        check(response.status.isSuccess()) {
            "Upload complete failed with HTTP ${response.status.value}"
        }
        return response.body()
    }

    suspend fun uploadStream(
        creds: PairedPcCredentials,
        request: UploadInitRequest,
        streamProvider: () -> InputStream,
        onProgress: suspend (uploadedBytes: Long, totalBytes: Long) -> Unit = { _, _ -> },
    ): UploadCompleteResponse {
        val init = initUpload(creds, request)
        if (init.alreadyExists) {
            onProgress(request.fileSize, request.fileSize)
            return UploadCompleteResponse(
                mediaId = init.uploadId,
                storedRelativePath = request.relativePath ?: request.fileName,
                sha256 = request.sha256,
            )
        }

        val chunkSize = init.chunkSizeBytes.coerceAtLeast(64 * 1024)
        var offset = 0L
        streamProvider().use { input ->
            val buffer = ByteArray(chunkSize)
            while (true) {
                val read = readFullChunk(input, buffer)
                if (read <= 0) break
                val chunkResponse = uploadChunk(
                    creds = creds,
                    uploadId = init.uploadId,
                    offset = offset,
                    bytes = buffer,
                    length = read,
                )
                offset = chunkResponse.bytesReceived
                onProgress(offset, request.fileSize)
            }
        }
        return completeUpload(creds, init.uploadId, request.sha256)
    }

    suspend fun listRemoteMedia(creds: PairedPcCredentials): List<RemoteMediaItem> {
        val response = clientFor(creds).get("${baseUrl(creds)}${ApiEndpoints.MEDIA}")
        check(response.status.isSuccess()) {
            "Listing remote media failed with HTTP ${response.status.value}"
        }
        return response.body<MediaListResponse>().items
    }

    suspend fun downloadRemoteFile(
        creds: PairedPcCredentials,
        mediaId: String,
        expectedSha256: String? = null,
    ): ByteArray {
        val response = clientFor(creds).get("${baseUrl(creds)}${ApiEndpoints.mediaDownload(mediaId)}")
        check(response.status.isSuccess()) {
            "Download failed with HTTP ${response.status.value}"
        }
        val bytes = response.readRawBytes()
        if (!expectedSha256.isNullOrBlank()) {
            val actualHash = Sha256Hasher.hashBytes(bytes)
            check(actualHash.equals(expectedSha256, ignoreCase = true)) {
                "Downloaded file failed SHA-256 integrity check"
            }
        }
        return bytes
    }

    override fun close() {
        cachedClient?.close()
        cachedClient = null
        cachedCredsKey = null
    }

    companion object {
        fun readFullChunk(input: InputStream, buffer: ByteArray): Int {
            var total = 0
            while (total < buffer.size) {
                val n = input.read(buffer, total, buffer.size - total)
                if (n < 0) break
                total += n
            }
            return total
        }
    }
}
