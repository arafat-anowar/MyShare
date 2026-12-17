package com.photosync.desktop.ui.theme

import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.junit.Test
import kotlin.test.assertEquals

class ThemeTokensTest {
    @Test
    fun `dark and light color schemes map shared hex tokens`() {
        assertEquals(DarkBackground, DarkColorScheme.background)
        assertEquals(DarkSurface, DarkColorScheme.surface)
        assertEquals(DarkAccent, DarkColorScheme.primary)
        assertEquals(DarkText, DarkColorScheme.onBackground)

        assertEquals(LightBackground, LightColorScheme.background)
        assertEquals(LightSurface, LightColorScheme.surface)
        assertEquals(LightAccent, LightColorScheme.primary)
        assertEquals(LightText, LightColorScheme.onBackground)
    }

    @Test
    fun `spacing and typography match design specification`() {
        assertEquals(4.dp, PhotoSyncSpacing.xs)
        assertEquals(8.dp, PhotoSyncSpacing.sm)
        assertEquals(12.dp, PhotoSyncSpacing.md)
        assertEquals(16.dp, PhotoSyncSpacing.lg)
        assertEquals(24.dp, PhotoSyncSpacing.xl)

        assertEquals(24.sp, PhotoSyncTypography.headlineSmall.fontSize)
        assertEquals(16.sp, PhotoSyncTypography.titleMedium.fontSize)
        assertEquals(14.sp, PhotoSyncTypography.bodyMedium.fontSize)
        assertEquals(12.sp, PhotoSyncTypography.bodySmall.fontSize)
    }
}
