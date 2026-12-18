package com.photosync.android

import android.app.Activity
import android.database.ContentObserver
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.photosync.android.data.SyncMediaEntity
import com.photosync.android.data.SyncStatus
import com.photosync.android.data.SyncSummaryCounts
import com.photosync.android.media.FreeUpSpacePlanner
import com.photosync.android.media.LocalMediaDeleter
import com.photosync.android.media.PermanentDeleteDispatch
import com.photosync.android.network.LocalNetworkPermission
import com.photosync.android.permissions.MediaAccessLevel
import com.photosync.android.permissions.MediaPermissions
import com.photosync.android.security.AppLockPolicy
import com.photosync.android.security.BiometricAuthOutcome
import com.photosync.android.security.BiometricAuthenticator
import com.photosync.android.security.BiometricAvailability
import com.photosync.android.sync.SyncScheduler
import com.photosync.android.ui.albums.buildAlbumSummaries
import com.photosync.android.ui.components.PcConnectionStatus
import com.photosync.android.ui.home.HomeBodyState
import com.photosync.android.ui.home.HomeUiState
import com.photosync.android.ui.navigation.PhotoSyncRootScreen
import com.photosync.android.ui.privacy.AppLockScreen
import com.photosync.android.ui.settings.SettingsUiState
import com.photosync.android.ui.settings.ThemeMode
import com.photosync.android.ui.theme.PhotoSyncTheme
import com.photosync.shared.protocol.AiCapabilitiesResponse
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Main activity hosting the PhotoSync Compose UI.
 */
class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            splashScreen.setOnExitAnimationListener { view -> view.remove() }
        }
        enableEdgeToEdge()
        val app = application as PhotoSyncApp
        val pairingRepository = app.pairingRepository
        val connectionMonitor = app.connectionMonitor
        val preferencesStore = app.preferencesStore
        val syncRepository = app.syncRepository
        val customAlbumRepository = app.customAlbumRepository
        val backupEngine = app.backupEngine
        val syncController = app.syncController
        val uploadClient = app.uploadClient
        val mediaRestoreManager = app.mediaRestoreManager
        val editorImageExporter = app.editorImageExporter
        val aiJobManager = app.aiJobManager
        val faceClusterRepository = app.faceClusterRepository
        val database = app.database

        setContent {
            val credentials by pairingRepository.credentials.collectAsStateWithLifecycle()
            val connectionStatus by connectionMonitor.status.collectAsStateWithLifecycle()
            val isCheckingConnection by connectionMonitor.isChecking.collectAsStateWithLifecycle()
            val storedPrefs by preferencesStore.preferences.collectAsStateWithLifecycle()
            val allMediaFlow = remember { syncRepository.observeAllMedia() }
            var hasLoadedInitialMedia by remember { mutableStateOf(false) }
            val allMedia by remember(allMediaFlow) {
                allMediaFlow.onEach { hasLoadedInitialMedia = true }
            }.collectAsStateWithLifecycle(initialValue = emptyList())
            val hiddenItems by remember {
                syncRepository.observeHidden()
            }.collectAsStateWithLifecycle(initialValue = emptyList())
            val locatedMedia by remember {
                syncRepository.observeLocatedMedia()
            }.collectAsStateWithLifecycle(initialValue = emptyList())
            val trashedItems by remember {
                syncRepository.observeTrash()
            }.collectAsStateWithLifecycle(initialValue = emptyList())
            val aiJobs by remember {
                aiJobManager.observeAllJobs()
            }.collectAsStateWithLifecycle(initialValue = emptyList())
            val faceClusters by remember {
                faceClusterRepository.observeClusters()
            }.collectAsStateWithLifecycle(initialValue = emptyList())
            val personLabelsByMediaId by remember {
                faceClusterRepository.observeMediaLabelsMap()
            }.collectAsStateWithLifecycle(initialValue = emptyMap())
            val faceClusterMediaIds by remember {
                database.faceClusterDao().observeAllCrossRefs().map { refs ->
                    refs.groupBy({ it.clusterId }, { it.mediaStoreId }).mapValues { it.value.toSet() }
                }
            }.collectAsStateWithLifecycle(initialValue = emptyMap())
            var pcGpuCapabilities by remember(credentials?.ip, credentials?.port) {
                mutableStateOf<AiCapabilitiesResponse?>(null)
            }
            var isCheckingGpu by remember { mutableStateOf(false) }
            val customAlbums by remember {
                customAlbumRepository.observeCustomAlbumSummaries(allMediaFlow)
            }.collectAsStateWithLifecycle(initialValue = emptyList())
            val albumGroups by remember {
                customAlbumRepository.observeAlbumGroups()
            }.collectAsStateWithLifecycle(initialValue = emptyList())
            val albumSelections by syncRepository.observeAlbumSelections().collectAsStateWithLifecycle(initialValue = emptyList())
            val summaryCounts by syncRepository.observeSummaryCounts().collectAsStateWithLifecycle(initialValue = SyncSummaryCounts())
            val backupProgress by backupEngine.progress.collectAsStateWithLifecycle()
            val coroutineScope = rememberCoroutineScope()
            var mediaAccessLevel by remember {
                mutableStateOf(MediaPermissions.currentAccessLevel(this@MainActivity))
            }
            var isInitialScanActive by remember {
                mutableStateOf(MediaPermissions.currentAccessLevel(this@MainActivity) != MediaAccessLevel.Denied)
            }
            var requestedOnce by remember { mutableStateOf(false) }
            var pendingLocalDeleteIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
            var isAppLocked by rememberSaveable {
                mutableStateOf(AppLockPolicy.initialLockState(preferencesStore.preferences.value.appLockEnabled))
            }
            var lockError by remember { mutableStateOf<String?>(null) }
            var privacyError by remember { mutableStateOf<String?>(null) }
            var isPrivateUnlocked by rememberSaveable { mutableStateOf(false) }
            var privateAuthError by remember { mutableStateOf<String?>(null) }
            var isPrivateAreaActive by remember { mutableStateOf(false) }
            var isAuthenticating by remember { mutableStateOf(false) }
            var suppressNextBackgroundLock by remember { mutableStateOf(false) }
            val isBiometricAvailable = BiometricAuthenticator.checkAvailability(this@MainActivity) is BiometricAvailability.Available

            fun launchBiometricCheck(
                title: String,
                subtitle: String,
                onFailureMessage: (String) -> Unit,
                onSuccess: () -> Unit,
            ) {
                if (isAuthenticating) return
                isAuthenticating = true
                BiometricAuthenticator.authenticate(
                    activity = this@MainActivity,
                    title = title,
                    subtitle = subtitle,
                ) { outcome ->
                    isAuthenticating = false
                    when (outcome) {
                        BiometricAuthOutcome.Succeeded -> onSuccess()
                        is BiometricAuthOutcome.FailedOrCancelled -> onFailureMessage(outcome.message)
                    }
                }
            }

            fun promptUnlock() {
                when (BiometricAuthenticator.checkAvailability(this@MainActivity)) {
                    is BiometricAvailability.Unavailable -> {
                        preferencesStore.setAppLockEnabled(false)
                        isAppLocked = false
                        lockError = null
                    }
                    BiometricAvailability.Available -> {
                        lockError = null
                        launchBiometricCheck(
                            title = "Unlock PhotoSync",
                            subtitle = "Confirm your identity to access your gallery",
                            onFailureMessage = { lockError = it },
                            onSuccess = {
                                isAppLocked = false
                                lockError = null
                            },
                        )
                    }
                }
            }

            LaunchedEffect(storedPrefs.appLockEnabled, isAppLocked, isPrivateAreaActive) {
                if (storedPrefs.appLockEnabled || isAppLocked || isPrivateAreaActive) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                }
            }

            val deletePermissionLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.StartIntentSenderForResult(),
            ) { result ->
                suppressNextBackgroundLock = false
                if (result.resultCode == Activity.RESULT_OK && pendingLocalDeleteIds.isNotEmpty()) {
                    val toDelete = pendingLocalDeleteIds
                    coroutineScope.launch(Dispatchers.IO) {
                        syncRepository.deleteLocallyForever(toDelete)
                    }
                }
                pendingLocalDeleteIds = emptySet()
            }

            fun launchLocalDelete(items: List<SyncMediaEntity>) {
                if (items.isEmpty()) return
                val dispatch = LocalMediaDeleter.prepareDelete(
                    this@MainActivity,
                    items.map { it.contentUri },
                )
                when (dispatch) {
                    is PermanentDeleteDispatch.DeletedDirectly -> {
                        val ids = items.map { it.mediaStoreId }.toSet()
                        coroutineScope.launch(Dispatchers.IO) {
                            syncRepository.deleteLocallyForever(ids)
                        }
                    }
                    is PermanentDeleteDispatch.NeedsUserConfirmation -> {
                        suppressNextBackgroundLock = true
                        pendingLocalDeleteIds = items.map { it.mediaStoreId }.toSet()
                        deletePermissionLauncher.launch(
                            IntentSenderRequest.Builder(dispatch.intentSender).build(),
                        )
                    }
                }
            }

            val permissionLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestMultiplePermissions(),
            ) { _ ->
                suppressNextBackgroundLock = false
                mediaAccessLevel = MediaPermissions.currentAccessLevel(this@MainActivity)
                if (credentials != null && LocalNetworkPermission.isGranted(this@MainActivity)) {
                    coroutineScope.launch { connectionMonitor.refreshStatus() }
                }
            }

            LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
                suppressNextBackgroundLock = false
                val updatedAccess = MediaPermissions.currentAccessLevel(this@MainActivity)
                mediaAccessLevel = updatedAccess
                if (updatedAccess != MediaAccessLevel.Denied) {
                    coroutineScope.launch(Dispatchers.IO) {
                        backupEngine.scanLibrary(sinceModifiedSeconds = null)
                    }
                }
            }

            LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
                if (!isAuthenticating && !suppressNextBackgroundLock) {
                    isPrivateUnlocked = false
                    privateAuthError = null
                }
                if (AppLockPolicy.shouldLockOnBackground(
                        appLockEnabled = storedPrefs.appLockEnabled,
                        lockOnBackground = storedPrefs.lockOnBackground,
                        isAlreadyLocked = isAppLocked,
                        isAuthenticating = isAuthenticating,
                        suppressBackgroundLock = suppressNextBackgroundLock,
                    )
                ) {
                    isAppLocked = true
                    lockError = null
                }
            }

            LaunchedEffect(Unit) {
                coroutineScope.launch(Dispatchers.IO) {
                    syncRepository.purgeExpiredTrash()
                }
                if (!requestedOnce && mediaAccessLevel == MediaAccessLevel.Denied) {
                    requestedOnce = true
                    permissionLauncher.launch(MediaPermissions.requiredPermissions().toTypedArray())
                }
            }

            LaunchedEffect(mediaAccessLevel, storedPrefs.backupVideos) {
                if (mediaAccessLevel != MediaAccessLevel.Denied) {
                    isInitialScanActive = true
                    try {
                        withContext(Dispatchers.IO) {
                            backupEngine.scanLibrary(sinceModifiedSeconds = null)
                        }
                    } finally {
                        isInitialScanActive = false
                    }
                    // Pre-index recent unanalyzed photos in background for fast duplicate detection
                    coroutineScope.launch(Dispatchers.IO) {
                        runCatching { backupEngine.indexPendingSmartMetadata(batchLimit = 120) }
                    }
                } else {
                    isInitialScanActive = false
                }
            }

            DisposableEffect(mediaAccessLevel, storedPrefs.backupVideos) {
                if (mediaAccessLevel == MediaAccessLevel.Denied) {
                    return@DisposableEffect onDispose {}
                }
                var pendingRefreshJob: Job? = null
                val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
                    override fun onChange(selfChange: Boolean) {
                        pendingRefreshJob?.cancel()
                        pendingRefreshJob = coroutineScope.launch(Dispatchers.IO) {
                            delay(350L)
                            backupEngine.scanLibrary(sinceModifiedSeconds = null)
                        }
                    }
                }
                val resolver = contentResolver
                resolver.registerContentObserver(
                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                    true,
                    observer,
                )
                resolver.registerContentObserver(
                    MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                    true,
                    observer,
                )
                onDispose {
                    pendingRefreshJob?.cancel()
                    resolver.unregisterContentObserver(observer)
                }
            }

            LaunchedEffect(credentials, mediaAccessLevel) {
                if (credentials != null) {
                    val requiredPerm = LocalNetworkPermission.requiredRuntimePermission()
                    if (requiredPerm != null && !LocalNetworkPermission.isGranted(this@MainActivity)) {
                        permissionLauncher.launch(MediaPermissions.requiredPermissions().toTypedArray())
                    } else {
                        connectionMonitor.refreshStatus()
                    }
                    if (mediaAccessLevel != MediaAccessLevel.Denied) {
                        SyncScheduler.scheduleMediaContentObserver(this@MainActivity)
                        SyncScheduler.schedulePeriodicScan(this@MainActivity)
                        if (!storedPrefs.isPaused && !storedPrefs.firstBackupCompleted) {
                            SyncScheduler.enqueueSync(this@MainActivity, prefs = storedPrefs, fullScan = true)
                        }
                    }
                } else {
                    connectionMonitor.markUnpaired()
                    SyncScheduler.cancelMediaContentObserver(this@MainActivity)
                    SyncScheduler.cancelPeriodicScan(this@MainActivity)
                    SyncScheduler.cancelSync(this@MainActivity)
                }
            }

            val mergedSettings = SettingsUiState(
                pairedPcName = credentials?.serverName,
                pairedPcAddress = credentials?.let { "${it.ip}:${it.port}" },
                wifiOnly = storedPrefs.wifiOnly,
                chargingOnly = storedPrefs.chargingOnly,
                backupVideos = storedPrefs.backupVideos,
                themeMode = storedPrefs.themeMode,
                appLockEnabled = storedPrefs.appLockEnabled,
                lockOnBackground = storedPrefs.lockOnBackground,
            )
            val bodyState = when {
                mediaAccessLevel == MediaAccessLevel.Denied -> HomeBodyState.NoPermission
                credentials == null -> HomeBodyState.NotPaired
                connectionStatus == PcConnectionStatus.Offline -> HomeBodyState.PcOffline
                else -> HomeBodyState.Ready
            }
            val effectivePcStatus = if (backupProgress.isSyncing) {
                PcConnectionStatus.Syncing
            } else {
                connectionStatus
            }
            val homeState = HomeUiState(
                pcStatus = effectivePcStatus,
                bodyState = bodyState,
                mediaAccessLevel = mediaAccessLevel,
                mediaItems = allMedia,
                totalPendingOrActive = if (backupProgress.isSyncing || summaryCounts.activeOrPendingCount > 0) {
                    summaryCounts.totalCount
                } else {
                    0
                },
                completedInBatch = summaryCounts.syncedCount,
                pairedPcName = credentials?.serverName,
                isLoading = !hasLoadedInitialMedia || (allMedia.isEmpty() && isInitialScanActive),
            )

            val useDarkTheme = when (mergedSettings.themeMode) {
                ThemeMode.System -> isSystemInDarkTheme()
                ThemeMode.Light -> false
                ThemeMode.Dark -> true
            }

            val albums by produceState(
                initialValue = emptyList(),
                key1 = allMedia,
                key2 = albumSelections,
            ) {
                value = withContext(Dispatchers.Default) {
                    buildAlbumSummaries(allMedia, albumSelections)
                }
            }
            val failedItems by produceState(
                initialValue = emptyList(),
                key1 = allMedia,
            ) {
                value = withContext(Dispatchers.Default) {
                    allMedia.filter { it.syncStatus == SyncStatus.FAILED }
                }
            }

            PhotoSyncTheme(darkTheme = useDarkTheme) {
                Box(modifier = Modifier.fillMaxSize()) {
                    PhotoSyncRootScreen(
                    homeState = homeState,
                    settingsState = mergedSettings,
                    albums = albums,
                    customAlbums = customAlbums,
                    albumGroups = albumGroups,
                    hiddenItems = hiddenItems,
                    locatedMedia = locatedMedia,
                    trashedItems = trashedItems,
                    summaryCounts = summaryCounts,
                    backupProgress = backupProgress,
                    failedItems = failedItems,
                    isCheckingConnection = isCheckingConnection,
                    isBackupPaused = storedPrefs.isPaused,
                    isPrivateUnlocked = isPrivateUnlocked,
                    isBiometricAvailable = isBiometricAvailable,
                    privateAuthError = privateAuthError,
                    onRetryConnectionClick = {
                        coroutineScope.launch { connectionMonitor.refreshStatus() }
                    },
                    onSyncNowClick = {
                        if (mediaAccessLevel != MediaAccessLevel.Denied && credentials != null) {
                            syncController.syncNow()
                        }
                    },
                    onTogglePauseClick = {
                        if (storedPrefs.isPaused) {
                            syncController.resumeBackup()
                        } else {
                            syncController.pauseBackup()
                        }
                    },
                    onRetryFailedClick = {
                        coroutineScope.launch(Dispatchers.IO) {
                            syncController.retryFailed()
                        }
                    },
                    onToggleAlbumBackup = { albumName, enabled ->
                        coroutineScope.launch(Dispatchers.IO) {
                            syncRepository.setAlbumEnabled(albumName, enabled)
                            if (enabled && credentials != null && !preferencesStore.preferences.value.isPaused) {
                                SyncScheduler.enqueueSync(
                                    this@MainActivity,
                                    prefs = preferencesStore.preferences.value,
                                )
                            }
                        }
                    },
                    onToggleFavorite = { item ->
                        coroutineScope.launch(Dispatchers.IO) {
                            syncRepository.toggleFavorite(item.mediaStoreId, !item.isFavorite)
                        }
                    },
                    onMoveToPrivate = { ids ->
                        coroutineScope.launch(Dispatchers.IO) {
                            syncRepository.moveToPrivate(ids)
                        }
                    },
                    onRemoveFromPrivate = { ids ->
                        coroutineScope.launch(Dispatchers.IO) {
                            syncRepository.removeFromPrivate(ids)
                        }
                    },
                    onRequestPrivateUnlock = {
                        privateAuthError = null
                        launchBiometricCheck(
                            title = "Unlock Private album",
                            subtitle = "Verify your identity to view hidden photos and videos",
                            onFailureMessage = { privateAuthError = it },
                            onSuccess = {
                                isPrivateUnlocked = true
                                privateAuthError = null
                            },
                        )
                    },
                    onFallbackPrivateUnlock = {
                        isPrivateUnlocked = true
                        privateAuthError = null
                    },
                    onLockPrivate = {
                        isPrivateUnlocked = false
                        privateAuthError = null
                    },
                    onPrivateAreaActiveChange = { active ->
                        isPrivateAreaActive = active
                        if (!active) {
                            isPrivateUnlocked = false
                            privateAuthError = null
                        }
                    },
                    onMoveToTrash = { ids ->
                        coroutineScope.launch(Dispatchers.IO) {
                            syncRepository.moveToTrash(ids)
                        }
                    },
                    onRestoreFromTrash = { ids ->
                        coroutineScope.launch(Dispatchers.IO) {
                            syncRepository.restoreFromTrash(ids)
                        }
                    },
                    onDeleteForeverFromTrash = ::launchLocalDelete,
                    onCreateCustomAlbum = { name, initialIds ->
                        coroutineScope.launch(Dispatchers.IO) {
                            customAlbumRepository.createAlbum(name, initialIds)
                        }
                    },
                    onRenameCustomAlbum = { albumId, newName ->
                        coroutineScope.launch(Dispatchers.IO) {
                            customAlbumRepository.renameAlbum(albumId, newName)
                        }
                    },
                    onDeleteCustomAlbum = { albumId ->
                        coroutineScope.launch(Dispatchers.IO) {
                            customAlbumRepository.deleteAlbum(albumId)
                        }
                    },
                    onAddToCustomAlbum = { albumId, ids ->
                        coroutineScope.launch(Dispatchers.IO) {
                            customAlbumRepository.addItems(albumId, ids)
                        }
                    },
                    onRemoveFromCustomAlbum = { albumId, ids ->
                        coroutineScope.launch(Dispatchers.IO) {
                            ids.forEach { customAlbumRepository.removeItem(albumId, it) }
                        }
                    },
                    onCreateAlbumGroup = { name, initialKeys ->
                        coroutineScope.launch(Dispatchers.IO) {
                            customAlbumRepository.createGroup(name, initialKeys)
                        }
                    },
                    onCreateSubGroup = { parentGroupId, name, initialKeys ->
                        coroutineScope.launch(Dispatchers.IO) {
                            customAlbumRepository.createSubGroup(parentGroupId, name, initialKeys)
                        }
                    },
                    onMoveGroupToParent = { groupId, targetParentGroupId ->
                        coroutineScope.launch(Dispatchers.IO) {
                            customAlbumRepository.moveGroupToParent(groupId, targetParentGroupId)
                        }
                    },
                    onMoveAlbumBetweenGroups = { fromGroupId, toGroupId, memberKey ->
                        coroutineScope.launch(Dispatchers.IO) {
                            customAlbumRepository.moveMemberBetweenGroups(fromGroupId, toGroupId, memberKey)
                        }
                    },
                    onRenameAlbumGroup = { groupId, newName ->
                        coroutineScope.launch(Dispatchers.IO) {
                            customAlbumRepository.renameGroup(groupId, newName)
                        }
                    },
                    onDeleteAlbumGroup = { groupId ->
                        coroutineScope.launch(Dispatchers.IO) {
                            customAlbumRepository.deleteGroup(groupId)
                        }
                    },
                    onAddAlbumsToGroup = { groupId, keys ->
                        coroutineScope.launch(Dispatchers.IO) {
                            customAlbumRepository.addMembersToGroup(groupId, keys)
                        }
                    },
                    onRemoveAlbumsFromGroup = { groupId, keys ->
                        coroutineScope.launch(Dispatchers.IO) {
                            customAlbumRepository.removeMembersFromGroup(groupId, keys)
                        }
                    },
                    onRequestMediaPermissionClick = {
                        val perms = MediaPermissions.requiredPermissions()
                        val shouldShowSettings = perms.none { perm ->
                            shouldShowRequestPermissionRationale(perm)
                        } && requestedOnce
                        if (shouldShowSettings) {
                            MediaPermissions.openAppSettings(this@MainActivity)
                        } else {
                            requestedOnce = true
                            permissionLauncher.launch(perms.toTypedArray())
                        }
                    },
                    onOpenAppSettingsClick = {
                        MediaPermissions.openAppSettings(this@MainActivity)
                    },
                    onWifiOnlyChange = { enabled ->
                        preferencesStore.setWifiOnly(enabled)
                        if (credentials != null && !preferencesStore.preferences.value.isPaused) {
                            SyncScheduler.enqueueSync(
                                this@MainActivity,
                                prefs = preferencesStore.preferences.value,
                                replaceExisting = true,
                            )
                        }
                    },
                    onChargingOnlyChange = { enabled ->
                        preferencesStore.setChargingOnly(enabled)
                        if (credentials != null && !preferencesStore.preferences.value.isPaused) {
                            SyncScheduler.enqueueSync(
                                this@MainActivity,
                                prefs = preferencesStore.preferences.value,
                                replaceExisting = true,
                            )
                        }
                    },
                    onBackupVideosChange = { enabled ->
                        preferencesStore.setBackupVideos(enabled)
                        if (enabled && credentials != null && !preferencesStore.preferences.value.isPaused) {
                            SyncScheduler.enqueueSync(
                                this@MainActivity,
                                prefs = preferencesStore.preferences.value,
                                fullScan = true,
                            )
                        }
                    },
                    onThemeModeChange = preferencesStore::setThemeMode,
                    onUnpairClick = {
                        pairingRepository.unpair()
                        connectionMonitor.markUnpaired()
                    },
                    onPairWithQr = { qr ->
                        pairingRepository.pairWithQr(qr).map {
                            connectionMonitor.markPairedOnline()
                        }
                    },
                    onReconnectManual = { host, port ->
                        pairingRepository.reconnectManual(host, port).map {
                            connectionMonitor.markPairedOnline()
                        }
                    },
                    onLoadRemoteMedia = {
                        val creds = pairingRepository.credentials.value
                            ?: return@PhotoSyncRootScreen Result.failure(
                                IllegalStateException("Pair with PC first."),
                            )
                        withContext(Dispatchers.IO) {
                            runCatching { uploadClient.listRemoteMedia(creds) }
                        }
                    },
                    onRestoreRemoteItem = { item ->
                        val creds = pairingRepository.credentials.value
                            ?: return@PhotoSyncRootScreen Result.failure(
                                IllegalStateException("Pair with PC first."),
                            )
                        withContext(Dispatchers.IO) {
                            mediaRestoreManager.restoreFromPc(creds, item)
                                .onSuccess {
                                    backupEngine.scanLibrary(sinceModifiedSeconds = null)
                                }
                                .map { }
                        }
                    },
                    onSaveEditedCopy = { item, editState ->
                        withContext(Dispatchers.IO) {
                            editorImageExporter.saveEditedCopy(item, editState)
                                .onSuccess {
                                    backupEngine.scanLibrary(sinceModifiedSeconds = null)
                                }
                                .map { }
                        }
                    },
                    aiJobs = aiJobs,
                    pcGpuCapabilities = pcGpuCapabilities,
                    isCheckingGpu = isCheckingGpu,
                    onRefreshGpuCapabilities = {
                        if (!isCheckingGpu) {
                            coroutineScope.launch(Dispatchers.IO) {
                                isCheckingGpu = true
                                val fetched = aiJobManager.fetchPcCapabilities(pairingRepository.credentials.value).getOrNull()
                                if (fetched != null) {
                                    pcGpuCapabilities = fetched
                                }
                                isCheckingGpu = false
                            }
                        }
                    },
                    onRunAiOperation = { item, operation, maskStrokes, intensity, prompt, expandDirection, stylePreset, preferOnDevice ->
                        aiJobManager.submitJob(
                            item = item,
                            operation = operation,
                            maskStrokes = maskStrokes,
                            intensity = intensity,
                            credentials = pairingRepository.credentials.value,
                            prompt = prompt,
                            expandDirection = expandDirection,
                            stylePreset = stylePreset,
                            knownCapabilities = pcGpuCapabilities,
                            preferOnDevice = preferOnDevice,
                        )
                    },
                    onCancelAiJob = { jobId ->
                        coroutineScope.launch(Dispatchers.IO) {
                            aiJobManager.cancelJob(jobId, pairingRepository.credentials.value)
                        }
                    },
                    onRetryAiJob = { jobId ->
                        coroutineScope.launch(Dispatchers.IO) {
                            val job = aiJobs.firstOrNull { it.id == jobId }
                            val item = (allMedia + hiddenItems).firstOrNull { it.mediaStoreId == job?.mediaStoreId }
                            if (item != null) {
                                aiJobManager.retryJob(jobId, item, pairingRepository.credentials.value)
                            }
                        }
                    },
                    onClearFinishedAiJobs = {
                        coroutineScope.launch(Dispatchers.IO) {
                            aiJobManager.clearFinishedJobs()
                        }
                    },
                    onSaveAiResultCopy = { jobId ->
                        withContext(Dispatchers.IO) {
                            aiJobManager.saveResultCopy(jobId)
                                .onSuccess {
                                    backupEngine.scanLibrary(sinceModifiedSeconds = null)
                                }
                                .map { }
                        }
                    },
                    faceClusters = faceClusters,
                    personLabelsByMediaId = personLabelsByMediaId,
                    faceClusterMediaIds = faceClusterMediaIds,
                    onRenamePerson = { clusterId, newName ->
                        coroutineScope.launch(Dispatchers.IO) {
                            faceClusterRepository.renameCluster(clusterId, newName)
                        }
                    },
                    onScanDuplicates = {
                        withContext(Dispatchers.IO) {
                            var totalIndexed = 0
                            while (true) {
                                val batch = backupEngine.indexPendingSmartMetadata(batchLimit = 200)
                                totalIndexed += batch
                                if (batch < 200) break
                            }
                            totalIndexed
                        }
                    },
                    onVerifySyncedForFreeUpSpace = {
                        val creds = pairingRepository.credentials.value
                            ?: return@PhotoSyncRootScreen Result.failure(
                                IllegalStateException("Pair with PC first."),
                            )
                        withContext(Dispatchers.IO) {
                            runCatching {
                                FreeUpSpacePlanner.verifyEligibleWithPc(
                                    items = allMedia,
                                    uploadClient = uploadClient,
                                    creds = creds,
                                )
                            }
                        }
                    },
                    onFreeUpSpaceItems = ::launchLocalDelete,
                    onAppLockChange = { enabled ->
                        when (val avail = BiometricAuthenticator.checkAvailability(this@MainActivity)) {
                            is BiometricAvailability.Unavailable -> {
                                if (!enabled) {
                                    preferencesStore.setAppLockEnabled(false)
                                    isAppLocked = false
                                    privacyError = null
                                } else {
                                    privacyError = avail.reason
                                }
                            }
                            BiometricAvailability.Available -> {
                                privacyError = null
                                launchBiometricCheck(
                                    title = if (enabled) "Enable App Lock" else "Disable App Lock",
                                    subtitle = if (enabled) {
                                        "Confirm biometrics or PIN to lock PhotoSync"
                                    } else {
                                        "Verify your identity before disabling App Lock"
                                    },
                                    onFailureMessage = { privacyError = it },
                                    onSuccess = {
                                        preferencesStore.setAppLockEnabled(enabled)
                                        isAppLocked = AppLockPolicy.onLockSettingChanged(isAppLocked, enabled)
                                        privacyError = null
                                    },
                                )
                            }
                        }
                    },
                    onLockOnBackgroundChange = preferencesStore::setLockOnBackground,
                    privacyError = privacyError,
                )
                    if (isAppLocked) {
                        AppLockScreen(
                            errorMessage = lockError,
                            onUnlockClick = ::promptUnlock,
                        )
                    }
                }
            }
        }
    }
}
