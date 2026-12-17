package com.photosync.android.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesomeMosaic
import androidx.compose.material.icons.outlined.Photo
import androidx.compose.material.icons.outlined.PhotoAlbum
import androidx.compose.material.icons.rounded.AutoAwesomeMosaic
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Photo
import androidx.compose.material.icons.rounded.PhotoAlbum
import androidx.compose.ui.graphics.vector.ImageVector

/**
 * Top-level destinations and overlay action in the floating One UI-style pill bar.
 */
enum class PhotoSyncDestination(
    val route: String,
    val label: String,
    val icon: ImageVector,
    val selectedIcon: ImageVector,
) {
    Photos(
        route = "photos",
        label = "Pictures",
        icon = Icons.Outlined.Photo,
        selectedIcon = Icons.Rounded.Photo,
    ),
    Albums(
        route = "albums",
        label = "Albums",
        icon = Icons.Outlined.PhotoAlbum,
        selectedIcon = Icons.Rounded.PhotoAlbum,
    ),
    Collections(
        route = "collections",
        label = "Collections",
        icon = Icons.Outlined.AutoAwesomeMosaic,
        selectedIcon = Icons.Rounded.AutoAwesomeMosaic,
    ),
    Menu(
        route = "menu",
        label = "Menu",
        icon = Icons.Rounded.Menu,
        selectedIcon = Icons.Rounded.Menu,
    ),
}
