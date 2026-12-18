package com.photosync.android.ui.navigation

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.photosync.android.PhotoSyncApp
import com.photosync.android.ai.AiMaskStroke
import com.photosync.android.data.AiJobEntity
import com.photosync.android.data.AlbumGroupSummary
import com.photosync.android.data.CustomAlbumRepository
import com.photosync.android.data.CustomAlbumSummary
import com.photosync.android.data.FaceClusterEntity
import com.photosync.android.data.SyncMediaEntity
import com.photosync.android.data.SyncSummaryCounts
import com.photosync.android.editor.PhotoEditState
import com.photosync.android.media.GpsCoordinateExtractor
import com.photosync.android.search.MediaSearchEngine
import com.photosync.android.search.MediaSearchQuery
import com.photosync.android.smart.SmartCleanupEngine
import com.photosync.android.sync.BackupProgressState
import com.photosync.android.ui.ai.AiStudioScreen
import com.photosync.android.ui.albums.AlbumDetailScreen
import com.photosync.android.ui.albums.AlbumGroupDetailScreen
import com.photosync.android.ui.albums.AlbumSummaryItem
import com.photosync.android.ui.albums.AlbumsScreen
import com.photosync.android.ui.albums.CustomAlbumDetailScreen
import com.photosync.android.ui.albums.GroupableAlbumOption
import com.photosync.android.ui.collections.CollectionsScreen
import com.photosync.android.ui.collections.MediaLibraryFilters
import com.photosync.android.ui.collections.ShotTypesScreen
import com.photosync.android.ui.collections.StudioScreen
import com.photosync.android.ui.components.FloatingGalleryBottomBar
import com.photosync.android.ui.components.GalleryMenuOverlay
import com.photosync.android.ui.components.PcConnectionStatus
import com.photosync.android.ui.editor.EditorScreen
import com.photosync.android.ui.home.HomeScreen
import com.photosync.android.ui.home.HomeUiState
import com.photosync.android.ui.locations.LocationsScreen
import com.photosync.android.ui.pairing.ManualConnectDialog
import com.photosync.android.ui.pairing.PairingScreen
import com.photosync.android.ui.privacy.PrivateAlbumScreen
import com.photosync.android.ui.restore.RestoreScreen
import com.photosync.android.ui.search.SearchScreen
import com.photosync.android.ui.settings.SettingsScreen
import com.photosync.android.ui.settings.SettingsUiState
import com.photosync.android.ui.settings.ThemeMode
import com.photosync.android.ui.smart.PeopleScreen
import com.photosync.android.ui.smart.SmartCleanupScreen
import com.photosync.android.ui.space.FreeUpSpaceScreen
import com.photosync.android.ui.sync.SyncScreen
import com.photosync.android.ui.theme.PhotoSyncTheme
import com.photosync.android.ui.trash.TrashScreen
import com.photosync.android.ui.viewer.MediaViewerScreen
import com.photosync.shared.protocol.AiCapabilitiesResponse
import com.photosync.shared.protocol.AiExpandDirection
import com.photosync.shared.protocol.AiOperationType
import com.photosync.shared.protocol.PairingQrPayload
import com.photosync.shared.protocol.RemoteMediaItem
import kotlinx.coroutines.launch

private const val ROUTE_PAIRING = "pairing"
private const val ROUTE_SYNC = "sync"
private const val ROUTE_SETTINGS = "settings"
private const val ROUTE_SEARCH = "search"
private const val ROUTE_TRASH = "trash"
private const val ROUTE_PRIVATE = "private"
private const val ROUTE_RESTORE = "restore"
private const val ROUTE_FREE_SPACE = "free_space"
private const val ROUTE_LOCATIONS = "locations"
private const val ROUTE_SHOT_TYPES = "shot_types"
private const val ROUTE_STUDIO = "studio"
private const val ROUTE_EDITOR = "editor/{mediaId}"
private const val ROUTE_AI_STUDIO = "ai_studio/{mediaId}"
private const val ROUTE_SMART_CLEANUP = "smart_cleanup"
private const val ROUTE_PEOPLE = "people"
private const val ROUTE_ALBUM_DETAIL = "album/{albumName}"
private const val ROUTE_CUSTOM_ALBUM = "custom/{albumId}"
private const val ROUTE_ALBUM_GROUP = "group/{groupId}"
private const val ROUTE_FILTER = "filter/{filterType}"
private const val ROUTE_VIEWER = "viewer/{mediaId}?album={albumName}&filter={filterType}&search={fromSearch}&customId={customAlbumId}&private={fromPrivate}&locationKey={locationKey}"

/**
 * Root container hosting the One UI floating pill navigation bar, translucent Menu sheet,
 * and full-screen gallery & sync flows.
 */
@Composable
fun PhotoSyncRootScreen(
    modifier: Modifier = Modifier,
    navController: NavHostController = rememberNavController(),
    homeState: HomeUiState = HomeUiState(),
    settingsState: SettingsUiState = SettingsUiState(),
    albums: List<AlbumSummaryItem> = emptyList(),
    customAlbums: List<CustomAlbumSummary> = emptyList(),
    albumGroups: List<AlbumGroupSummary> = emptyList(),
    hiddenItems: List<SyncMediaEntity> = emptyList(),
    locatedMedia: List<SyncMediaEntity> = emptyList(),
    trashedItems: List<SyncMediaEntity> = emptyList(),
    summaryCounts: SyncSummaryCounts = SyncSummaryCounts(),
    backupProgress: BackupProgressState = BackupProgressState(),
    failedItems: List<SyncMediaEntity> = emptyList(),
    isCheckingConnection: Boolean = false,
    isBackupPaused: Boolean = false,
    isPrivateUnlocked: Boolean = false,
    isBiometricAvailable: Boolean = false,
    privateAuthError: String? = null,
    onRetryConnectionClick: () -> Unit = {},
    onSyncNowClick: () -> Unit = {},
    onTogglePauseClick: () -> Unit = {},
    onRetryFailedClick: () -> Unit = {},
    onRequestMediaPermissionClick: () -> Unit = {},
    onOpenAppSettingsClick: () -> Unit = {},
    onToggleAlbumBackup: (String, Boolean) -> Unit = { _, _ -> },
    onToggleFavorite: (SyncMediaEntity) -> Unit = {},
    onMoveToPrivate: (Set<Long>) -> Unit = {},
    onRemoveFromPrivate: (Set<Long>) -> Unit = {},
    onRequestPrivateUnlock: () -> Unit = {},
    onFallbackPrivateUnlock: () -> Unit = {},
    onLockPrivate: () -> Unit = {},
    onPrivateAreaActiveChange: (Boolean) -> Unit = {},
    onMoveToTrash: (Set<Long>) -> Unit = {},
    onRestoreFromTrash: (Set<Long>) -> Unit = {},
    onDeleteForeverFromTrash: (List<SyncMediaEntity>) -> Unit = {},
    onCreateCustomAlbum: (String, Set<Long>) -> Unit = { _, _ -> },
    onRenameCustomAlbum: (Long, String) -> Unit = { _, _ -> },
    onDeleteCustomAlbum: (Long) -> Unit = {},
    onAddToCustomAlbum: (Long, Set<Long>) -> Unit = { _, _ -> },
    onRemoveFromCustomAlbum: (Long, Set<Long>) -> Unit = { _, _ -> },
    onCreateAlbumGroup: (String, Set<String>) -> Unit = { _, _ -> },
    onCreateSubGroup: (Long, String, Set<String>) -> Unit = { _, _, _ -> },
    onMoveGroupToParent: (Long, Long?) -> Unit = { _, _ -> },
    onMoveAlbumBetweenGroups: (Long, Long, String) -> Unit = { _, _, _ -> },
    onRenameAlbumGroup: (Long, String) -> Unit = { _, _ -> },
    onDeleteAlbumGroup: (Long) -> Unit = {},
    onAddAlbumsToGroup: (Long, Set<String>) -> Unit = { _, _ -> },
    onRemoveAlbumsFromGroup: (Long, Set<String>) -> Unit = { _, _ -> },
    onWifiOnlyChange: (Boolean) -> Unit = {},
    onChargingOnlyChange: (Boolean) -> Unit = {},
    onBackupVideosChange: (Boolean) -> Unit = {},
    onThemeModeChange: (ThemeMode) -> Unit = {},
    onUnpairClick: () -> Unit = {},
    onPairWithQr: suspend (PairingQrPayload) -> Result<Unit> = { Result.success(Unit) },
    onReconnectManual: suspend (String, String) -> Result<Unit> = { _, _ -> Result.success(Unit) },
    onLoadRemoteMedia: suspend () -> Result<List<RemoteMediaItem>> = { Result.success(emptyList()) },
    onRestoreRemoteItem: suspend (RemoteMediaItem) -> Result<Unit> = { Result.success(Unit) },
    onVerifySyncedForFreeUpSpace: suspend () -> Result<List<SyncMediaEntity>> = { Result.success(emptyList()) },
    onFreeUpSpaceItems: (List<SyncMediaEntity>) -> Unit = {},
    onAppLockChange: (Boolean) -> Unit = {},
    onLockOnBackgroundChange: (Boolean) -> Unit = {},
    privacyError: String? = null,
    onSaveEditedCopy: suspend (SyncMediaEntity, PhotoEditState) -> Result<Unit> = { _, _ -> Result.success(Unit) },
    aiJobs: List<AiJobEntity> = emptyList(),
    pcGpuCapabilities: AiCapabilitiesResponse? = null,
    isCheckingGpu: Boolean = false,
    onRefreshGpuCapabilities: () -> Unit = {},
    onRunAiOperation: suspend (
        SyncMediaEntity,
        AiOperationType,
        List<AiMaskStroke>,
        Float,
        String?,
        AiExpandDirection?,
        String?,
        Boolean,
    ) -> Result<Long> = { _, _, _, _, _, _, _, _ -> Result.success(0L) },
    onCancelAiJob: (Long) -> Unit = {},
    onRetryAiJob: (Long) -> Unit = {},
    onClearFinishedAiJobs: () -> Unit = {},
    onSaveAiResultCopy: suspend (Long) -> Result<Unit> = { Result.success(Unit) },
    faceClusters: List<FaceClusterEntity> = emptyList(),
    personLabelsByMediaId: Map<Long, List<String>> = emptyMap(),
    faceClusterMediaIds: Map<Long, Set<Long>> = emptyMap(),
    onRenamePerson: (Long, String) -> Unit = { _, _ -> },
    onScanDuplicates: suspend () -> Int = { 0 },
) {
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    val topTabRoutes = remember {
        setOf(
            PhotoSyncDestination.Photos.route,
            PhotoSyncDestination.Albums.route,
            PhotoSyncDestination.Collections.route,
        )
    }
    val showBottomBar = currentRoute in topTabRoutes
    val coroutineScope = rememberCoroutineScope()

    var isMenuOpen by remember { mutableStateOf(false) }
    var isHomeSelectionMode by remember { mutableStateOf(false) }
    var isAlbumSelectionMode by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf(MediaSearchQuery()) }
    var isPairing by remember { mutableStateOf(false) }

    BackHandler(enabled = isMenuOpen) {
        isMenuOpen = false
    }
    val isPrivateArea = currentRoute == ROUTE_PRIVATE ||
        (currentRoute == ROUTE_VIEWER && navBackStackEntry?.arguments?.getBoolean("fromPrivate") == true)

    LaunchedEffect(isPrivateArea) {
        onPrivateAreaActiveChange(isPrivateArea)
    }
    var pairingError by remember { mutableStateOf<String?>(null) }
    var showManualDialog by remember { mutableStateOf(false) }

    val navigateToTab: (PhotoSyncDestination) -> Unit = { destination ->
        if (destination == PhotoSyncDestination.Menu) {
            isMenuOpen = !isMenuOpen
        } else {
            isMenuOpen = false
            navController.navigate(destination.route) {
                popUpTo(navController.graph.findStartDestination().id) {
                    saveState = true
                }
                launchSingleTop = true
                restoreState = true
            }
        }
    }

    val openPairing: () -> Unit = {
        isMenuOpen = false
        pairingError = null
        navController.navigate(ROUTE_PAIRING) {
            launchSingleTop = true
        }
    }

    val openSyncHub: () -> Unit = {
        isMenuOpen = false
        navController.navigate(ROUTE_SYNC) {
            launchSingleTop = true
        }
    }

    val openSettingsScreen: () -> Unit = {
        isMenuOpen = false
        navController.navigate(ROUTE_SETTINGS) {
            launchSingleTop = true
        }
    }

    val openSearchScreen: () -> Unit = {
        isMenuOpen = false
        navController.navigate(ROUTE_SEARCH) {
            launchSingleTop = true
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        NavHost(
            navController = navController,
            startDestination = PhotoSyncDestination.Photos.route,
            enterTransition = {
                val fromIdx = tabIndexForRoute(initialState.destination.route)
                val toIdx = tabIndexForRoute(targetState.destination.route)
                when {
                    fromIdx >= 0 && toIdx >= 0 && fromIdx != toIdx -> {
                        val movingRight = toIdx > fromIdx
                        slideInHorizontally(
                            animationSpec = tween(240, easing = FastOutSlowInEasing),
                            initialOffsetX = { if (movingRight) it / 8 else -it / 8 },
                        ) + fadeIn(tween(220, easing = FastOutSlowInEasing))
                    }
                    toIdx >= 0 -> fadeIn(tween(180, easing = FastOutSlowInEasing))
                    else -> slideInHorizontally(
                        animationSpec = tween(220, easing = FastOutSlowInEasing),
                        initialOffsetX = { it / 5 },
                    ) + fadeIn(tween(180))
                }
            },
            exitTransition = {
                val fromIdx = tabIndexForRoute(initialState.destination.route)
                val toIdx = tabIndexForRoute(targetState.destination.route)
                when {
                    fromIdx >= 0 && toIdx >= 0 && fromIdx != toIdx -> {
                        val movingRight = toIdx > fromIdx
                        slideOutHorizontally(
                            animationSpec = tween(220, easing = FastOutSlowInEasing),
                            targetOffsetX = { if (movingRight) -it / 10 else it / 10 },
                        ) + fadeOut(tween(180, easing = FastOutSlowInEasing))
                    }
                    toIdx >= 0 -> fadeOut(tween(140, easing = FastOutSlowInEasing))
                    else -> fadeOut(tween(160))
                }
            },
            popEnterTransition = {
                val fromIdx = tabIndexForRoute(initialState.destination.route)
                val toIdx = tabIndexForRoute(targetState.destination.route)
                if (fromIdx >= 0 && toIdx >= 0 && fromIdx != toIdx) {
                    val movingRight = toIdx > fromIdx
                    slideInHorizontally(
                        animationSpec = tween(240, easing = FastOutSlowInEasing),
                        initialOffsetX = { if (movingRight) it / 8 else -it / 8 },
                    ) + fadeIn(tween(220, easing = FastOutSlowInEasing))
                } else {
                    fadeIn(tween(180, easing = FastOutSlowInEasing))
                }
            },
            popExitTransition = {
                val fromIdx = tabIndexForRoute(initialState.destination.route)
                val toIdx = tabIndexForRoute(targetState.destination.route)
                if (fromIdx >= 0 && toIdx >= 0 && fromIdx != toIdx) {
                    val movingRight = toIdx > fromIdx
                    slideOutHorizontally(
                        animationSpec = tween(220, easing = FastOutSlowInEasing),
                        targetOffsetX = { if (movingRight) -it / 10 else it / 10 },
                    ) + fadeOut(tween(180, easing = FastOutSlowInEasing))
                } else {
                    slideOutHorizontally(
                        animationSpec = tween(200, easing = FastOutSlowInEasing),
                        targetOffsetX = { it / 5 },
                    ) + fadeOut(tween(160))
                }
            },
            modifier = Modifier.fillMaxSize(),
        ) {
            composable(PhotoSyncDestination.Photos.route) {
                HomeScreen(
                    state = homeState,
                    onStatusClick = {
                        if (homeState.pcStatus == com.photosync.android.ui.components.PcConnectionStatus.NotPaired) {
                            openPairing()
                        } else {
                            openSyncHub()
                        }
                    },
                    onScanQrClick = openPairing,
                    onRetryClick = onRetryConnectionClick,
                    onRequestMediaPermissionClick = onRequestMediaPermissionClick,
                    onOpenSettingsClick = onOpenAppSettingsClick,
                    onPhotoClick = { item ->
                        navController.navigate("viewer/${item.mediaStoreId}") {
                            launchSingleTop = true
                        }
                    },
                    onSyncSelectedClick = { _ -> onSyncNowClick() },
                    onHideSelectedClick = onMoveToPrivate,
                    onMoveToTrashClick = onMoveToTrash,
                    customAlbums = customAlbums,
                    onAddToCustomAlbum = onAddToCustomAlbum,
                    onCreateCustomAlbumWithItems = onCreateCustomAlbum,
                    onOpenSearchClick = openSearchScreen,
                    onSelectionModeChange = { active -> isHomeSelectionMode = active },
                )
            }
            composable(PhotoSyncDestination.Albums.route) {
                val favoriteItems = remember(homeState.mediaItems) {
                    homeState.mediaItems.filter { it.isFavorite }
                }
                AlbumsScreen(
                    albums = albums,
                    customAlbums = customAlbums,
                    albumGroups = albumGroups,
                    favoritesCount = favoriteItems.size,
                    favoritesCoverUri = favoriteItems.firstOrNull()?.contentUri,
                    onAlbumClick = { albumName ->
                        navController.navigate("album/${Uri.encode(albumName)}") {
                            launchSingleTop = true
                        }
                    },
                    onCustomAlbumClick = { albumId ->
                        navController.navigate("custom/$albumId") {
                            launchSingleTop = true
                        }
                    },
                    onAlbumGroupClick = { groupId ->
                        navController.navigate("group/$groupId") {
                            launchSingleTop = true
                        }
                    },
                    onFavoritesClick = {
                        navController.navigate("filter/favorites") {
                            launchSingleTop = true
                        }
                    },
                    onCreateCustomAlbum = { name ->
                        onCreateCustomAlbum(name, emptySet())
                    },
                    onCreateAlbumGroup = onCreateAlbumGroup,
                    onAddAlbumsToGroup = onAddAlbumsToGroup,
                    onMoveGroupToParent = onMoveGroupToParent,
                    onToggleAlbumBackup = onToggleAlbumBackup,
                    onPairPcClick = openPairing,
                    onSyncNowClick = onSyncNowClick,
                    onOpenSearchClick = openSearchScreen,
                    onSelectionModeChange = { active -> isAlbumSelectionMode = active },
                )
            }
            composable(PhotoSyncDestination.Collections.route) {
                val smartCleanupCount = remember(homeState.mediaItems) {
                    val dupSavingsCount = SmartCleanupEngine.findDuplicateGroups(homeState.mediaItems)
                        .sumOf { (it.items.size - 1).coerceAtLeast(0) }
                    val blurryCount = SmartCleanupEngine.findBlurryPhotos(homeState.mediaItems).size
                    dupSavingsCount + blurryCount
                }
                CollectionsScreen(
                    mediaItems = homeState.mediaItems,
                    summaryCounts = summaryCounts,
                    pcStatus = homeState.pcStatus,
                    pairedPcName = settingsState.pairedPcName,
                    progressState = backupProgress,
                    trashCount = trashedItems.size,
                    locatedCount = locatedMedia.size,
                    faceClustersCount = faceClusters.size,
                    smartCleanupCount = smartCleanupCount,
                    onOpenSyncHub = openSyncHub,
                    onSyncNowClick = onSyncNowClick,
                    onPairClick = openPairing,
                    onSearchClick = openSearchScreen,
                    onFilterClick = { filterType ->
                        navController.navigate("filter/${Uri.encode(filterType)}") {
                            launchSingleTop = true
                        }
                    },
                    onTrashClick = {
                        navController.navigate(ROUTE_TRASH) { launchSingleTop = true }
                    },
                    onRestoreFromPcClick = {
                        navController.navigate(ROUTE_RESTORE) { launchSingleTop = true }
                    },
                    onFreeUpSpaceClick = {
                        navController.navigate(ROUTE_FREE_SPACE) { launchSingleTop = true }
                    },
                    onLocationsClick = {
                        navController.navigate(ROUTE_LOCATIONS) { launchSingleTop = true }
                    },
                    onSmartCleanupClick = {
                        navController.navigate(ROUTE_SMART_CLEANUP) { launchSingleTop = true }
                    },
                    onPeopleClick = {
                        navController.navigate(ROUTE_PEOPLE) { launchSingleTop = true }
                    },
                    onAllPhotosClick = {
                        navigateToTab(PhotoSyncDestination.Photos)
                    },
                )
            }
            composable(ROUTE_SEARCH) {
                SearchScreen(
                    allItems = homeState.mediaItems,
                    query = searchQuery,
                    personLabelsByMediaId = personLabelsByMediaId,
                    onQueryChange = { searchQuery = it },
                    onBackClick = { navController.popBackStack() },
                    onPhotoClick = { item ->
                        navController.navigate("viewer/${item.mediaStoreId}?search=true") {
                            launchSingleTop = true
                        }
                    },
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
                    showBackupToggle = true,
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
                route = ROUTE_CUSTOM_ALBUM,
                arguments = listOf(navArgument("albumId") { type = NavType.LongType }),
            ) { entry ->
                val albumId = entry.arguments?.getLong("albumId") ?: -1L
                val customAlbum = customAlbums.firstOrNull { it.albumId == albumId }
                if (customAlbum == null) {
                    Box(modifier = Modifier.fillMaxSize())
                } else {
                    val albumItems = homeState.mediaItems.filter { it.mediaStoreId in customAlbum.mediaIds }
                    CustomAlbumDetailScreen(
                        album = customAlbum,
                        albumItems = albumItems,
                        allLibraryItems = homeState.mediaItems,
                        onBackClick = { navController.popBackStack() },
                        onPhotoClick = { item ->
                            navController.navigate("viewer/${item.mediaStoreId}?customId=$albumId") {
                                launchSingleTop = true
                            }
                        },
                        onRenameAlbum = { newName -> onRenameCustomAlbum(albumId, newName) },
                        onDeleteAlbum = {
                            onDeleteCustomAlbum(albumId)
                            navController.popBackStack()
                        },
                        onAddItems = { ids -> onAddToCustomAlbum(albumId, ids) },
                        onRemoveItems = { ids -> onRemoveFromCustomAlbum(albumId, ids) },
                    )
                }
            }
            composable(
                route = ROUTE_ALBUM_GROUP,
                arguments = listOf(navArgument("groupId") { type = NavType.LongType }),
            ) { entry ->
                val groupId = entry.arguments?.getLong("groupId") ?: -1L
                val group = albumGroups.firstOrNull { it.groupId == groupId }
                if (group == null) {
                    Box(modifier = Modifier.fillMaxSize())
                } else {
                    val allOptions = remember(customAlbums, albums) {
                        val customOpts = customAlbums.map { custom ->
                            GroupableAlbumOption(
                                memberKey = CustomAlbumRepository.customMemberKey(custom.albumId),
                                title = custom.name,
                                count = custom.itemCount,
                                coverUri = custom.coverUri,
                                isCustom = true,
                            )
                        }
                        val deviceOpts = albums.map { album ->
                            GroupableAlbumOption(
                                memberKey = CustomAlbumRepository.deviceMemberKey(album.albumName),
                                title = album.albumName,
                                count = album.totalCount,
                                coverUri = album.coverUri,
                                isCustom = false,
                            )
                        }
                        customOpts + deviceOpts
                    }
                    val groupsByParent = remember(albumGroups) {
                        albumGroups.groupBy { it.parentGroupId }
                    }
                    val childSubGroups = groupsByParent[groupId].orEmpty()
                    val groupedMemberKeys = remember(albumGroups) {
                        albumGroups.flatMap { it.memberKeys }.toSet()
                    }
                    val optionByKey = remember(allOptions) { allOptions.associateBy { it.memberKey } }
                    val memberOptions = remember(group.memberKeys, optionByKey) {
                        group.memberKeys.mapNotNull { optionByKey[it] }
                    }
                    val candidateOptions = remember(allOptions, group.memberKeys, groupedMemberKeys) {
                        allOptions.filter { it.memberKey !in group.memberKeys && it.memberKey !in groupedMemberKeys }
                    }
                    AlbumGroupDetailScreen(
                        group = group,
                        subGroups = childSubGroups,
                        groupsByParent = groupsByParent,
                        optionByMemberKey = optionByKey,
                        memberAlbums = memberOptions,
                        availableCandidates = candidateOptions,
                        onBackClick = { navController.popBackStack() },
                        onOpenSubGroup = { subGroupId ->
                            navController.navigate("group/$subGroupId") { launchSingleTop = true }
                        },
                        onOpenMemberAlbum = { option ->
                            if (option.isCustom) {
                                val customId = option.memberKey.removePrefix("custom:").toLongOrNull()
                                if (customId != null) {
                                    navController.navigate("custom/$customId") { launchSingleTop = true }
                                }
                            } else {
                                val albumName = option.memberKey.removePrefix("device:")
                                navController.navigate("album/${Uri.encode(albumName)}") { launchSingleTop = true }
                            }
                        },
                        onCreateSubGroup = { subName, chosenKeys ->
                            onCreateSubGroup(groupId, subName, chosenKeys)
                        },
                        onMoveGroupToParent = onMoveGroupToParent,
                        onMoveAlbumToSubGroup = { subGroupId, memberKey ->
                            onMoveAlbumBetweenGroups(groupId, subGroupId, memberKey)
                        },
                        onAddMembers = { keys -> onAddAlbumsToGroup(groupId, keys) },
                        onRemoveMembers = { keys -> onRemoveAlbumsFromGroup(groupId, keys) },
                        onRenameGroup = { newName -> onRenameAlbumGroup(groupId, newName) },
                        onDeleteGroup = {
                            onDeleteAlbumGroup(groupId)
                            navController.popBackStack()
                        },
                    )
                }
            }
            composable(
                route = ROUTE_FILTER,
                arguments = listOf(navArgument("filterType") { type = NavType.StringType }),
            ) { entry ->
                val filterType = Uri.decode(entry.arguments?.getString("filterType").orEmpty())
                val (title, filtered) = resolveFilterMediaList(
                    items = homeState.mediaItems,
                    filterType = filterType,
                    faceClusters = faceClusters,
                    faceClusterMediaIds = faceClusterMediaIds,
                )
                AlbumDetailScreen(
                    albumName = title,
                    items = filtered,
                    backupEnabled = true,
                    showBackupToggle = false,
                    onBackClick = { navController.popBackStack() },
                    onToggleBackup = {},
                    onPhotoClick = { item ->
                        navController.navigate("viewer/${item.mediaStoreId}?filter=${Uri.encode(filterType)}") {
                            launchSingleTop = true
                        }
                    },
                )
            }
            composable(ROUTE_SMART_CLEANUP) {
                SmartCleanupScreen(
                    allItems = homeState.mediaItems,
                    onMoveToTrash = onMoveToTrash,
                    onDeleteForever = onDeleteForeverFromTrash,
                    onScanForDuplicates = onScanDuplicates,
                    onOpenPhoto = { item ->
                        navController.navigate("viewer/${item.mediaStoreId}") { launchSingleTop = true }
                    },
                    onBackClick = { navController.popBackStack() },
                )
            }
            composable(ROUTE_PEOPLE) {
                PeopleScreen(
                    clusters = faceClusters,
                    onPersonClick = { cluster ->
                        navController.navigate("filter/${Uri.encode("person_${cluster.id}")}") {
                            launchSingleTop = true
                        }
                    },
                    onRenamePerson = onRenamePerson,
                    onBackClick = { navController.popBackStack() },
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
                    navArgument("filterType") {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = null
                    },
                    navArgument("fromSearch") {
                        type = NavType.BoolType
                        defaultValue = false
                    },
                    navArgument("customAlbumId") {
                        type = NavType.LongType
                        defaultValue = -1L
                    },
                    navArgument("fromPrivate") {
                        type = NavType.BoolType
                        defaultValue = false
                    },
                    navArgument("locationKey") {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = null
                    },
                ),
            ) { entry ->
                val mediaId = entry.arguments?.getLong("mediaId") ?: -1L
                val encodedAlbum = entry.arguments?.getString("albumName")
                val encodedFilter = entry.arguments?.getString("filterType")
                val fromSearch = entry.arguments?.getBoolean("fromSearch") ?: false
                val customAlbumId = entry.arguments?.getLong("customAlbumId") ?: -1L
                val fromPrivate = entry.arguments?.getBoolean("fromPrivate") ?: false
                val encodedLocationKey = entry.arguments?.getString("locationKey")
                val viewerItems = when {
                    fromPrivate -> hiddenItems
                    !encodedLocationKey.isNullOrBlank() -> {
                        val key = Uri.decode(encodedLocationKey)
                        GpsCoordinateExtractor.clusterByArea(locatedMedia)
                            .firstOrNull { it.key == key }
                            ?.items
                            .orEmpty()
                    }
                    fromSearch -> MediaSearchEngine.filter(
                        items = homeState.mediaItems,
                        query = searchQuery,
                        personLabelsByMediaId = personLabelsByMediaId,
                    )
                    customAlbumId > 0L -> {
                        val ids = customAlbums.firstOrNull { it.albumId == customAlbumId }?.mediaIds.orEmpty()
                        homeState.mediaItems.filter { it.mediaStoreId in ids }
                    }
                    !encodedAlbum.isNullOrBlank() -> {
                        val decoded = Uri.decode(encodedAlbum)
                        homeState.mediaItems.filter { it.albumName == decoded }
                    }
                    !encodedFilter.isNullOrBlank() -> {
                        resolveFilterMediaList(
                            items = homeState.mediaItems,
                            filterType = Uri.decode(encodedFilter),
                            faceClusters = faceClusters,
                            faceClusterMediaIds = faceClusterMediaIds,
                        ).second
                    }
                    else -> homeState.mediaItems
                }
                val startIndex = viewerItems.indexOfFirst { it.mediaStoreId == mediaId }.coerceAtLeast(0)
                MediaViewerScreen(
                    items = viewerItems,
                    initialIndex = startIndex,
                    onBackClick = { navController.popBackStack() },
                    onSyncNowClick = { onSyncNowClick() },
                    onToggleFavoriteClick = onToggleFavorite,
                    onMoveToTrashClick = { item -> onMoveToTrash(setOf(item.mediaStoreId)) },
                    isPrivateView = fromPrivate,
                    onTogglePrivateClick = { item ->
                        if (fromPrivate) {
                            onRemoveFromPrivate(setOf(item.mediaStoreId))
                        } else {
                            onMoveToPrivate(setOf(item.mediaStoreId))
                        }
                    },
                    onEditClick = { item ->
                        navController.navigate("editor/${item.mediaStoreId}") {
                            launchSingleTop = true
                        }
                    },
                    onAiStudioClick = { item ->
                        navController.navigate("ai_studio/${item.mediaStoreId}") {
                            launchSingleTop = true
                        }
                    },
                )
            }
            composable(ROUTE_LOCATIONS) {
                LocationsScreen(
                    locatedMedia = locatedMedia,
                    onBackClick = { navController.popBackStack() },
                    onPhotoClick = { item, clusterKey ->
                        navController.navigate("viewer/${item.mediaStoreId}?locationKey=${Uri.encode(clusterKey)}") {
                            launchSingleTop = true
                        }
                    },
                )
            }
            composable(ROUTE_PRIVATE) {
                PrivateAlbumScreen(
                    hiddenItems = hiddenItems,
                    allLibraryItems = homeState.mediaItems,
                    isUnlocked = isPrivateUnlocked,
                    biometricAvailable = isBiometricAvailable,
                    authError = privateAuthError,
                    onRequestUnlock = onRequestPrivateUnlock,
                    onFallbackUnlockWithoutDeviceLock = onFallbackPrivateUnlock,
                    onLockNow = onLockPrivate,
                    onPhotoClick = { item ->
                        navController.navigate("viewer/${item.mediaStoreId}?private=true") {
                            launchSingleTop = true
                        }
                    },
                    onAddItemsToPrivate = onMoveToPrivate,
                    onRemoveFromPrivate = onRemoveFromPrivate,
                    onMoveToTrash = onMoveToTrash,
                    onBackClick = { navController.popBackStack() },
                )
            }
            composable(ROUTE_TRASH) {
                TrashScreen(
                    trashedItems = trashedItems,
                    onBackClick = { navController.popBackStack() },
                    onRestoreItems = onRestoreFromTrash,
                    onDeleteForeverItems = onDeleteForeverFromTrash,
                )
            }
            composable(ROUTE_RESTORE) {
                val localHashes = remember(homeState.mediaItems) {
                    homeState.mediaItems.mapNotNull { it.sha256 }.toSet()
                }
                RestoreScreen(
                    isPaired = settingsState.isPaired,
                    localHashes = localHashes,
                    onLoadRemoteMedia = onLoadRemoteMedia,
                    onRestoreItem = onRestoreRemoteItem,
                    onPairClick = openPairing,
                    onBackClick = { navController.popBackStack() },
                )
            }
            composable(ROUTE_FREE_SPACE) {
                FreeUpSpaceScreen(
                    isPaired = settingsState.isPaired,
                    allLibraryItems = homeState.mediaItems,
                    onVerifyWithPc = onVerifySyncedForFreeUpSpace,
                    onFreeUpItems = onFreeUpSpaceItems,
                    onPairClick = openPairing,
                    onBackClick = { navController.popBackStack() },
                )
            }
            composable(ROUTE_SYNC) {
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
                    onBackClick = { navController.popBackStack() },
                )
            }
            composable(ROUTE_SHOT_TYPES) {
                ShotTypesScreen(
                    allItems = homeState.mediaItems,
                    onBackClick = { navController.popBackStack() },
                    onSelectType = { filterKey ->
                        navController.navigate("filter/${Uri.encode(filterKey)}") {
                            launchSingleTop = true
                        }
                    },
                )
            }
            composable(ROUTE_STUDIO) {
                val videoCount = remember(homeState.mediaItems) {
                    homeState.mediaItems.count { it.isVideo }
                }
                val recentPhotos = remember(homeState.mediaItems) {
                    homeState.mediaItems.filter { !it.isVideo }.take(12)
                }
                val photoCount = (homeState.mediaItems.size - videoCount).coerceAtLeast(0)
                val isPcOnline = homeState.pcStatus == PcConnectionStatus.Online ||
                    homeState.pcStatus == PcConnectionStatus.Syncing
                StudioScreen(
                    photoCount = photoCount,
                    videoCount = videoCount,
                    recentPhotos = recentPhotos,
                    aiJobs = aiJobs,
                    gpuCapabilities = pcGpuCapabilities,
                    isCheckingGpu = isCheckingGpu,
                    isPairedAndOnline = settingsState.isPaired && isPcOnline,
                    onRefreshGpuClick = onRefreshGpuCapabilities,
                    onEditPhotoClick = { item ->
                        navController.navigate("editor/${item.mediaStoreId}") {
                            launchSingleTop = true
                        }
                    },
                    onAiEditPhotoClick = { item ->
                        navController.navigate("ai_studio/${item.mediaStoreId}") {
                            launchSingleTop = true
                        }
                    },
                    onOpenAiJobMediaClick = { mediaId ->
                        navController.navigate("ai_studio/$mediaId") {
                            launchSingleTop = true
                        }
                    },
                    onCancelAiJob = onCancelAiJob,
                    onRetryAiJob = onRetryAiJob,
                    onClearFinishedAiJobs = onClearFinishedAiJobs,
                    onBrowseVideosClick = {
                        navController.navigate("filter/videos") { launchSingleTop = true }
                    },
                    onBrowseRecentClick = {
                        navController.navigate("filter/recent") { launchSingleTop = true }
                    },
                    onBackClick = { navController.popBackStack() },
                )
            }
            composable(
                route = ROUTE_EDITOR,
                arguments = listOf(
                    navArgument("mediaId") { type = NavType.LongType },
                ),
            ) { entry ->
                val mediaId = entry.arguments?.getLong("mediaId") ?: -1L
                val targetItem = remember(mediaId, homeState.mediaItems, hiddenItems) {
                    (homeState.mediaItems + hiddenItems).firstOrNull { it.mediaStoreId == mediaId }
                }
                val exporter = (LocalContext.current.applicationContext as? PhotoSyncApp)?.editorImageExporter
                if (targetItem != null && exporter != null) {
                    EditorScreen(
                        item = targetItem,
                        exporter = exporter,
                        onSaveCopy = onSaveEditedCopy,
                        onBackClick = { navController.popBackStack() },
                        onSavedSuccess = { navController.popBackStack() },
                    )
                } else {
                    LaunchedEffect(Unit) {
                        navController.popBackStack()
                    }
                }
            }
            composable(
                route = ROUTE_AI_STUDIO,
                arguments = listOf(
                    navArgument("mediaId") { type = NavType.LongType },
                ),
            ) { entry ->
                val mediaId = entry.arguments?.getLong("mediaId") ?: -1L
                val targetItem = remember(mediaId, homeState.mediaItems, hiddenItems) {
                    (homeState.mediaItems + hiddenItems).firstOrNull { it.mediaStoreId == mediaId }
                }
                val itemJobs = remember(aiJobs, mediaId) {
                    aiJobs.filter { it.mediaStoreId == mediaId }
                }
                val exporter = (LocalContext.current.applicationContext as? PhotoSyncApp)?.editorImageExporter
                val isPcOnline = homeState.pcStatus == PcConnectionStatus.Online ||
                    homeState.pcStatus == PcConnectionStatus.Syncing
                if (targetItem != null && exporter != null) {
                    AiStudioScreen(
                        item = targetItem,
                        jobs = itemJobs,
                        exporter = exporter,
                        isPaired = settingsState.isPaired,
                        isPcOnline = isPcOnline,
                        pcName = settingsState.pairedPcName,
                        gpuCapabilities = pcGpuCapabilities,
                        isCheckingGpu = isCheckingGpu,
                        onPairOrConnectClick = openPairing,
                        onRefreshGpuClick = onRefreshGpuCapabilities,
                        onRunAiOperation = { op, strokes, strength, prompt, expandDir, stylePreset, preferOnDevice ->
                            onRunAiOperation(
                                targetItem,
                                op,
                                strokes,
                                strength,
                                prompt,
                                expandDir,
                                stylePreset,
                                preferOnDevice,
                            )
                        },
                        onCancelJob = onCancelAiJob,
                        onRetryJob = onRetryAiJob,
                        onSaveResultCopy = onSaveAiResultCopy,
                        onBackClick = { navController.popBackStack() },
                        onSavedSuccess = { navController.popBackStack() },
                    )
                } else {
                    LaunchedEffect(Unit) {
                        navController.popBackStack()
                    }
                }
            }
            composable(ROUTE_SETTINGS) {
                SettingsScreen(
                    state = settingsState,
                    onPairClick = openPairing,
                    onWifiOnlyChange = onWifiOnlyChange,
                    onChargingOnlyChange = onChargingOnlyChange,
                    onBackupVideosChange = onBackupVideosChange,
                    onThemeModeChange = onThemeModeChange,
                    onUnpairClick = onUnpairClick,
                    onSyncHubClick = openSyncHub,
                    onRestoreFromPcClick = {
                        navController.navigate(ROUTE_RESTORE) { launchSingleTop = true }
                    },
                    onFreeUpSpaceClick = {
                        navController.navigate(ROUTE_FREE_SPACE) { launchSingleTop = true }
                    },
                    onPendingClick = {
                        navController.navigate("filter/pending") { launchSingleTop = true }
                    },
                    onLocationsClick = {
                        navController.navigate(ROUTE_LOCATIONS) { launchSingleTop = true }
                    },
                    onAppLockChange = onAppLockChange,
                    onLockOnBackgroundChange = onLockOnBackgroundChange,
                    privacyError = privacyError,
                    onBackClick = { navController.popBackStack() },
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
                                .onSuccess {
                                    if (navController.currentBackStackEntry?.destination?.route == ROUTE_PAIRING) {
                                        navController.popBackStack()
                                    }
                                }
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

        val isTabSelectionActive = (isHomeSelectionMode && currentRoute == PhotoSyncDestination.Photos.route) ||
            (isAlbumSelectionMode && currentRoute == PhotoSyncDestination.Albums.route)
        AnimatedVisibility(
            visible = showBottomBar && !isMenuOpen && !isTabSelectionActive,
            enter = fadeIn(tween(180, easing = FastOutSlowInEasing)) +
                slideInVertically(tween(200, easing = FastOutSlowInEasing)) { it / 2 },
            exit = fadeOut(tween(140, easing = FastOutSlowInEasing)) +
                slideOutVertically(tween(160, easing = FastOutSlowInEasing)) { it / 2 },
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            FloatingGalleryBottomBar(
                currentRoute = currentRoute,
                isMenuOpen = false,
                onSelectDestination = navigateToTab,
            )
        }

        GalleryMenuOverlay(
            visible = isMenuOpen,
            trashCount = trashedItems.size,
            onDismiss = { isMenuOpen = false },
            onVideosClick = {
                navController.navigate("filter/videos") { launchSingleTop = true }
            },
            onFavoritesClick = {
                navController.navigate("filter/favorites") { launchSingleTop = true }
            },
            onRecentClick = {
                navController.navigate("filter/recent") { launchSingleTop = true }
            },
            onShotTypesClick = {
                navController.navigate(ROUTE_SHOT_TYPES) { launchSingleTop = true }
            },
            onPrivateAlbumClick = {
                navController.navigate(ROUTE_PRIVATE) { launchSingleTop = true }
            },
            onTrashClick = {
                navController.navigate(ROUTE_TRASH) { launchSingleTop = true }
            },
            onSettingsClick = openSettingsScreen,
            onStudioClick = {
                navController.navigate(ROUTE_STUDIO) { launchSingleTop = true }
            },
        )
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
                            if (navController.currentBackStackEntry?.destination?.route == ROUTE_PAIRING) {
                                navController.popBackStack()
                            }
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
                            if (navController.currentBackStackEntry?.destination?.route == ROUTE_PAIRING) {
                                navController.popBackStack()
                            }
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

private fun resolveFilterMediaList(
    items: List<SyncMediaEntity>,
    filterType: String,
    faceClusters: List<FaceClusterEntity> = emptyList(),
    faceClusterMediaIds: Map<Long, Set<Long>> = emptyMap(),
): Pair<String, List<SyncMediaEntity>> {
    if (filterType.startsWith("person_")) {
        val clusterId = filterType.removePrefix("person_").toLongOrNull()
        val cluster = faceClusters.firstOrNull { it.id == clusterId }
        val ids = faceClusterMediaIds[clusterId].orEmpty()
        val title = cluster?.label ?: "Person"
        return title to items.filter { it.mediaStoreId in ids }
    }
    return MediaLibraryFilters.filter(items, filterType)
}

private fun tabIndexForRoute(route: String?): Int = when (route) {
    PhotoSyncDestination.Photos.route -> 0
    PhotoSyncDestination.Albums.route -> 1
    PhotoSyncDestination.Collections.route -> 2
    else -> -1
}

@Preview(name = "Navigation Light")
@Composable
private fun PhotoSyncRootLightPreview() {
    PhotoSyncTheme(darkTheme = false) {
        PhotoSyncRootScreen()
    }
}
