package com.photosync.shared.protocol

/**
 * Shared protocol constants and endpoint paths for PhotoSync client/server communication.
 */
object ProtocolConstants {
    const val PROTOCOL_VERSION: Int = 1
    const val CHUNK_SIZE_BYTES: Int = 4 * 1024 * 1024 // 4 MB
    const val MDNS_SERVICE_TYPE: String = "_photosync._tcp."
    const val HEADER_DEVICE_KEY: String = "X-Device-Key"
    const val HEADER_CHUNK_OFFSET: String = "X-Chunk-Offset"
}

/**
 * REST endpoint paths matching the PhotoSync V1 API specification.
 */
object ApiEndpoints {
    const val PAIR = "/pair"
    const val PING = "/ping"
    const val FILES_CHECK = "/files/check"
    const val UPLOAD_INIT = "/upload/init"
    const val MEDIA = "/media"
    const val AI_CAPABILITIES = "/ai/capabilities"
    const val AI_JOBS = "/ai/jobs"

    fun uploadChunk(uploadId: String): String = "/upload/$uploadId/chunk"
    fun uploadComplete(uploadId: String): String = "/upload/$uploadId/complete"
    fun mediaThumb(mediaId: String): String = "/media/$mediaId/thumb"
    fun mediaDownload(mediaId: String): String = "/media/$mediaId/file"
    fun aiJobStatus(jobId: String): String = "/ai/jobs/$jobId"
    fun aiJobResult(jobId: String): String = "/ai/jobs/$jobId/result"
    fun aiJobCancel(jobId: String): String = "/ai/jobs/$jobId/cancel"
}
