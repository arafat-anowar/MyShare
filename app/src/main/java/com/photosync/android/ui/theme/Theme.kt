package com.photosync.android.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

@Immutable
data class SyncStatusColors(
    val synced: Color,
    val pending: Color,
    val failed: Color,
)

@Immutable
data class GalleryChromeColors(
    val pillBackground: Color,
    val pillIndicator: Color,
    val pillBorder: Color,
    val menuBackground: Color,
    val collectionsTintStart: Color,
    val collectionsTintEnd: Color,
)

val LocalSyncStatusColors = staticCompositionLocalOf {
    SyncStatusColors(
        synced = LightSynced,
        pending = LightPending,
        failed = LightFailed,
    )
}

val LocalGalleryChromeColors = staticCompositionLocalOf {
    GalleryChromeColors(
        pillBackground = LightPillSurface,
        pillIndicator = LightPillIndicator,
        pillBorder = LightPillBorder,
        menuBackground = LightMenuSurface,
        collectionsTintStart = Color(0xFFE0F3FC),
        collectionsTintEnd = Color(0xFFF6FAFD),
    )
}

private val DarkColorScheme = darkColorScheme(
    primary = DarkAccent,
    onPrimary = DarkBackground,
    background = DarkBackground,
    onBackground = DarkText,
    surface = DarkSurface,
    onSurface = DarkText,
    surfaceVariant = DarkSurface,
    onSurfaceVariant = DarkMutedText,
    error = DarkFailed,
)

private val LightColorScheme = lightColorScheme(
    primary = LightAccent,
    onPrimary = Color.White,
    background = LightBackground,
    onBackground = LightText,
    surface = LightSurface,
    onSurface = LightText,
    surfaceVariant = LightSurface,
    onSurfaceVariant = LightMutedText,
    error = LightFailed,
)

@Composable
fun PhotoSyncTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val statusColors = if (darkTheme) {
        SyncStatusColors(synced = DarkSynced, pending = DarkPending, failed = DarkFailed)
    } else {
        SyncStatusColors(synced = LightSynced, pending = LightPending, failed = LightFailed)
    }
    val chromeColors = if (darkTheme) {
        GalleryChromeColors(
            pillBackground = DarkPillSurface,
            pillIndicator = DarkPillIndicator,
            pillBorder = DarkPillBorder,
            menuBackground = DarkMenuSurface,
            collectionsTintStart = Color(0xFF142433),
            collectionsTintEnd = DarkBackground,
        )
    } else {
        GalleryChromeColors(
            pillBackground = LightPillSurface,
            pillIndicator = LightPillIndicator,
            pillBorder = LightPillBorder,
            menuBackground = LightMenuSurface,
            collectionsTintStart = Color(0xFFDEF1FC),
            collectionsTintEnd = LightBackground,
        )
    }

    androidx.compose.runtime.CompositionLocalProvider(
        LocalSyncStatusColors provides statusColors,
        LocalGalleryChromeColors provides chromeColors,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = PhotoSyncTypography,
            content = content,
        )
    }
}
