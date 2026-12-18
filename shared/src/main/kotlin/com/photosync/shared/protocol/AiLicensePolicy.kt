package com.photosync.shared.protocol

/**
 * Enforces license compliance before registering or running any local AI component/model.
 * Only permissive OSI-approved SPDX identifiers (MIT, Apache-2.0, BSD-2-Clause, BSD-3-Clause)
 * are allowed for built-in or local model distribution.
 */
data class AiModelLicenseEntry(
    val componentId: String,
    val displayName: String,
    val licenseSpdx: String,
    val runsLocally: Boolean = true,
)

object AiModelLicenseRegistry {

    val ALLOWED_SPDX_LICENSES: Set<String> = setOf(
        "Apache-2.0",
        "MIT",
        "BSD-2-Clause",
        "BSD-3-Clause",
    )

    val BUILTIN_V4_COMPONENTS: List<AiModelLicenseEntry> = listOf(
        AiModelLicenseEntry(
            componentId = "photosync-inpaint-patch",
            displayName = "PhotoSync Patch-Diffusion Eraser",
            licenseSpdx = "Apache-2.0",
        ),
        AiModelLicenseEntry(
            componentId = "photosync-salient-matte",
            displayName = "PhotoSync GrabCut/Edge Portrait Matting",
            licenseSpdx = "Apache-2.0",
        ),
        AiModelLicenseEntry(
            componentId = "photosync-lanczos-detail",
            displayName = "PhotoSync Lanczos3 Super-Resolution & Deblur",
            licenseSpdx = "Apache-2.0",
        ),
        AiModelLicenseEntry(
            componentId = "photosync-tone-restore",
            displayName = "PhotoSync CLAHE/Colorization Restoration",
            licenseSpdx = "Apache-2.0",
        ),
    )

    val BUILTIN_V5_COMPONENTS: List<AiModelLicenseEntry> = listOf(
        AiModelLicenseEntry(
            componentId = "photosync-gen-inpaint",
            displayName = "PhotoSync Generative Masked Add/Replace Adapter",
            licenseSpdx = "Apache-2.0",
        ),
        AiModelLicenseEntry(
            componentId = "photosync-gen-outpaint",
            displayName = "PhotoSync Canvas Outpainting & Style Adapter",
            licenseSpdx = "Apache-2.0",
        ),
    )

    val BUILTIN_V6_COMPONENTS: List<AiModelLicenseEntry> = listOf(
        AiModelLicenseEntry(
            componentId = "photosync-smart-tagger",
            displayName = "PhotoSync Local Scene & Color Content Tagger",
            licenseSpdx = "Apache-2.0",
        ),
        AiModelLicenseEntry(
            componentId = "photosync-smart-ocr",
            displayName = "PhotoSync Offline Glyph & Document OCR Analyzer",
            licenseSpdx = "Apache-2.0",
        ),
        AiModelLicenseEntry(
            componentId = "photosync-smart-faces",
            displayName = "PhotoSync Local Face Region Clusterer",
            licenseSpdx = "Apache-2.0",
        ),
        AiModelLicenseEntry(
            componentId = "photosync-smart-perceptual",
            displayName = "PhotoSync dHash Duplicate & Laplacian Blur Detector",
            licenseSpdx = "Apache-2.0",
        ),
    )

    fun isPermitted(entry: AiModelLicenseEntry): Boolean =
        entry.licenseSpdx.trim() in ALLOWED_SPDX_LICENSES

    fun requirePermitted(entry: AiModelLicenseEntry) {
        require(isPermitted(entry)) {
            "Rejected AI component '${entry.componentId}' due to unapproved license '${entry.licenseSpdx}'"
        }
    }
}
