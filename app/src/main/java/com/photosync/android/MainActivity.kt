package com.photosync.android

import android.app.Activity
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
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
import com.photosync.android.sync.SyncScheduler
import com.photosync.android.ui.albums.buildAlbumSummaries
import com.photosync.android.ui.components.PcConnectionStatus
import com.photosync.android.ui.home.HomeBodyState
import com.photosync.android.ui.home.HomeUiState
import com.photosync.android.ui.navigation.PhotoSyncRootScreen
import com.photosync.android.ui.settings.SettingsUiState
import com.photosync.android.ui.settings.ThemeMode
import com.photosync.android.ui.theme.PhotoSyncTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Main activity hosting the PhotoSync Compose UI.
 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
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

        setContent {
            val credentials by pairingRepository.credentials.collectAsStateWithLifecycle()
            val connectionStatus by connectionMonitor.status.collectAsStateWithLifecycle()
            val isCheckingConnection by connectionMonitor.isChecking.collectAsStateWithLifecycle()
            val storedPrefs by preferencesStore.preferences.collectAsStateWithLifecycle()
            val allMediaFlow = remember { syncRepository.observeAllMedia() }
            val allMedia by allMediaFlow.collectAsStateWithLifecycle(initialValue = emptyList())
            val trashedItems by remember {
                syncRepository.observeTrash()
            }.collectAsStateWithLifecycle(initialValue = emptyList())
            val customAlbums by remember {
                customAlbumRepository.observeCustomAlbumSummaries(allMediaFlow)
            }.collectAsStateWithLifecycle(initialValue = emptyList())
            val albumSelections by syncRepository.observeAlbumSelections().collectAsStateWithLifecycle(initialValue = emptyList())
            val summaryCounts by syncRepository.observeSummaryCounts().collectAsStateWithLifecycle(initialValue = SyncSummaryCounts())
            val backupProgress by backupEngine.progress.collectAsStateWithLifecycle()
            val coroutineScope = rememberCoroutineScope()
            var mediaAccessLevel by remember {
                mutableStateOf(MediaPermissions.currentAccessLevel(this@MainActivity))
            }
            var requestedOnce by remember { mutableStateOf(false) }
            var pendingLocalDeleteIds by remember { mutableStateOf<Set<Long>>(emptySet()) }

            val deletePermissionLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.StartIntentSenderForResult(),
            ) { result ->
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
                mediaAccessLevel = MediaPermissions.currentAccessLevel(this@MainActivity)
                if (credentials != null && LocalNetworkPermission.isGranted(this@MainActivity)) {
                    coroutineScope.launch { connectionMonitor.refreshStatus() }
                }
            }

            LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
                val updatedAccess = MediaPermissions.currentAccessLevel(this@MainActivity)
                mediaAccessLevel = updatedAccess
                if (updatedAccess != MediaAccessLevel.Denied) {
                    coroutineScope.launch(Dispatchers.IO) {
                        backupEngine.scanLibrary(sinceModifiedSeconds = null)
                    }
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
                    coroutineScope.launch(Dispatchers.IO) {
                        backupEngine.scanLibrary(sinceModifiedSeconds = null)
                    }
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
            )

            val useDarkTheme = when (mergedSettings.themeMode) {
                ThemeMode.System -> isSystemInDarkTheme()
                ThemeMode.Light -> false
                ThemeMode.Dark -> true
            }

            val albums = remember(allMedia, albumSelections) {
                buildAlbumSummaries(allMedia, albumSelections)
            }
            val failedItems = remember(allMedia) {
                allMedia.filter { it.syncStatus == SyncStatus.FAILED }
            }

            PhotoSyncTheme(darkTheme = useDarkTheme) {
                PhotoSyncRootScreen(
                    homeState = homeState,
                    settingsState = mergedSettings,
                    albums = albums,
                    customAlbums = customAlbums,
                    trashedItems = trashedItems,
                    summaryCounts = summaryCounts,
                    backupProgress = backupProgress,
                    failedItems = failedItems,
                    isCheckingConnection = isCheckingConnection,
                    isBackupPaused = storedPrefs.isPaused,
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
                )
            }
        }
    }
}
