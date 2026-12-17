package com.photosync.android.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.ui.graphics.vector.ImageVector

/**
 * Top-level destinations in the docked Material 3 navigation bar (design-mobile.md).
 */
enum class PhotoSyncDestination(
    val route: String,
    val label: String,
    val icon: ImageVector,
) {
    Photos(
        route = "photos",
        label = "Photos",
        icon = Icons.Rounded.PhotoLibrary,
    ),
    Albums(
        route = "albums",
        label = "Albums",
        icon = Icons.Rounded.Folder,
    ),
    Sync(
        route = "sync",
        label = "Sync",
        icon = Icons.Rounded.Sync,
    ),
    Settings(
        route = "settings",
        label = "Settings",
        icon = Icons.Rounded.Settings,
    ),
}
