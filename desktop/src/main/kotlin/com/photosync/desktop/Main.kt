package com.photosync.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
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
import com.photosync.desktop.ui.components.DesktopDestination
import com.photosync.desktop.ui.components.DesktopSidebar
import com.photosync.desktop.ui.components.SidebarLayoutMetrics
import com.photosync.desktop.ui.components.SidebarStorageState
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
    var selectedDestination by remember { mutableStateOf(DesktopDestination.PHOTOS) }
    val isDark = resolveIsDarkTheme(themeMode, isSystemInDarkTheme())

    PhotoSyncTheme(darkTheme = isDark) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
            contentColor = MaterialTheme.colorScheme.onBackground,
        ) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val sidebarCollapsed = SidebarLayoutMetrics.isCollapsed(maxWidth)
                Row(modifier = Modifier.fillMaxSize()) {
                    DesktopSidebar(
                        selectedDestination = selectedDestination,
                        onSelectDestination = { selectedDestination = it },
                        storageState = SidebarStorageState(),
                        collapsed = sidebarCollapsed,
                    )
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .fillMaxHeight()
                            .background(MaterialTheme.colorScheme.outline),
                    )
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .padding(PhotoSyncSpacing.xl),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = selectedDestination.label,
                            style = MaterialTheme.typography.headlineSmall,
                        )
                        Spacer(modifier = Modifier.height(PhotoSyncSpacing.xs))
                        Text(
                            text = "${DesktopAppConfig.APP_NAME} v${DesktopAppConfig.APP_VERSION}",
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
    }
}
