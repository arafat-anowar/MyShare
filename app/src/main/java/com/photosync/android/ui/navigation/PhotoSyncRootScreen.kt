package com.photosync.android.ui.navigation

import android.net.Uri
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.photosync.android.data.SyncMediaEntity
import com.photosync.android.data.SyncSummaryCounts
import com.photosync.android.sync.BackupProgressState
import com.photosync.android.ui.albums.AlbumDetailScreen
import com.photosync.android.ui.albums.AlbumSummaryItem
import com.photosync.android.ui.albums.AlbumsScreen
import com.photosync.android.ui.home.HomeScreen
import com.photosync.android.ui.home.HomeUiState
import com.photosync.android.ui.pairing.ManualConnectDialog
import com.photosync.android.ui.pairing.PairingScreen
import com.photosync.android.ui.settings.SettingsScreen
import com.photosync.android.ui.settings.SettingsUiState
import com.photosync.android.ui.settings.ThemeMode
import com.photosync.android.ui.sync.SyncScreen
import com.photosync.android.ui.theme.PhotoSyncTheme
import com.photosync.android.ui.viewer.MediaViewerScreen
import com.photosync.shared.protocol.PairingQrPayload
import kotlinx.coroutines.launch

private const val ROUTE_PAIRING = "pairing"
private const val ROUTE_ALBUM_DETAIL = "album/{albumName}"
private const val ROUTE_VIEWER = "viewer/{mediaId}?album={albumName}"

/**
 * Root scaffold hosting the docked Material 3 navigation bar and top-level destinations.
 */
@Composable
fun PhotoSyncRootScreen(
    modifier: Modifier = Modifier,
    navController: NavHostController = rememberNavController(),
    homeState: HomeUiState = HomeUiState(),
    settingsState: SettingsUiState = SettingsUiState(),
    albums: List<AlbumSummaryItem> = emptyList(),
    summaryCounts: SyncSummaryCounts = SyncSummaryCounts(),
    backupProgress: BackupProgressState = BackupProgressState(),
    failedItems: List<SyncMediaEntity> = emptyList(),
    isCheckingConnection: Boolean = false,
    isBackupPaused: Boolean = false,
    onRetryConnectionClick: () -> Unit = {},
    onSyncNowClick: () -> Unit = {},
    onTogglePauseClick: () -> Unit = {},
    onRetryFailedClick: () -> Unit = {},
    onRequestMediaPermissionClick: () -> Unit = {},
    onOpenAppSettingsClick: () -> Unit = {},
    onToggleAlbumBackup: (String, Boolean) -> Unit = { _, _ -> },
    onWifiOnlyChange: (Boolean) -> Unit = {},
    onChargingOnlyChange: (Boolean) -> Unit = {},
    onBackupVideosChange: (Boolean) -> Unit = {},
    onThemeModeChange: (ThemeMode) -> Unit = {},
    onUnpairClick: () -> Unit = {},
    onPairWithQr: suspend (PairingQrPayload) -> Result<Unit> = { Result.success(Unit) },
    onReconnectManual: suspend (String, String) -> Result<Unit> = { _, _ -> Result.success(Unit) },
) {
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    val showBottomBar = currentRoute in PhotoSyncDestination.entries.map { it.route }
    val coroutineScope = rememberCoroutineScope()

    var isPairing by remember { mutableStateOf(false) }
    var pairingError by remember { mutableStateOf<String?>(null) }
    var showManualDialog by remember { mutableStateOf(false) }

    val navigateToTab: (PhotoSyncDestination) -> Unit = { destination ->
        navController.navigate(destination.route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    val openPairing: () -> Unit = {
        pairingError = null
        navController.navigate(ROUTE_PAIRING) {
            launchSingleTop = true
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            if (showBottomBar) {
                PhotoSyncBottomBar(
                    currentRoute = currentRoute,
                    onSelectDestination = navigateToTab,
                )
            }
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
                    state = homeState,
                    onStatusClick = { navigateToTab(PhotoSyncDestination.Sync) },
                    onScanQrClick = openPairing,
                    onRetryClick = onRetryConnectionClick,
                    onRequestMediaPermissionClick = onRequestMediaPermissionClick,
                    onOpenSettingsClick = onOpenAppSettingsClick,
                    onPhotoClick = { item ->
                        navController.navigate("viewer/${item.mediaStoreId}") {
                            launchSingleTop = true
                        }
                    },
                    onSyncSelectedClick = { onSyncNowClick() },
                )
            }
            composable(PhotoSyncDestination.Albums.route) {
                AlbumsScreen(
                    albums = albums,
                    onAlbumClick = { albumName ->
                        navController.navigate("album/${Uri.encode(albumName)}") {
                            launchSingleTop = true
                        }
                    },
                    onToggleAlbumBackup = onToggleAlbumBackup,
                )
            }
            composable(
                route = ROUTE_ALBUM_DETAIL,
                arguments = listOf(navArgument("albumName") { type = NavType.StringType }),
            ) { entry ->
                val encoded = entry.arguments?.getString("albumName").orEmpty()
                val albumName = Uri.decode(encoded)
                val albumSummary = albums.firstOrNull { it.albumName == albumName }
                val albumItems = homeState.mediaItems.filter { it.albumName == albumName }
                AlbumDetailScreen(
                    albumName = albumName,
                    items = albumItems,
                    backupEnabled = albumSummary?.backupEnabled ?: true,
                    onBackClick = { navController.popBackStack() },
                    onToggleBackup = { enabled -> onToggleAlbumBackup(albumName, enabled) },
                    onPhotoClick = { item ->
                        navController.navigate("viewer/${item.mediaStoreId}?album=${Uri.encode(albumName)}") {
                            launchSingleTop = true
                        }
                    },
                )
            }
            composable(
                route = ROUTE_VIEWER,
                arguments = listOf(
                    navArgument("mediaId") { type = NavType.LongType },
                    navArgument("albumName") {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = null
                    },
                ),
            ) { entry ->
                val mediaId = entry.arguments?.getLong("mediaId") ?: -1L
                val encodedAlbum = entry.arguments?.getString("albumName")
                val viewerItems = if (!encodedAlbum.isNullOrBlank()) {
                    val decoded = Uri.decode(encodedAlbum)
                    homeState.mediaItems.filter { it.albumName == decoded }
                } else {
                    homeState.mediaItems
                }
                val startIndex = viewerItems.indexOfFirst { it.mediaStoreId == mediaId }.coerceAtLeast(0)
                MediaViewerScreen(
                    items = viewerItems,
                    initialIndex = startIndex,
                    onBackClick = { navController.popBackStack() },
                    onSyncNowClick = { onSyncNowClick() },
                )
            }
            composable(PhotoSyncDestination.Sync.route) {
                SyncScreen(
                    status = homeState.pcStatus,
                    pairedPcName = settingsState.pairedPcName,
                    pairedPcAddress = settingsState.pairedPcAddress,
                    isCheckingConnection = isCheckingConnection,
                    isPaused = isBackupPaused,
                    summaryCounts = summaryCounts,
                    progressState = backupProgress,
                    failedItems = failedItems,
                    onSyncNowClick = onSyncNowClick,
                    onTogglePauseClick = onTogglePauseClick,
                    onCheckConnectionClick = onRetryConnectionClick,
                    onPairOrUpdateIpClick = openPairing,
                    onRetryFailedClick = onRetryFailedClick,
                )
            }
            composable(PhotoSyncDestination.Settings.route) {
                SettingsScreen(
                    state = settingsState,
                    onPairClick = openPairing,
                    onWifiOnlyChange = onWifiOnlyChange,
                    onChargingOnlyChange = onChargingOnlyChange,
                    onBackupVideosChange = onBackupVideosChange,
                    onThemeModeChange = onThemeModeChange,
                    onUnpairClick = onUnpairClick,
                )
            }
            composable(ROUTE_PAIRING) {
                PairingScreen(
                    isPairing = isPairing,
                    errorMessage = pairingError,
                    onBackClick = { navController.popBackStack() },
                    onQrScanned = { payload ->
                        if (isPairing) return@PairingScreen
                        coroutineScope.launch {
                            isPairing = true
                            pairingError = null
                            onPairWithQr(payload)
                                .onSuccess { navController.popBackStack() }
                                .onFailure { err -> pairingError = err.message ?: "Pairing failed." }
                            isPairing = false
                        }
                    },
                    onManualIpClick = {
                        pairingError = null
                        showManualDialog = true
                    },
                    onInvalidQr = { message ->
                        pairingError = message
                    },
                )
            }
        }
    }

    if (showManualDialog) {
        val currentIp = settingsState.pairedPcAddress?.substringBefore(':').orEmpty()
        val currentPort = settingsState.pairedPcAddress?.substringAfter(':', "8443") ?: "8443"
        ManualConnectDialog(
            isAlreadyPaired = settingsState.isPaired,
            initialHost = currentIp,
            initialPort = currentPort,
            isConnecting = isPairing,
            onDismiss = { showManualDialog = false },
            onPairManual = { payload ->
                if (isPairing) return@ManualConnectDialog
                coroutineScope.launch {
                    isPairing = true
                    pairingError = null
                    onPairWithQr(payload)
                        .onSuccess {
                            showManualDialog = false
                            navController.popBackStack()
                        }
                        .onFailure { err ->
                            showManualDialog = false
                            pairingError = err.message ?: "Manual pairing failed."
                        }
                    isPairing = false
                }
            },
            onReconnectManual = { host, port ->
                if (isPairing) return@ManualConnectDialog
                coroutineScope.launch {
                    isPairing = true
                    pairingError = null
                    onReconnectManual(host, port)
                        .onSuccess {
                            showManualDialog = false
                            navController.popBackStack()
                        }
                        .onFailure { err ->
                            showManualDialog = false
                            pairingError = err.message ?: "Could not reconnect."
                        }
                    isPairing = false
                }
            },
        )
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
