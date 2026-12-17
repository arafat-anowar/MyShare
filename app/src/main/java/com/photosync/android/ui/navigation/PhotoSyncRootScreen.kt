package com.photosync.android.ui.navigation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.photosync.android.ui.home.HomeScreen
import com.photosync.android.ui.home.HomeUiState
import com.photosync.android.ui.theme.PhotoSyncTheme

/**
 * Root scaffold hosting the docked Material 3 navigation bar and top-level destinations.
 */
@Composable
fun PhotoSyncRootScreen(
    modifier: Modifier = Modifier,
    navController: NavHostController = rememberNavController(),
) {
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            PhotoSyncBottomBar(
                currentRoute = currentRoute,
                onSelectDestination = { destination ->
                    navController.navigate(destination.route) {
                        popUpTo(navController.graph.findStartDestination().id) {
                            saveState = true
                        }
                        launchSingleTop = true
                        restoreState = true
                    }
                },
            )
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = PhotoSyncDestination.Photos.route,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            composable(PhotoSyncDestination.Photos.route) {
                HomeScreen(
                    state = HomeUiState(),
                    onStatusClick = {
                        navController.navigate(PhotoSyncDestination.Sync.route) {
                            popUpTo(navController.graph.findStartDestination().id) {
                                saveState = true
                            }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                    onScanQrClick = {
                        navController.navigate(PhotoSyncDestination.Settings.route) {
                            popUpTo(navController.graph.findStartDestination().id) {
                                saveState = true
                            }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                    onRetryClick = {},
                    onOpenSettingsClick = {
                        navController.navigate(PhotoSyncDestination.Settings.route) {
                            popUpTo(navController.graph.findStartDestination().id) {
                                saveState = true
                            }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                )
            }
            composable(PhotoSyncDestination.Albums.route) {
                DestinationPlaceholder(
                    title = "Albums",
                    subtitle = "Choose device folders to back up.",
                )
            }
            composable(PhotoSyncDestination.Sync.route) {
                DestinationPlaceholder(
                    title = "Sync",
                    subtitle = "Backup progress and queue status.",
                )
            }
            composable(PhotoSyncDestination.Settings.route) {
                DestinationPlaceholder(
                    title = "Settings",
                    subtitle = "Pairing and backup preferences.",
                )
            }
        }
    }
}

@Composable
private fun PhotoSyncBottomBar(
    currentRoute: String?,
    onSelectDestination: (PhotoSyncDestination) -> Unit,
) {
    NavigationBar(
        containerColor = MaterialTheme.colorScheme.surface,
        tonalElevation = 0.dp,
    ) {
        PhotoSyncDestination.entries.forEach { destination ->
            val selected = currentRoute == destination.route
            NavigationBarItem(
                selected = selected,
                onClick = { onSelectDestination(destination) },
                icon = {
                    Icon(
                        imageVector = destination.icon,
                        contentDescription = destination.label,
                    )
                },
                label = {
                    Text(
                        text = destination.label,
                        style = MaterialTheme.typography.bodySmall,
                    )
                },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = MaterialTheme.colorScheme.primary,
                    selectedTextColor = MaterialTheme.colorScheme.primary,
                    indicatorColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
            )
        }
    }
}

@Composable
private fun DestinationPlaceholder(
    title: String,
    subtitle: String,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 8.dp),
        )
    }
}

@Preview(name = "Navigation Light")
@Composable
private fun PhotoSyncRootLightPreview() {
    PhotoSyncTheme(darkTheme = false) {
        PhotoSyncRootScreen()
    }
}

@Preview(name = "Navigation Dark")
@Composable
private fun PhotoSyncRootDarkPreview() {
    PhotoSyncTheme(darkTheme = true) {
        PhotoSyncRootScreen()
    }
}
