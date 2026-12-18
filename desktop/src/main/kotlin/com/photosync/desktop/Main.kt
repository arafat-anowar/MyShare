package com.photosync.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import com.photosync.desktop.data.LibraryMediaItem
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.photosync.desktop.ai.AiWorkerManager
import com.photosync.desktop.ai.GenerativeAiExecutor
import com.photosync.desktop.ai.GenerativeExecutionMode
import com.photosync.desktop.ai.GenerativeRuntimeSettingsStore
import com.photosync.desktop.ai.PcGpuCapabilitiesProbe
import com.photosync.desktop.ai.PythonBridgeStatus
import com.photosync.desktop.data.DesktopDatabaseFactory
import com.photosync.desktop.data.MediaRepository
import com.photosync.desktop.data.MediaSearchEngine
import com.photosync.desktop.data.SafeTrashManager
import com.photosync.desktop.editor.PhotoEditEngine
import com.photosync.desktop.model.PairedDeviceStore
import com.photosync.desktop.security.AppLockManager
import com.photosync.desktop.smart.SmartGalleryCollections
import com.photosync.desktop.smart.SmartGalleryIndexer
import com.photosync.desktop.server.MdnsAdvertiser
import com.photosync.desktop.server.PairingManager
import com.photosync.desktop.server.PairingQrSession
import com.photosync.desktop.server.PhotoSyncServer
import com.photosync.desktop.storage.DesktopMediaLauncher
import com.photosync.desktop.storage.DesktopSettingsStore
import com.photosync.desktop.storage.DesktopSharingManager
import com.photosync.desktop.storage.StorageUsageMonitor
import com.photosync.desktop.storage.ThumbnailGenerator
import com.photosync.desktop.storage.UploadOutcomeEvent
import com.photosync.desktop.storage.UploadSessionManager
import com.photosync.desktop.storage.WindowsAutoStartManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import com.photosync.desktop.ui.components.DesktopDestination
import com.photosync.desktop.ui.components.DesktopSidebar
import com.photosync.desktop.ui.components.SidebarLayoutMetrics
import com.photosync.desktop.ui.components.SidebarStorageState
import com.photosync.desktop.ui.components.SystemTrayController
import com.photosync.desktop.ui.components.ThumbnailBitmapLoader
import com.photosync.desktop.ui.screens.AlbumsScreen
import com.photosync.desktop.ui.screens.AppLockScreen
import com.photosync.desktop.ui.screens.DateGrouping
import com.photosync.desktop.ui.screens.DesktopPhotoEditorScreen
import com.photosync.desktop.ui.screens.DesktopPhotoViewer
import com.photosync.desktop.ui.screens.DevicesScreen
import com.photosync.desktop.ui.screens.HistoryScreen
import com.photosync.desktop.ui.screens.LocationsScreen
import com.photosync.desktop.ui.screens.PhoneConnectionStatus
import com.photosync.desktop.ui.screens.PhotoGridSelection
import com.photosync.desktop.ui.screens.PhotoInfoPanel
import com.photosync.desktop.ui.screens.PhotosHomeScreen
import com.photosync.desktop.ui.screens.PhotosScreenState
import com.photosync.desktop.ui.screens.SelectionState
import com.photosync.desktop.ui.screens.SettingsScreenShell
import com.photosync.desktop.ui.screens.SmartGalleryScreen
import com.photosync.desktop.ui.screens.TrashScreen
import com.photosync.desktop.ui.screens.ViewerState
import com.photosync.desktop.ui.theme.AppDataPaths
import com.photosync.desktop.ui.theme.PhotoSyncTheme
import com.photosync.desktop.ui.theme.ThemePreferencesStore
import com.photosync.desktop.ui.theme.resolveIsDarkTheme
import java.awt.Dimension

fun main(args: Array<String>) = application {
    val startMinimized = args.any { it.equals("--minimized", ignoreCase = true) }
    val windowState = rememberWindowState(
        width = DesktopAppConfig.DEFAULT_WINDOW_WIDTH.dp,
        height = DesktopAppConfig.DEFAULT_WINDOW_HEIGHT.dp,
    )
    var viewerState by remember { mutableStateOf<ViewerState?>(null) }
    val settingsStore = remember { DesktopSettingsStore() }
    val appLockManager = remember { AppLockManager() }
    val appLockState by appLockManager.state.collectAsState()
    val desktopSettings by settingsStore.settings.collectAsState()
    var windowVisible by remember {
        mutableStateOf(!(startMinimized && java.awt.SystemTray.isSupported()))
    }

    LaunchedEffect(windowState.isMinimized, windowVisible) {
        if (windowState.isMinimized || !windowVisible) {
            appLockManager.onWindowMinimizedOrHidden()
        }
    }

    Window(
        onCloseRequest = {
            if (desktopSettings.minimizeToTrayOnClose && java.awt.SystemTray.isSupported()) {
                windowVisible = false
                appLockManager.onWindowMinimizedOrHidden()
            } else {
                exitApplication()
            }
        },
        title = DesktopAppConfig.APP_NAME,
        state = windowState,
        visible = windowVisible,
        onPreviewKeyEvent = { keyEvent ->
            if (appLockState.isConfigured && appLockState.isAppLocked) return@Window false
            val active = viewerState ?: return@Window false
            if (keyEvent.type != KeyEventType.KeyDown) return@Window false
            when (keyEvent.key) {
                Key.Escape -> {
                    viewerState = null
                    true
                }
                Key.DirectionLeft -> {
                    viewerState = active.previous()
                    true
                }
                Key.DirectionRight -> {
                    viewerState = active.next()
                    true
                }
                Key.I -> {
                    viewerState = active.toggleInfo()
                    true
                }
                else -> false
            }
        },
    ) {
        window.minimumSize = Dimension(
            DesktopAppConfig.MIN_WINDOW_WIDTH,
            DesktopAppConfig.MIN_WINDOW_HEIGHT,
        )
        PhotoSyncDesktopShell(
            settingsStore = settingsStore,
            appLockManager = appLockManager,
            viewerState = viewerState,
            onViewerStateChange = { viewerState = it },
            onShowWindow = { windowVisible = true },
            onExitApp = ::exitApplication,
        )
    }
}

@Composable
fun PhotoSyncDesktopShell(
    settingsStore: DesktopSettingsStore = remember { DesktopSettingsStore() },
    appLockManager: AppLockManager = remember { AppLockManager() },
    viewerState: ViewerState? = null,
    onViewerStateChange: (ViewerState?) -> Unit = {},
    onShowWindow: () -> Unit = {},
    onExitApp: () -> Unit = {},
) {
    val preferencesStore = remember { ThemePreferencesStore() }
    val autoStartManager = remember { WindowsAutoStartManager() }
    val deviceStore = remember { PairedDeviceStore() }
    val mediaRepository = remember { MediaRepository(DesktopDatabaseFactory.open()) }
    val thumbnailGenerator = remember { ThumbnailGenerator() }
    val thumbnailLoader = remember { ThumbnailBitmapLoader(thumbnailGenerator) }
    val safeTrashManager = remember {
        SafeTrashManager(
            mediaRepository = mediaRepository,
            backupRootProvider = { settingsStore.settings.value.backupFolder },
            thumbnailGenerator = thumbnailGenerator,
        )
    }
    val uploadSessionManager = remember {
        UploadSessionManager(
            backupRootProvider = { settingsStore.settings.value.backupFolder },
            mediaRepository = mediaRepository,
            thumbnailGenerator = thumbnailGenerator,
            deviceNameResolver = { id ->
                deviceStore.listAll().firstOrNull { it.deviceId == id }?.deviceName ?: id
            },
        )
    }
    val pairingManager = remember { PairingManager() }
    val mdnsAdvertiser = remember { MdnsAdvertiser() }
    val generativeSettingsStore = remember { GenerativeRuntimeSettingsStore() }
    val aiWorkerManager = remember {
        AiWorkerManager(
            workspaceDir = AppDataPaths.appDataDir().resolve("ai-jobs"),
            executor = GenerativeAiExecutor(runtimeSettingsProvider = { generativeSettingsStore.settings.value }),
            capabilitiesProvider = { PcGpuCapabilitiesProbe.probe(generativeSettingsStore.settings.value) },
        )
    }
    val server = remember {
        PhotoSyncServer(
            deviceStore = deviceStore,
            pairingManager = pairingManager,
            mediaRepository = mediaRepository,
            thumbnailGenerator = thumbnailGenerator,
            uploadSessionManager = uploadSessionManager,
            aiWorkerManager = aiWorkerManager,
        )
    }

    val appScope = rememberCoroutineScope()
    var themeMode by remember { mutableStateOf(preferencesStore.loadThemeMode()) }
    var selectedDestination by remember { mutableStateOf(DesktopDestination.PHOTOS) }
    var photosState by remember { mutableStateOf(PhotosScreenState()) }
    var selectionState by remember { mutableStateOf(SelectionState()) }
    var autoStartMessage by remember { mutableStateOf<String?>(null) }
    var sharingMessage by remember { mutableStateOf<String?>(null) }
    var editingItem by remember { mutableStateOf<LibraryMediaItem?>(null) }
    var qrSession by remember { mutableStateOf<PairingQrSession?>(null) }

    val serverStatus by server.status.collectAsState()
    val syncPaused by server.syncPaused.collectAsState()
    val desktopSettings by settingsStore.settings.collectAsState()
    val generativeSettings by generativeSettingsStore.settings.collectAsState()
    var pythonBridgeStatus by remember { mutableStateOf<PythonBridgeStatus?>(null) }
    LaunchedEffect(generativeSettings.mode, generativeSettings.pythonCommand) {
        if (generativeSettings.mode == GenerativeExecutionMode.LOCAL_PYTHON_BRIDGE) {
            pythonBridgeStatus = kotlinx.coroutines.withContext(Dispatchers.IO) {
                GenerativeRuntimeSettingsStore.probePythonBridge(generativeSettings.pythonCommand)
            }
        }
    }
    val aiCapabilities = remember(generativeSettings, aiWorkerManager) {
        aiWorkerManager.capabilities
    }
    val aiAcceptingJobs by aiWorkerManager.acceptingJobs.collectAsState()
    val aiJobSnapshots by aiWorkerManager.jobSnapshots.collectAsState()
    val pairedDevices by deviceStore.devices.collectAsState()
    val pendingApproval by pairingManager.pendingApproval.collectAsState()
    val liveProgress by uploadSessionManager.liveProgress.collectAsState()
    val libraryItems by mediaRepository.observeLibraryMedia().collectAsState(initial = emptyList())
    val smartIndexes by mediaRepository.observeSmartIndex().collectAsState(initial = emptyList())
    val smartIndexer = remember(mediaRepository) { SmartGalleryIndexer(mediaRepository) }
    val smartIndexProgress by smartIndexer.progress.collectAsState()
    LaunchedEffect(smartIndexer) {
        smartIndexer.startAutoIndexing(appScope, mediaRepository.observeLibraryMedia())
    }
    val smartIndexesById = remember(smartIndexes) { smartIndexes.associateBy { it.mediaId } }
    val smartSnapshot = remember(libraryItems, smartIndexes) {
        SmartGalleryCollections.buildSnapshot(libraryItems, smartIndexes)
    }
    val privateItems by mediaRepository.observePrivateMedia().collectAsState(initial = emptyList())
    val appLockState by appLockManager.state.collectAsState()
    val trashedItems by mediaRepository.observeTrashedMedia().collectAsState(initial = emptyList())
    val customAlbums by mediaRepository.observeCustomAlbums().collectAsState(initial = emptyList())
    val setSelectionPrivate: (Set<String>, Boolean) -> Unit = { ids, makePrivate ->
        appScope.launch(Dispatchers.IO) {
            mediaRepository.setPrivateBatch(ids.toList(), makePrivate)
        }
        selectionState = SelectionState()
    }
    val moveToTrash: (Set<String>) -> Unit = { ids ->
        appScope.launch(Dispatchers.IO) {
            safeTrashManager.moveToTrash(ids)
        }
        selectionState = SelectionState()
    }
    val restoreFromTrash: (Set<String>) -> Unit = { ids ->
        appScope.launch(Dispatchers.IO) {
            safeTrashManager.restoreFromTrash(ids)
        }
    }
    val deleteForeverFromTrash: (Set<String>) -> Unit = { ids ->
        appScope.launch(Dispatchers.IO) {
            safeTrashManager.permanentlyDelete(ids)
        }
    }
    val emptyTrashAction: () -> Unit = {
        appScope.launch(Dispatchers.IO) {
            safeTrashManager.emptyTrash()
        }
    }
    val copyMediaItems: (List<LibraryMediaItem>) -> Unit = { items ->
        appScope.launch(Dispatchers.IO) {
            val outcome = DesktopSharingManager.copyToClipboard(items)
            sharingMessage = outcome.message
        }
    }
    val exportMediaItems: (List<LibraryMediaItem>) -> Unit = { items ->
        appScope.launch(Dispatchers.IO) {
            val dest = DesktopSettingsStore.pickFolderDialog(desktopSettings.backupFolder)
            if (dest != null) {
                val outcome = DesktopSharingManager.exportToFolder(items, dest)
                sharingMessage = outcome.message
            }
        }
    }
    val toggleFavorite: (LibraryMediaItem) -> Unit = { item ->
        appScope.launch(Dispatchers.IO) {
            mediaRepository.setFavorite(item.record.id, !item.isFavorite)
        }
    }
    val setSelectionFavorite: (Set<String>, Boolean) -> Unit = { ids, favorite ->
        appScope.launch(Dispatchers.IO) {
            mediaRepository.setFavoriteBatch(ids.toList(), favorite)
        }
    }
    val createCustomAlbum: (String) -> Unit = { name ->
        appScope.launch(Dispatchers.IO) {
            mediaRepository.createCustomAlbum(name)
        }
    }
    val renameCustomAlbum: (String, String) -> Unit = { albumId, newName ->
        appScope.launch(Dispatchers.IO) {
            mediaRepository.renameCustomAlbum(albumId, newName)
        }
    }
    val deleteCustomAlbum: (String) -> Unit = { albumId ->
        appScope.launch(Dispatchers.IO) {
            mediaRepository.deleteCustomAlbum(albumId)
        }
    }
    val addSelectionToAlbum: (String, Set<String>) -> Unit = { albumId, ids ->
        appScope.launch(Dispatchers.IO) {
            mediaRepository.addItemsToCustomAlbum(albumId, ids.toList())
        }
    }
    val createAlbumWithSelection: (String, Set<String>) -> Unit = { name, ids ->
        appScope.launch(Dispatchers.IO) {
            mediaRepository.createCustomAlbum(name, initialMediaIds = ids.toList())
        }
    }
    val removeSelectionFromAlbum: (String, Set<String>) -> Unit = { albumId, ids ->
        appScope.launch(Dispatchers.IO) {
            mediaRepository.removeItemsFromCustomAlbum(albumId, ids.toList())
        }
    }
    val syncSessions by mediaRepository.observeSessions().collectAsState(initial = emptyList())
    val storageStats = remember(desktopSettings.backupFolder, libraryItems) {
        StorageUsageMonitor.inspect(desktopSettings.backupFolder, libraryItems)
    }
    val isDark = resolveIsDarkTheme(themeMode, isSystemInDarkTheme())
    val nowMillis = System.currentTimeMillis()
    val connectionStatus = when {
        syncPaused -> PhoneConnectionStatus.PAUSED
        liveProgress.visible -> PhoneConnectionStatus.SYNCING
        pairedDevices.isEmpty() -> PhoneConnectionStatus.NO_PHONE
        pairedDevices.any { (it.lastSeenMillis ?: 0L) >= nowMillis - 120_000L } -> PhoneConnectionStatus.ONLINE
        else -> PhoneConnectionStatus.OFFLINE
    }
    val effectivePhotosState = photosState.copy(
        connectionStatus = connectionStatus,
        syncVisible = !syncPaused && liveProgress.visible,
        syncProgress = liveProgress.fraction,
        diskAlmostFull = storageStats.lowSpaceWarning,
        photoCount = libraryItems.size,
    )

    val trayController = remember {
        SystemTrayController(
            onOpen = onShowWindow,
            onTogglePause = { server.setSyncPaused(!server.syncPaused.value) },
            onExit = onExitApp,
        )
    }

    DisposableEffect(trayController) {
        trayController.install(initialPaused = server.syncPaused.value)
        onDispose { trayController.close() }
    }

    LaunchedEffect(syncPaused) {
        trayController.updatePausedState(syncPaused)
    }

    LaunchedEffect(safeTrashManager) {
        kotlinx.coroutines.withContext(Dispatchers.IO) {
            safeTrashManager.purgeExpired()
        }
    }

    LaunchedEffect(uploadSessionManager) {
        uploadSessionManager.events.collect { event ->
            when (event) {
                is UploadOutcomeEvent.Finished -> trayController.notifyBackupFinished(event.fileName)
                is UploadOutcomeEvent.Failed -> trayController.notifyBackupFailed(event.fileName, event.reason)
            }
        }
    }

    val regenerateQr: () -> Unit = {
        if (server.actualPort > 0) {
            qrSession = pairingManager.issueSession(
                port = server.actualPort,
                certFingerprint = server.tlsMaterial.certFingerprintFormatted,
            )
        }
    }

    DisposableEffect(server, mdnsAdvertiser) {
        val job = CoroutineScope(Dispatchers.IO).launch {
            runCatching {
                val port = server.start()
                qrSession = pairingManager.issueSession(
                    port = port,
                    certFingerprint = server.tlsMaterial.certFingerprintFormatted,
                )
                mdnsAdvertiser.start(port = port, serviceName = server.serverName)
            }
        }
        onDispose {
            job.cancel()
            mdnsAdvertiser.close()
            server.close()
            aiWorkerManager.close()
            mediaRepository.close()
        }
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
                        onSelectDestination = { destination ->
                            selectedDestination = destination
                            if (destination == DesktopDestination.DEVICES &&
                                (qrSession == null || qrSession?.isExpired(System.currentTimeMillis()) == true)
                            ) {
                                regenerateQr()
                            }
                        },
                        storageState = storageStats.toSidebarState(),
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
                            DesktopDestination.PHOTOS -> {
                                val deviceNamesById = pairedDevices.associate { it.deviceId to it.deviceName }
                                val filtered = MediaSearchEngine.filter(
                                    items = libraryItems,
                                    filter = effectivePhotosState.searchFilter,
                                    deviceNamesById = deviceNamesById,
                                    smartIndexesById = smartIndexesById,
                                )
                                val orderedHomeItems = DateGrouping.groupByDate(filtered).flatMap { it.items }
                                PhotosHomeScreen(
                                    state = effectivePhotosState,
                                    mediaItems = libraryItems,
                                    pairedDevices = pairedDevices,
                                    thumbnailLoader = thumbnailLoader,
                                    selectionState = selectionState,
                                    onSelectionChange = { selectionState = it },
                                    onOpenItem = { item ->
                                        if (item.isVideo) {
                                            DesktopMediaLauncher.openInDefaultApp(item.record.storedFilePath)
                                        } else {
                                            onViewerStateChange(ViewerState.openAt(orderedHomeItems, item.record.id))
                                        }
                                    },
                                    onEditItem = { item -> editingItem = item },
                                    onShowInFolder = { item ->
                                        DesktopMediaLauncher.showInExplorer(item.record.storedFilePath)
                                    },
                                    onShowInfo = { item ->
                                        onViewerStateChange(
                                            ViewerState.openAt(
                                                orderedHomeItems,
                                                item.record.id,
                                                showInfoPanel = true,
                                            ),
                                        )
                                    },
                                    onToggleFavorite = toggleFavorite,
                                    onSetSelectionFavorite = setSelectionFavorite,
                                    customAlbums = customAlbums,
                                    onAddSelectionToAlbum = addSelectionToAlbum,
                                    onCreateAlbumWithSelection = createAlbumWithSelection,
                                    onCopySelection = copyMediaItems,
                                    onExportSelection = exportMediaItems,
                                    onSetSelectionPrivate = { ids -> setSelectionPrivate(ids, true) },
                                    onMoveSelectionToTrash = moveToTrash,
                                    onSearchFilterChange = { photosState = photosState.copy(searchFilter = it) },
                                    onToggleFiltersExpanded = {
                                        photosState = photosState.copy(filtersExpanded = !photosState.filtersExpanded)
                                    },
                                    onThumbnailSizeChange = { photosState = photosState.copy(thumbnailSizeDp = it) },
                                    onShowPairingQr = {
                                        regenerateQr()
                                        selectedDestination = DesktopDestination.DEVICES
                                    },
                                    onChangeBackupFolder = { selectedDestination = DesktopDestination.SETTINGS },
                                    smartIndexesById = smartIndexesById,
                                    memories = smartSnapshot.memories,
                                    onOpenMemoryInViewer = { memory ->
                                        val first = memory.items.firstOrNull()
                                        if (first != null) {
                                            onViewerStateChange(ViewerState.openAt(memory.items, first.record.id))
                                        }
                                    },
                                    onOpenSmartGallery = { selectedDestination = DesktopDestination.SMART },
                                )
                            }
                            DesktopDestination.ALBUMS -> AlbumsScreen(
                                mediaItems = libraryItems,
                                privateItems = privateItems,
                                appLockState = appLockState,
                                onUnlockPrivateAlbum = { pin -> appLockManager.unlockPrivateAlbum(pin) },
                                onLockPrivateAlbum = { appLockManager.lockPrivateAlbum() },
                                customAlbums = customAlbums,
                                thumbnailLoader = thumbnailLoader,
                                thumbnailSizeDp = effectivePhotosState.thumbnailSizeDp,
                                onOpenItem = { item, scopeItems ->
                                    if (item.isVideo) {
                                        DesktopMediaLauncher.openInDefaultApp(item.record.storedFilePath)
                                    } else {
                                        val ordered = DateGrouping.groupByDate(scopeItems).flatMap { it.items }
                                        onViewerStateChange(ViewerState.openAt(ordered, item.record.id))
                                    }
                                },
                                onEditItem = { item -> editingItem = item },
                                onShowInFolder = { item ->
                                    DesktopMediaLauncher.showInExplorer(item.record.storedFilePath)
                                },
                                onShowInfo = { item, scopeItems ->
                                    val ordered = DateGrouping.groupByDate(scopeItems).flatMap { it.items }
                                    onViewerStateChange(
                                        ViewerState.openAt(ordered, item.record.id, showInfoPanel = true),
                                    )
                                },
                                onToggleFavorite = toggleFavorite,
                                onSetSelectionFavorite = setSelectionFavorite,
                                onCreateCustomAlbum = createCustomAlbum,
                                onRenameCustomAlbum = renameCustomAlbum,
                                onDeleteCustomAlbum = deleteCustomAlbum,
                                onAddSelectionToAlbum = addSelectionToAlbum,
                                onCreateAlbumWithSelection = createAlbumWithSelection,
                                onRemoveSelectionFromAlbum = removeSelectionFromAlbum,
                                onCopySelection = copyMediaItems,
                                onExportSelection = exportMediaItems,
                                onSetSelectionPrivate = setSelectionPrivate,
                                onMoveSelectionToTrash = moveToTrash,
                            )
                            DesktopDestination.LOCATIONS -> LocationsScreen(
                                mediaItems = libraryItems,
                                customAlbums = customAlbums,
                                thumbnailLoader = thumbnailLoader,
                                thumbnailSizeDp = effectivePhotosState.thumbnailSizeDp,
                                onOpenItem = { item, scopeItems ->
                                    if (item.isVideo) {
                                        DesktopMediaLauncher.openInDefaultApp(item.record.storedFilePath)
                                    } else {
                                        val ordered = DateGrouping.groupByDate(scopeItems).flatMap { it.items }
                                        onViewerStateChange(ViewerState.openAt(ordered, item.record.id))
                                    }
                                },
                                onEditItem = { item -> editingItem = item },
                                onShowInFolder = { item ->
                                    DesktopMediaLauncher.showInExplorer(item.record.storedFilePath)
                                },
                                onShowInfo = { item, scopeItems ->
                                    val ordered = DateGrouping.groupByDate(scopeItems).flatMap { it.items }
                                    onViewerStateChange(
                                        ViewerState.openAt(ordered, item.record.id, showInfoPanel = true),
                                    )
                                },
                                onToggleFavorite = toggleFavorite,
                                onSetSelectionFavorite = setSelectionFavorite,
                                onAddSelectionToAlbum = addSelectionToAlbum,
                                onCreateAlbumWithSelection = createAlbumWithSelection,
                                onCopySelection = copyMediaItems,
                                onExportSelection = exportMediaItems,
                                onMoveSelectionToTrash = moveToTrash,
                            )
                            DesktopDestination.SMART -> SmartGalleryScreen(
                                mediaItems = libraryItems,
                                smartIndexesById = smartIndexesById,
                                snapshot = smartSnapshot,
                                indexProgress = smartIndexProgress,
                                thumbnailLoader = thumbnailLoader,
                                thumbnailSizeDp = effectivePhotosState.thumbnailSizeDp,
                                customAlbums = customAlbums,
                                onReindexLibrary = {
                                    appScope.launch(Dispatchers.IO) {
                                        smartIndexer.indexLibrary(libraryItems, forceReindex = true)
                                    }
                                },
                                onOpenItem = { item, scopeItems ->
                                    if (item.isVideo) {
                                        DesktopMediaLauncher.openInDefaultApp(item.record.storedFilePath)
                                    } else {
                                        onViewerStateChange(ViewerState.openAt(scopeItems, item.record.id))
                                    }
                                },
                                onEditItem = { item -> editingItem = item },
                                onShowInFolder = { item ->
                                    DesktopMediaLauncher.showInExplorer(item.record.storedFilePath)
                                },
                                onShowInfo = { item, scopeItems ->
                                    onViewerStateChange(ViewerState.openAt(scopeItems, item.record.id, showInfoPanel = true))
                                },
                                onToggleFavorite = toggleFavorite,
                                onSetSelectionFavorite = setSelectionFavorite,
                                onAddSelectionToAlbum = addSelectionToAlbum,
                                onCreateAlbumWithSelection = createAlbumWithSelection,
                                onCopySelection = copyMediaItems,
                                onExportSelection = exportMediaItems,
                                onSetSelectionPrivate = setSelectionPrivate,
                                onMoveSelectionToTrash = moveToTrash,
                            )
                            DesktopDestination.TRASH -> TrashScreen(
                                trashedItems = trashedItems,
                                thumbnailLoader = thumbnailLoader,
                                onRestoreItems = restoreFromTrash,
                                onDeleteForever = deleteForeverFromTrash,
                                onEmptyTrash = emptyTrashAction,
                            )
                            DesktopDestination.DEVICES -> DevicesScreen(
                                serverStatus = serverStatus,
                                serverName = server.serverName,
                                qrSession = qrSession,
                                pairedDevices = pairedDevices,
                                devicePhotoCounts = MediaSearchEngine.countItemsByDevice(libraryItems),
                                onFilterPhotosByDevice = { deviceId ->
                                    photosState = photosState.copy(
                                        searchFilter = photosState.searchFilter.copy(deviceId = deviceId),
                                        filtersExpanded = true,
                                    )
                                    selectedDestination = DesktopDestination.PHOTOS
                                },
                                onRegenerateQr = regenerateQr,
                                onUnpairDevice = { deviceId ->
                                    uploadSessionManager.cancelSessionsForDevice(deviceId)
                                    deviceStore.remove(deviceId)
                                },
                            )
                            DesktopDestination.HISTORY -> HistoryScreen(sessions = syncSessions)
                            DesktopDestination.SETTINGS -> SettingsScreenShell(
                                themeMode = themeMode,
                                onThemeModeChange = { mode ->
                                    themeMode = mode
                                    preferencesStore.saveThemeMode(mode)
                                },
                                desktopSettings = desktopSettings,
                                storageStats = storageStats,
                                syncPaused = syncPaused,
                                autoStartMessage = autoStartMessage,
                                onToggleSyncPaused = { paused -> server.setSyncPaused(paused) },
                                onPickBackupFolder = {
                                    CoroutineScope(Dispatchers.IO).launch {
                                        val picked = DesktopSettingsStore.pickFolderDialog(desktopSettings.backupFolder)
                                        if (picked != null) {
                                            settingsStore.updateBackupFolder(picked)
                                        }
                                    }
                                },
                                onOpenBackupFolder = {
                                    java.nio.file.Files.createDirectories(desktopSettings.backupFolder)
                                    DesktopMediaLauncher.showInExplorer(desktopSettings.backupFolder.toString())
                                },
                                onMinimizeToTrayChange = { enabled -> settingsStore.updateMinimizeToTray(enabled) },
                                onAutoStartChange = { enabled ->
                                    val result = autoStartManager.setEnabled(enabled)
                                    result.onSuccess {
                                        settingsStore.updateAutoStart(it)
                                        autoStartMessage = if (it) "Auto-start enabled." else "Auto-start disabled."
                                    }.onFailure { err ->
                                        autoStartMessage = err.message
                                    }
                                },
                                appLockState = appLockState,
                                onSetPin = { newPin, currentPin -> appLockManager.setPin(newPin, currentPin) },
                                onDisablePin = { currentPin -> appLockManager.disablePin(currentPin) },
                                onSetLockOnMinimize = { enabled -> appLockManager.setLockOnMinimize(enabled) },
                                onLockAppNow = { appLockManager.lockNow() },
                                aiCapabilities = aiCapabilities,
                                aiAcceptingJobs = aiAcceptingJobs,
                                aiJobs = aiJobSnapshots,
                                onToggleAiAcceptingJobs = { enabled -> aiWorkerManager.setAcceptingJobs(enabled) },
                                onCancelAiJob = { jobId -> aiWorkerManager.cancel(jobId) },
                                onClearFinishedAiJobs = { aiWorkerManager.clearFinishedJobs() },
                                generativeSettings = generativeSettings,
                                pythonBridgeStatus = pythonBridgeStatus,
                                onUpdateGenerativeSettings = { transform -> generativeSettingsStore.update(transform) },
                            )
                        }
                    }
                }
            }

            val allVisiblePool = remember(libraryItems, privateItems, appLockState) {
                if (!appLockState.isConfigured || appLockState.isPrivateAlbumUnlocked) {
                    libraryItems + privateItems
                } else {
                    libraryItems
                }
            }
            val libraryById = remember(allVisiblePool) { allVisiblePool.associateBy { it.record.id } }
            viewerState?.let { activeViewer ->
                val liveItems = activeViewer.items.mapNotNull { item -> libraryById[item.record.id] }
                if (liveItems.isEmpty()) {
                    onViewerStateChange(null)
                } else {
                    val liveViewer = activeViewer.copy(
                        items = liveItems,
                        currentIndex = activeViewer.currentIndex.coerceIn(0, liveItems.lastIndex),
                    )
                    DesktopPhotoViewer(
                        state = liveViewer,
                        onPrevious = { onViewerStateChange(liveViewer.previous()) },
                        onNext = { onViewerStateChange(liveViewer.next()) },
                        onSelectIndex = { idx ->
                            onViewerStateChange(
                                liveViewer.copy(currentIndex = idx.coerceIn(0, liveItems.lastIndex)),
                            )
                        },
                        thumbnailLoader = thumbnailLoader,
                        onToggleInfo = { onViewerStateChange(liveViewer.toggleInfo()) },
                        onToggleFavorite = toggleFavorite,
                        onEditItem = { item -> editingItem = item },
                        onCopyItem = { item -> copyMediaItems(listOf(item)) },
                        onExportItem = { item -> exportMediaItems(listOf(item)) },
                        onMoveToTrash = { item -> moveToTrash(setOf(item.record.id)) },
                        onOpenExternally = { item ->
                            DesktopMediaLauncher.openInDefaultApp(item.record.storedFilePath)
                        },
                        onShowInFolder = { item ->
                            DesktopMediaLauncher.showInExplorer(item.record.storedFilePath)
                        },
                        onClose = { onViewerStateChange(null) },
                        infoPanelContent = { item ->
                            PhotoInfoPanel(
                                item = item,
                                smartIndex = smartIndexesById[item.record.id],
                                onShowInFolder = { DesktopMediaLauncher.showInExplorer(it.record.storedFilePath) },
                                onClosePanel = { onViewerStateChange(liveViewer.toggleInfo()) },
                            )
                        },
                    )
                }
            }

            editingItem?.let { targetEditItem ->
                DesktopPhotoEditorScreen(
                    item = targetEditItem,
                    aiWorkerManager = aiWorkerManager,
                    aiCapabilities = aiCapabilities,
                    onSaveAsCopy = { recipe ->
                        runCatching {
                            PhotoEditEngine.saveEditedCopy(
                                sourceItem = targetEditItem,
                                recipe = recipe,
                                backupRoot = desktopSettings.backupFolder,
                                mediaRepository = mediaRepository,
                                thumbnailGenerator = thumbnailGenerator,
                            )
                        }
                    },
                    onSaveAiCopy = { bytes, opName, mimeType ->
                        runCatching {
                            PhotoEditEngine.saveEncodedBytesAsCopy(
                                sourceItem = targetEditItem,
                                encodedBytes = bytes,
                                mimeType = mimeType,
                                suffixTag = "ai_$opName",
                                backupRoot = desktopSettings.backupFolder,
                                mediaRepository = mediaRepository,
                                thumbnailGenerator = thumbnailGenerator,
                            )
                        }
                    },
                    onClose = { savedCopy ->
                        editingItem = null
                        if (savedCopy != null) {
                            sharingMessage = "Saved edited copy: ${savedCopy.record.fileName}"
                        }
                    },
                )
            }

            sharingMessage?.let { statusText ->
                Box(modifier = Modifier.fillMaxSize()) {
                    Surface(
                        modifier = Modifier
                            .align(androidx.compose.ui.Alignment.BottomEnd)
                            .padding(24.dp),
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        tonalElevation = 4.dp,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp),
                        ) {
                            Text(text = statusText, style = MaterialTheme.typography.bodySmall)
                            androidx.compose.material3.TextButton(onClick = { sharingMessage = null }) {
                                Text("Dismiss")
                            }
                        }
                    }
                }
            }

            pendingApproval?.let { pending ->
                AlertDialog(
                    onDismissRequest = {
                        pairingManager.resolvePendingApproval(pending.requestId, allowed = false)
                        regenerateQr()
                    },
                    title = { Text("Allow this phone?") },
                    text = {
                        Text(
                            "${pending.deviceName} wants to pair and back up photos to this PC.",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    },
                    confirmButton = {
                        Button(
                            onClick = {
                                pairingManager.resolvePendingApproval(pending.requestId, allowed = true)
                                regenerateQr()
                            },
                        ) {
                            Text("Allow")
                        }
                    },
                    dismissButton = {
                        OutlinedButton(
                            onClick = {
                                pairingManager.resolvePendingApproval(pending.requestId, allowed = false)
                                regenerateQr()
                            },
                        ) {
                            Text("Deny")
                        }
                    },
                )
            }

            if (appLockState.isConfigured && appLockState.isAppLocked) {
                AppLockScreen(
                    onUnlock = { pin -> appLockManager.unlockApp(pin) },
                )
            }
        }
    }
}
