package com.photosync.shared.design

import org.junit.Test
import kotlin.test.assertEquals

class DesignTokensTest {
    @Test
    fun `dark and light color tokens match design specification`() {
        assertEquals(0xFF10151CL, PhotoSyncColorTokens.Dark.BACKGROUND)
        assertEquals(0xFF1A212BL, PhotoSyncColorTokens.Dark.SURFACE)
        assertEquals(0xFFE8EDF4L, PhotoSyncColorTokens.Dark.TEXT)
        assertEquals(0xFF93A0B1L, PhotoSyncColorTokens.Dark.MUTED_TEXT)
        assertEquals(0xFF4D8DFFL, PhotoSyncColorTokens.Dark.ACCENT)
        assertEquals(0xFF3CC48AL, PhotoSyncColorTokens.Dark.SYNCED)
        assertEquals(0xFFF0B44CL, PhotoSyncColorTokens.Dark.PENDING)
        assertEquals(0xFFF06A6AL, PhotoSyncColorTokens.Dark.FAILED)

        assertEquals(0xFFF5F7FAL, PhotoSyncColorTokens.Light.BACKGROUND)
        assertEquals(0xFFFFFFFFL, PhotoSyncColorTokens.Light.SURFACE)
        assertEquals(0xFF141A22L, PhotoSyncColorTokens.Light.TEXT)
        assertEquals(0xFF5B6676L, PhotoSyncColorTokens.Light.MUTED_TEXT)
        assertEquals(0xFF1F63E0L, PhotoSyncColorTokens.Light.ACCENT)
        assertEquals(0xFF1E9A66L, PhotoSyncColorTokens.Light.SYNCED)
        assertEquals(0xFFB87A10L, PhotoSyncColorTokens.Light.PENDING)
        assertEquals(0xFFD13F3FL, PhotoSyncColorTokens.Light.FAILED)
    }

    @Test
    fun `spacing, radius, and type scale tokens match design specification`() {
        assertEquals(4, PhotoSyncSpacingTokens.XS)
        assertEquals(8, PhotoSyncSpacingTokens.SM)
        assertEquals(12, PhotoSyncSpacingTokens.MD)
        assertEquals(16, PhotoSyncSpacingTokens.LG)
        assertEquals(24, PhotoSyncSpacingTokens.XL)

        assertEquals(4, PhotoSyncRadiusTokens.THUMBNAIL)
        assertEquals(12, PhotoSyncRadiusTokens.CARD)
        assertEquals(24, PhotoSyncRadiusTokens.SHEET)

        assertEquals(24, PhotoSyncTypographyTokens.TITLE_SP)
        assertEquals(16, PhotoSyncTypographyTokens.SECTION_SP)
        assertEquals(14, PhotoSyncTypographyTokens.BODY_SP)
        assertEquals(12, PhotoSyncTypographyTokens.CAPTION_SP)
    }
}
