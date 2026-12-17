package com.photosync.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.photosync.desktop.server.PhotoSyncServer
import com.photosync.desktop.ui.components.DesktopDestination
import com.photosync.desktop.ui.components.DesktopSidebar
import com.photosync.desktop.ui.components.SidebarLayoutMetrics
import com.photosync.desktop.ui.components.SidebarStorageState
import com.photosync.desktop.ui.screens.AlbumsScreenShell
import com.photosync.desktop.ui.screens.DevicesScreenShell
import com.photosync.desktop.ui.screens.HistoryScreenShell
import com.photosync.desktop.ui.screens.PhotosHomeScreen
import com.photosync.desktop.ui.screens.PhotosScreenState
import com.photosync.desktop.ui.screens.SettingsScreenShell
import com.photosync.desktop.ui.theme.PhotoSyncTheme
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
    val server = remember { PhotoSyncServer() }
    var themeMode by remember { mutableStateOf(preferencesStore.loadThemeMode()) }
    var selectedDestination by remember { mutableStateOf(DesktopDestination.PHOTOS) }
    var photosState by remember { mutableStateOf(PhotosScreenState()) }
    val isDark = resolveIsDarkTheme(themeMode, isSystemInDarkTheme())

    DisposableEffect(server) {
        runCatching { server.start() }
        onDispose { server.close() }
    }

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
                    Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                        when (selectedDestination) {
                            DesktopDestination.PHOTOS -> PhotosHomeScreen(
                                state = photosState,
                                onSearchQueryChange = { photosState = photosState.copy(searchQuery = it) },
                                onThumbnailSizeChange = { photosState = photosState.copy(thumbnailSizeDp = it) },
                                onShowPairingQr = { selectedDestination = DesktopDestination.DEVICES },
                                onChangeBackupFolder = { selectedDestination = DesktopDestination.SETTINGS },
                            )
                            DesktopDestination.ALBUMS -> AlbumsScreenShell()
                            DesktopDestination.DEVICES -> DevicesScreenShell()
                            DesktopDestination.HISTORY -> HistoryScreenShell()
                            DesktopDestination.SETTINGS -> SettingsScreenShell(
                                themeMode = themeMode,
                                onThemeModeChange = { mode ->
                                    themeMode = mode
                                    preferencesStore.saveThemeMode(mode)
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}
