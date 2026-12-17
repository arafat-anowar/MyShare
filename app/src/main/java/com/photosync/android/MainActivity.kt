package com.photosync.android

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.photosync.android.ui.navigation.PhotoSyncRootScreen
import com.photosync.android.ui.theme.PhotoSyncTheme

/**
 * Main activity hosting the PhotoSync Compose UI.
 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            PhotoSyncTheme {
                PhotoSyncRootScreen()
            }
        }
    }
}
