package com.photosync.shared.protocol

import kotlinx.serialization.Serializable

/**
 * Payload encoded inside the PC pairing QR code.
 */
@Serializable
data class PairingQrPayload(
    val ip: String,
    val port: Int,
    val certFingerprint: String,
    val pairingToken: String,
)

/**
 * Request body for `POST /pair`.
 */
@Serializable
data class PairRequest(
    val deviceId: String,
    val deviceName: String,
    val pairingToken: String,
)

/**
 * Response body for `POST /pair`.
 */
@Serializable
data class PairResponse(
    val deviceKey: String,
    val serverName: String,
    val serverVersion: String,
    val protocolVersion: Int = ProtocolConstants.PROTOCOL_VERSION,
)

/**
 * Response body for `GET /ping`.
 */
@Serializable
data class PingResponse(
    val ok: Boolean,
    val serverName: String,
    val serverVersion: String,
    val protocolVersion: Int = ProtocolConstants.PROTOCOL_VERSION,
)

/**
 * Request body for `POST /files/check`.
 */
@Serializable
data class FilesCheckRequest(
    val hashes: List<String>,
)

/**
 * Response body for `POST /files/check` listing hashes missing on the PC.
 */
@Serializable
data class FilesCheckResponse(
    val missingHashes: List<String>,
)

/**
 * Request body for `POST /upload/init`.
 */
@Serializable
data class UploadInitRequest(
    val fileName: String,
    val albumName: String? = null,
    val relativePath: String? = null,
    val fileSize: Long,
    val sha256: String,
    val mimeType: String,
    val takenAtMillis: Long? = null,
    val modifiedAtMillis: Long,
)

/**
 * Response body for `POST /upload/init`.
 */
@Serializable
data class UploadInitResponse(
    val uploadId: String,
    val chunkSizeBytes: Int = ProtocolConstants.CHUNK_SIZE_BYTES,
    val uploadedBytes: Long = 0L,
    val alreadyExists: Boolean = false,
)

/**
 * Response body for `PUT /upload/{id}/chunk`.
 */
@Serializable
data class UploadChunkResponse(
    val uploadId: String,
    val bytesReceived: Long,
)

/**
 * Request body for `POST /upload/{id}/complete`.
 */
@Serializable
data class UploadCompleteRequest(
    val sha256: String,
)

/**
 * Response body for `POST /upload/{id}/complete`.
 */
@Serializable
data class UploadCompleteResponse(
    val mediaId: String,
    val storedRelativePath: String,
    val sha256: String,
)

/**
 * Media item descriptor returned by `GET /media`.
 */
@Serializable
data class RemoteMediaItem(
    val id: String,
    val fileName: String,
    val relativePath: String,
    val mimeType: String,
    val sizeBytes: Long,
    val sha256: String,
    val takenAtMillis: Long? = null,
    val modifiedAtMillis: Long,
)

/**
 * Response body for `GET /media`.
 */
@Serializable
data class MediaListResponse(
    val items: List<RemoteMediaItem>,
)
