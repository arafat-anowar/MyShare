package com.photosync.desktop

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.photosync.desktop.ui.theme.PhotoSyncSpacing
import com.photosync.desktop.ui.theme.PhotoSyncTheme
import com.photosync.desktop.ui.theme.ThemeMode
import com.photosync.desktop.ui.theme.ThemePreferencesStore
import com.photosync.desktop.ui.theme.resolveIsDarkTheme
import java.awt.Dimension

fun main() = application {
    val windowState = rememberWindowState(
        width = DesktopAppConfig.DEFAULT_WINDOW_WIDTH.dp,
        height = DesktopAppConfig.DEFAULT_WINDOW_HEIGHT.dp,
    )

    Window(
        onCloseRequest = ::exitApplication,
        title = DesktopAppConfig.APP_NAME,
        state = windowState,
    ) {
        window.minimumSize = Dimension(
            DesktopAppConfig.MIN_WINDOW_WIDTH,
            DesktopAppConfig.MIN_WINDOW_HEIGHT,
        )
        PhotoSyncDesktopShell()
    }
}

@Composable
fun PhotoSyncDesktopShell() {
    val preferencesStore = remember { ThemePreferencesStore() }
    var themeMode by remember { mutableStateOf(preferencesStore.loadThemeMode()) }
    val isDark = resolveIsDarkTheme(themeMode, isSystemInDarkTheme())

    PhotoSyncTheme(darkTheme = isDark) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
            contentColor = MaterialTheme.colorScheme.onBackground,
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = "${DesktopAppConfig.APP_NAME} v${DesktopAppConfig.APP_VERSION}",
                    style = MaterialTheme.typography.headlineSmall,
                )
                Text(
                    text = "Protocol v${DesktopAppConfig.protocolVersion}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(PhotoSyncSpacing.lg))
                Row(horizontalArrangement = Arrangement.spacedBy(PhotoSyncSpacing.sm)) {
                    ThemeMode.entries.forEach { mode ->
                        FilterChip(
                            selected = themeMode == mode,
                            onClick = {
                                themeMode = mode
                                preferencesStore.saveThemeMode(mode)
                            },
                            label = { Text(mode.label) },
                        )
                    }
                }
            }
        }
    }
}
