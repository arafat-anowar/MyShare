package com.photosync.desktop

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.photosync.desktop.ui.theme.PhotoSyncTheme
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
    PhotoSyncTheme {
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
            }
        }
    }
}
