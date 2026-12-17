package com.photosync.shared.protocol

import kotlinx.serialization.Serializable

/**
 * AI editing operations executed on the paired desktop PC in PhotoSync V4.
 */
@Serializable
enum class AiOperationType(
    val displayName: String,
    val requiresMask: Boolean = false,
    val supportsMask: Boolean = false,
    val supportsIntensity: Boolean = false,
) {
    ERASE_OBJECT(
        displayName = "Erase",
        requiresMask = true,
        supportsMask = true,
    ),
    REMOVE_BACKGROUND(
        displayName = "Remove BG",
        supportsMask = true,
    ),
    BLUR_BACKGROUND(
        displayName = "Blur BG",
        supportsMask = true,
        supportsIntensity = true,
    ),
    ENHANCE(
        displayName = "Enhance",
        supportsIntensity = true,
    ),
    UPSCALE_2X(
        displayName = "Upscale 2x",
    ),
    UPSCALE_4X(
        displayName = "Upscale 4x",
    ),
    RESTORE(
        displayName = "Restore",
        supportsIntensity = true,
    ),
    COLORIZE(
        displayName = "Colorize",
        supportsIntensity = true,
    ),
    DEBLUR(
        displayName = "Deblur",
        supportsIntensity = true,
    ),
}

/**
 * Lifecycle state for a remote PC AI job.
 */
@Serializable
enum class AiRemoteJobStatus {
    QUEUED,
    PROCESSING,
    COMPLETED,
    FAILED,
    CANCELLED;

    val isTerminal: Boolean
        get() = this == COMPLETED || this == FAILED || this == CANCELLED
}

/**
 * Request body for `POST /ai/jobs`.
 */
@Serializable
data class AiCreateJobRequest(
    val operation: AiOperationType,
    val fileName: String,
    val imageBase64: String,
    val imageSha256: String,
    val maskPngBase64: String? = null,
    val intensity: Float = 0.75f,
)

/**
 * Response body for `POST /ai/jobs`, `GET /ai/jobs/{id}`, and `POST /ai/jobs/{id}/cancel`.
 */
@Serializable
data class AiJobStatusResponse(
    val jobId: String,
    val operation: AiOperationType,
    val status: AiRemoteJobStatus,
    val progressPercent: Int = 0,
    val statusMessage: String? = null,
    val errorMessage: String? = null,
    val resultSha256: String? = null,
    val resultSizeBytes: Long? = null,
)
