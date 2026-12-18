package com.photosync.desktop.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.photosync.shared.design.PhotoSyncRadiusTokens
import com.photosync.shared.design.PhotoSyncSpacingTokens

@Immutable
data class SyncStatusColors(
    val synced: Color,
    val pending: Color,
    val failed: Color,
)

object PhotoSyncSpacing {
    val xs = PhotoSyncSpacingTokens.XS.dp
    val sm = PhotoSyncSpacingTokens.SM.dp
    val md = PhotoSyncSpacingTokens.MD.dp
    val lg = PhotoSyncSpacingTokens.LG.dp
    val xl = PhotoSyncSpacingTokens.XL.dp
}

val PhotoSyncShapes = Shapes(
    extraSmall = RoundedCornerShape(PhotoSyncRadiusTokens.THUMBNAIL.dp),
    small = RoundedCornerShape(PhotoSyncRadiusTokens.THUMBNAIL.dp),
    medium = RoundedCornerShape(PhotoSyncRadiusTokens.CARD.dp),
    large = RoundedCornerShape(PhotoSyncRadiusTokens.SHEET.dp),
)

val LocalSyncStatusColors = staticCompositionLocalOf {
    SyncStatusColors(
        synced = LightSynced,
        pending = LightPending,
        failed = LightFailed,
    )
}

internal val DarkColorScheme = darkColorScheme(
    primary = DarkAccent,
    onPrimary = DarkBackground,
    primaryContainer = DarkAccent.copy(alpha = 0.18f),
    onPrimaryContainer = DarkText,
    background = DarkBackground,
    onBackground = DarkText,
    surface = DarkSurface,
    onSurface = DarkText,
    surfaceVariant = Color(0xFF222B37),
    onSurfaceVariant = DarkMutedText,
    outline = DarkMutedText.copy(alpha = 0.22f),
    error = DarkFailed,
)

internal val LightColorScheme = lightColorScheme(
    primary = LightAccent,
    onPrimary = Color.White,
    primaryContainer = LightAccent.copy(alpha = 0.12f),
    onPrimaryContainer = LightText,
    background = LightBackground,
    onBackground = LightText,
    surface = LightSurface,
    onSurface = LightText,
    surfaceVariant = Color(0xFFEAF0F6),
    onSurfaceVariant = LightMutedText,
    outline = LightMutedText.copy(alpha = 0.24f),
    error = LightFailed,
)

@Composable
fun PhotoSyncTheme(
    darkTheme: Boolean = false,
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val statusColors = if (darkTheme) {
        SyncStatusColors(synced = DarkSynced, pending = DarkPending, failed = DarkFailed)
    } else {
        SyncStatusColors(synced = LightSynced, pending = LightPending, failed = LightFailed)
    }

    CompositionLocalProvider(
        LocalSyncStatusColors provides statusColors,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = PhotoSyncTypography,
            shapes = PhotoSyncShapes,
            content = content,
        )
    }
}
