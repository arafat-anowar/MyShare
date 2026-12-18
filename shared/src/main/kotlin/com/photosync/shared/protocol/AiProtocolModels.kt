package com.photosync.shared.protocol

import kotlinx.serialization.Serializable

/**
 * AI editing operations executed on the paired desktop PC across V4 (Enhancement/Mask)
 * and V5 (Generative / GPU-accelerated editing).
 */
@Serializable
enum class AiOperationType(
    val displayName: String,
    val requiresMask: Boolean = false,
    val supportsMask: Boolean = false,
    val supportsIntensity: Boolean = false,
    val requiresPrompt: Boolean = false,
    val isGenerativeV5: Boolean = false,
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
    GENERATIVE_ADD(
        displayName = "Add",
        requiresMask = true,
        supportsMask = true,
        requiresPrompt = true,
        isGenerativeV5 = true,
    ),
    GENERATIVE_REPLACE(
        displayName = "Replace",
        requiresMask = true,
        supportsMask = true,
        requiresPrompt = true,
        isGenerativeV5 = true,
    ),
    EXPAND_CANVAS(
        displayName = "Expand",
        isGenerativeV5 = true,
    ),
    SKY_REPLACE(
        displayName = "Sky",
        supportsIntensity = true,
        requiresPrompt = true,
        isGenerativeV5 = true,
    ),
    STYLE_TRANSFER(
        displayName = "Style",
        supportsIntensity = true,
        requiresPrompt = true,
        isGenerativeV5 = true,
    ),
    PROMPT_EDIT(
        displayName = "Prompt",
        supportsIntensity = true,
        requiresPrompt = true,
        isGenerativeV5 = true,
    ),
}

/**
 * Outpainting / canvas expansion direction modes for V5 [AiOperationType.EXPAND_CANVAS].
 */
@Serializable
enum class AiExpandDirection(val label: String) {
    ALL("All sides"),
    WIDE_16_9("Wide 16:9"),
    TALL_9_16("Tall 9:16"),
    LEFT("Left"),
    RIGHT("Right"),
    TOP("Top"),
    BOTTOM("Bottom"),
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
 * Response body for `GET /ai/capabilities` describing paired PC GPU acceleration & V5 readiness.
 */
@Serializable
data class AiCapabilitiesResponse(
    val gpuAvailable: Boolean,
    val gpuName: String,
    val vramGb: Float = 0f,
    val backendName: String = "CUDA",
    val maxUpscaleFactor: Int = 4,
    val supportedOperations: List<AiOperationType> = AiOperationType.entries,
    val unavailableReason: String? = null,
)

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
    val prompt: String? = null,
    val expandDirection: AiExpandDirection? = null,
    val stylePreset: String? = null,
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
