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
        setContent {
            var settingsState by remember { mutableStateOf(SettingsUiState()) }
            val useDarkTheme = when (settingsState.themeMode) {
                ThemeMode.System -> isSystemInDarkTheme()
                ThemeMode.Light -> false
                ThemeMode.Dark -> true
            }

            PhotoSyncTheme(darkTheme = useDarkTheme) {
                PhotoSyncRootScreen(
                    homeState = HomeUiState(pairedPcName = settingsState.pairedPcName),
                    settingsState = settingsState,
                    onWifiOnlyChange = { settingsState = settingsState.copy(wifiOnly = it) },
                    onChargingOnlyChange = { settingsState = settingsState.copy(chargingOnly = it) },
                    onBackupVideosChange = { settingsState = settingsState.copy(backupVideos = it) },
                    onThemeModeChange = { settingsState = settingsState.copy(themeMode = it) },
                    onUnpairClick = {
                        settingsState = settingsState.copy(
                            pairedPcName = null,
                            pairedPcAddress = null,
                        )
                    },
                )
            }
        }
    }
}
