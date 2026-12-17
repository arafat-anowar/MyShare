package com.photosync.android

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.photosync.android.ui.components.PcConnectionStatus
import com.photosync.android.ui.home.HomeBodyState
import com.photosync.android.ui.home.HomeUiState
import com.photosync.android.ui.navigation.PhotoSyncRootScreen
import com.photosync.android.ui.settings.SettingsUiState
import com.photosync.android.ui.settings.ThemeMode
import com.photosync.android.ui.theme.PhotoSyncTheme

/**
 * Main activity hosting the PhotoSync Compose UI.
 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val pairingRepository = (application as PhotoSyncApp).pairingRepository

        setContent {
            val credentials by pairingRepository.credentials.collectAsStateWithLifecycle()
            var settingsState by remember { mutableStateOf(SettingsUiState()) }

            val mergedSettings = settingsState.copy(
                pairedPcName = credentials?.serverName,
                pairedPcAddress = credentials?.let { "${it.ip}:${it.port}" },
            )
            val homeState = HomeUiState(
                pcStatus = if (credentials != null) PcConnectionStatus.Online else PcConnectionStatus.NotPaired,
                bodyState = if (credentials != null) HomeBodyState.Ready else HomeBodyState.NotPaired,
                pairedPcName = credentials?.serverName,
            )

            val useDarkTheme = when (mergedSettings.themeMode) {
                ThemeMode.System -> isSystemInDarkTheme()
                ThemeMode.Light -> false
                ThemeMode.Dark -> true
            }

            PhotoSyncTheme(darkTheme = useDarkTheme) {
                PhotoSyncRootScreen(
                    homeState = homeState,
                    settingsState = mergedSettings,
                    onWifiOnlyChange = { settingsState = settingsState.copy(wifiOnly = it) },
                    onChargingOnlyChange = { settingsState = settingsState.copy(chargingOnly = it) },
                    onBackupVideosChange = { settingsState = settingsState.copy(backupVideos = it) },
                    onThemeModeChange = { settingsState = settingsState.copy(themeMode = it) },
                    onUnpairClick = { pairingRepository.unpair() },
                    onPairWithQr = { qr -> pairingRepository.pairWithQr(qr).map { } },
                    onReconnectManual = { host, port ->
                        pairingRepository.reconnectManual(host, port).map { }
                    },
                )
            }
        }
    }
}
