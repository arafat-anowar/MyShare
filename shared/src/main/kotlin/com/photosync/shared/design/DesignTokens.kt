package com.photosync.shared.design

/**
 * Shared PhotoSync color, typography, spacing, and shape tokens
 * defined from design-mobile.md and reused across desktop and mobile.
 */
object PhotoSyncColorTokens {
    object Dark {
        const val BACKGROUND = 0xFF10151CL
        const val SURFACE = 0xFF1A212BL
        const val TEXT = 0xFFE8EDF4L
        const val MUTED_TEXT = 0xFF93A0B1L
        const val ACCENT = 0xFF4D8DFFL
        const val SYNCED = 0xFF3CC48AL
        const val PENDING = 0xFFF0B44CL
        const val FAILED = 0xFFF06A6AL
    }

    object Light {
        const val BACKGROUND = 0xFFF5F7FAL
        const val SURFACE = 0xFFFFFFFFL
        const val TEXT = 0xFF141A22L
        const val MUTED_TEXT = 0xFF5B6676L
        const val ACCENT = 0xFF1F63E0L
        const val SYNCED = 0xFF1E9A66L
        const val PENDING = 0xFFB87A10L
        const val FAILED = 0xFFD13F3FL
    }
}

object PhotoSyncSpacingTokens {
    const val XS = 4
    const val SM = 8
    const val MD = 12
    const val LG = 16
    const val XL = 24
}

object PhotoSyncRadiusTokens {
    const val THUMBNAIL = 4
    const val CARD = 12
    const val SHEET = 24
}

object PhotoSyncTypographyTokens {
    const val FONT_FAMILY_NAME = "Manrope"
    const val TITLE_SP = 24
    const val SECTION_SP = 16
    const val BODY_SP = 14
    const val CAPTION_SP = 12
}
