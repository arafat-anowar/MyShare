package com.photosync.desktop.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.photosync.desktop.DesktopAppConfig
import com.photosync.desktop.ai.AiJobSnapshot
import com.photosync.desktop.ai.GenerativeExecutionMode
import com.photosync.desktop.ai.GenerativeRuntimeSettings
import com.photosync.desktop.ai.PcGpuCapabilitiesProbe
import com.photosync.desktop.ai.PythonBridgeStatus
import com.photosync.desktop.data.CustomAlbumRecord
import com.photosync.desktop.data.LibraryMediaItem
import com.photosync.desktop.data.MediaSearchEngine
import com.photosync.desktop.data.MediaSearchFilter
import com.photosync.desktop.data.SmartMediaIndexRecord
import com.photosync.desktop.model.PairedDevice
import com.photosync.desktop.security.AppLockState
import com.photosync.desktop.security.PinSetupResult
import com.photosync.desktop.smart.MemoryCollection
import com.photosync.desktop.storage.DesktopSettings
import com.photosync.desktop.storage.StorageUsageStats
import com.photosync.desktop.ui.components.PhotoSyncIcons
import com.photosync.desktop.ui.components.SyncThreadBar
import com.photosync.desktop.ui.components.ThumbnailBitmapLoader
import com.photosync.desktop.ui.theme.LocalSyncStatusColors
import com.photosync.desktop.ui.theme.PhotoSyncSpacing
import com.photosync.desktop.ui.theme.ThemeMode
import com.photosync.shared.design.PhotoSyncRadiusTokens
import com.photosync.shared.protocol.AiCapabilitiesResponse
import com.photosync.shared.protocol.AiModelLicenseRegistry
import java.util.Locale

data class PhotosScreenState(
    val searchFilter: MediaSearchFilter = MediaSearchFilter(),
    val filtersExpanded: Boolean = false,
    val thumbnailSizeDp: Float = GridSizeMetrics.DEFAULT_DP,
    val connectionStatus: PhoneConnectionStatus = PhoneConnectionStatus.NO_PHONE,
    val syncVisible: Boolean = false,
    val syncProgress: Float = 0f,
    val diskAlmostFull: Boolean = false,
    val photoCount: Int = 0,
) {
    val searchQuery: String
        get() = searchFilter.query

    fun emptyMessage(hasLibraryItems: Boolean = photoCount > 0): String = when {
        hasLibraryItems && searchFilter.hasActiveCriteria -> {
            val trimmed = searchFilter.query.trim()
            if (trimmed.isNotEmpty()) {
                "No photos matching \"$trimmed\" with the active filters."
            } else {
                "No photos match the active filters."
            }
        }
        connectionStatus == PhoneConnectionStatus.NO_PHONE -> "Pair a phone to start your library."
        else -> "Backed up photos will appear here."
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun PhotosHomeScreen(
    state: PhotosScreenState,
    mediaItems: List<LibraryMediaItem> = emptyList(),
    pairedDevices: List<PairedDevice> = emptyList(),
    thumbnailLoader: ThumbnailBitmapLoader? = null,
    selectionState: SelectionState = SelectionState(),
    onSelectionChange: (SelectionState) -> Unit = {},
    onOpenItem: (LibraryMediaItem) -> Unit = {},
    onEditItem: ((LibraryMediaItem) -> Unit)? = null,
    onShowInFolder: (LibraryMediaItem) -> Unit = {},
    onShowInfo: (LibraryMediaItem) -> Unit = {},
    onToggleFavorite: ((LibraryMediaItem) -> Unit)? = null,
    onSetSelectionFavorite: ((Set<String>, Boolean) -> Unit)? = null,
    customAlbums: List<CustomAlbumRecord> = emptyList(),
    onAddSelectionToAlbum: ((albumId: String, mediaIds: Set<String>) -> Unit)? = null,
    onCreateAlbumWithSelection: ((albumName: String, mediaIds: Set<String>) -> Unit)? = null,
    onCopySelection: ((List<LibraryMediaItem>) -> Unit)? = null,
    onExportSelection: ((List<LibraryMediaItem>) -> Unit)? = null,
    onSetSelectionPrivate: ((Set<String>) -> Unit)? = null,
    onMoveSelectionToTrash: ((Set<String>) -> Unit)? = null,
    onSearchFilterChange: (MediaSearchFilter) -> Unit,
    onToggleFiltersExpanded: () -> Unit = {},
    onThumbnailSizeChange: (Float) -> Unit,
    onShowPairingQr: () -> Unit,
    onChangeBackupFolder: () -> Unit,
    smartIndexesById: Map<String, SmartMediaIndexRecord> = emptyMap(),
    memories: List<MemoryCollection> = emptyList(),
    onOpenMemoryInViewer: (MemoryCollection) -> Unit = {},
    onOpenSmartGallery: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val deviceNamesById = pairedDevices.associate { it.deviceId to it.deviceName }
    val availableAlbums = MediaSearchEngine.availableAlbums(mediaItems)
    val availableDevices = MediaSearchEngine.availableDevices(mediaItems, pairedDevices)
    val visibleItems = MediaSearchEngine.filter(
        items = mediaItems,
        filter = state.searchFilter,
        deviceNamesById = deviceNamesById,
        smartIndexesById = smartIndexesById,
    )
    Column(
        modifier = modifier
            .fillMaxSize()
            .onPointerEvent(PointerEventType.Scroll) { event ->
                if (event.keyboardModifiers.isCtrlPressed) {
                    val deltaY = event.changes.firstOrNull()?.scrollDelta?.y ?: 0f
                    if (deltaY != 0f) {
                        onThumbnailSizeChange(GridSizeMetrics.adjustByWheel(state.thumbnailSizeDp, deltaY))
                    }
                }
            },
    ) {
        HomeToolbar(
            searchFilter = state.searchFilter,
            onSearchFilterChange = onSearchFilterChange,
            filtersExpanded = state.filtersExpanded,
            onToggleFiltersExpanded = onToggleFiltersExpanded,
            availableAlbums = availableAlbums,
            availableDevices = availableDevices,
            filteredCount = visibleItems.size,
            totalCount = mediaItems.size,
            thumbnailSizeDp = state.thumbnailSizeDp,
            onThumbnailSizeChange = onThumbnailSizeChange,
            connectionStatus = state.connectionStatus,
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(MaterialTheme.colorScheme.outline),
        )
        SyncThreadBar(
            visible = state.syncVisible,
            progress = state.syncProgress,
        )

        if (state.diskAlmostFull) {
            LowDiskBanner(
                onChangeFolder = onChangeBackupFolder,
                modifier = Modifier.padding(
                    horizontal = PhotoSyncSpacing.lg,
                    vertical = PhotoSyncSpacing.md,
                ),
            )
        }

        if (memories.isNotEmpty() && !state.searchFilter.hasActiveCriteria && selectionState.selectedIds.isEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = PhotoSyncSpacing.lg, vertical = PhotoSyncSpacing.sm),
                horizontalArrangement = Arrangement.spacedBy(PhotoSyncSpacing.sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                memories.take(4).forEach { memory ->
                    val cover = memory.items.firstOrNull()
                    val coverBmp by produceState<ImageBitmap?>(
                        initialValue = null,
                        key1 = cover?.record?.id,
                        key2 = cover?.record?.storedFilePath,
                    ) {
                        value = if (cover != null && thumbnailLoader != null) {
                            thumbnailLoader.loadThumbnail(
                                mediaId = cover.record.id,
                                storedFilePath = cover.record.storedFilePath,
                                mimeType = cover.record.mimeType,
                            )
                        } else {
                            null
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(PhotoSyncRadiusTokens.CARD.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier
                            .clip(RoundedCornerShape(PhotoSyncRadiusTokens.CARD.dp))
                            .clickable { onOpenMemoryInViewer(memory) },
                    ) {
                        Row(
                            modifier = Modifier.padding(PhotoSyncSpacing.sm),
                            horizontalArrangement = Arrangement.spacedBy(PhotoSyncSpacing.sm),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(MaterialTheme.colorScheme.background),
                                contentAlignment = Alignment.Center,
                            ) {
                                val loaded = coverBmp
                                if (loaded != null) {
                                    Image(
                                        bitmap = loaded,
                                        contentDescription = memory.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                } else {
                                    Icon(
                                        imageVector = PhotoSyncIcons.Smart,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                            Column(
                                modifier = Modifier.padding(end = PhotoSyncSpacing.xs),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    text = memory.badge,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                Text(
                                    text = memory.title,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    text = "${memory.items.size} items",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
                OutlinedButton(onClick = onOpenSmartGallery) {
                    Text("Smart Gallery")
                }
            }
        }

        if (visibleItems.isEmpty() || thumbnailLoader == null) {
            EmptyLibraryState(
                message = state.emptyMessage(hasLibraryItems = mediaItems.isNotEmpty()),
                showPairAction = mediaItems.isEmpty() && state.connectionStatus == PhoneConnectionStatus.NO_PHONE,
                onShowPairingQr = onShowPairingQr,
                showResetFiltersAction = mediaItems.isNotEmpty() && state.searchFilter.hasActiveCriteria,
                onResetFilters = { onSearchFilterChange(MediaSearchFilter()) },
                modifier = Modifier.weight(1f).fillMaxWidth(),
            )
        } else {
            DesktopPhotoGrid(
                items = visibleItems,
                thumbnailSizeDp = state.thumbnailSizeDp,
                thumbnailLoader = thumbnailLoader,
                selectionState = selectionState,
                onSelectionChange = onSelectionChange,
                onOpenItem = onOpenItem,
                onEditItem = onEditItem,
                onShowInFolder = onShowInFolder,
                onShowInfo = onShowInfo,
                onToggleFavorite = onToggleFavorite,
                onSetSelectionFavorite = onSetSelectionFavorite,
                customAlbums = customAlbums,
                onAddSelectionToAlbum = onAddSelectionToAlbum,
                onCreateAlbumWithSelection = onCreateAlbumWithSelection,
                onCopySelection = onCopySelection,
                onExportSelection = onExportSelection,
                onSetSelectionPrivate = onSetSelectionPrivate,
                onMoveSelectionToTrash = onMoveSelectionToTrash,
                modifier = Modifier.weight(1f).fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun LowDiskBanner(
    onChangeFolder: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val statusColors = LocalSyncStatusColors.current
    val shape = RoundedCornerShape(PhotoSyncRadiusTokens.CARD.dp)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(statusColors.pending.copy(alpha = 0.14f))
            .border(1.dp, statusColors.pending.copy(alpha = 0.4f), shape)
            .padding(horizontal = PhotoSyncSpacing.lg, vertical = PhotoSyncSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = "Backup drive is almost full.",
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
        )
        OutlinedButton(onClick = onChangeFolder) {
            Text("Change folder")
        }
    }
}

@Composable
private fun EmptyLibraryState(
    message: String,
    showPairAction: Boolean,
    onShowPairingQr: () -> Unit,
    showResetFiltersAction: Boolean = false,
    onResetFilters: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.padding(PhotoSyncSpacing.xl),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(RoundedCornerShape(PhotoSyncRadiusTokens.CARD.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(PhotoSyncRadiusTokens.CARD.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (showPairAction) PhotoSyncIcons.Devices else PhotoSyncIcons.Photos,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(28.dp),
            )
        }
        Spacer(modifier = Modifier.height(PhotoSyncSpacing.lg))
        Text(
            text = message,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Spacer(modifier = Modifier.height(PhotoSyncSpacing.xs))
        Text(
            text = when {
                showPairAction -> "Open Devices to scan the pairing QR code from your Android phone."
                showResetFiltersAction -> "Try clearing one or more active search filters."
                else -> "Photos and videos from your phone will organize by Year/Month."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (showPairAction) {
            Spacer(modifier = Modifier.height(PhotoSyncSpacing.lg))
            Button(onClick = onShowPairingQr) {
                Text("Show QR")
            }
        } else if (showResetFiltersAction) {
            Spacer(modifier = Modifier.height(PhotoSyncSpacing.lg))
            OutlinedButton(onClick = onResetFilters) {
                Text("Clear filters")
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreenShell(
    themeMode: ThemeMode,
    onThemeModeChange: (ThemeMode) -> Unit,
    desktopSettings: DesktopSettings = DesktopSettings(),
    storageStats: StorageUsageStats = StorageUsageStats(),
    syncPaused: Boolean = false,
    autoStartMessage: String? = null,
    onToggleSyncPaused: (Boolean) -> Unit = {},
    onPickBackupFolder: () -> Unit = {},
    onOpenBackupFolder: () -> Unit = {},
    onMinimizeToTrayChange: (Boolean) -> Unit = {},
    onAutoStartChange: (Boolean) -> Unit = {},
    appLockState: AppLockState = AppLockState(),
    onSetPin: (newPin: String, currentPin: String?) -> PinSetupResult = { _, _ -> PinSetupResult.Success },
    onDisablePin: (currentPin: String) -> Boolean = { true },
    onSetLockOnMinimize: (Boolean) -> Unit = {},
    onLockAppNow: () -> Unit = {},
    aiCapabilities: AiCapabilitiesResponse = PcGpuCapabilitiesProbe.probe(),
    aiAcceptingJobs: Boolean = true,
    aiJobs: List<AiJobSnapshot> = emptyList(),
    onToggleAiAcceptingJobs: (Boolean) -> Unit = {},
    onCancelAiJob: (String) -> Unit = {},
    onClearFinishedAiJobs: () -> Unit = {},
    generativeSettings: GenerativeRuntimeSettings = GenerativeRuntimeSettings(),
    pythonBridgeStatus: PythonBridgeStatus? = null,
    onUpdateGenerativeSettings: ((GenerativeRuntimeSettings) -> GenerativeRuntimeSettings) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val scrollState = rememberScrollState()
    var showPinDialog by remember { mutableStateOf(false) }
    var showDisablePinDialog by remember { mutableStateOf(false) }
    var currentPinInput by remember { mutableStateOf("") }
    var newPinInput by remember { mutableStateOf("") }
    var confirmPinInput by remember { mutableStateOf("") }
    var pinDialogError by remember { mutableStateOf<String?>(null) }
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(PhotoSyncSpacing.xl),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().widthIn(max = 880.dp),
            verticalArrangement = Arrangement.spacedBy(PhotoSyncSpacing.lg),
        ) {
            Text(
                text = "Settings",
                style = MaterialTheme.typography.headlineSmall,
            )

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(PhotoSyncRadiusTokens.CARD.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            ) {
            Column(
                modifier = Modifier.padding(PhotoSyncSpacing.lg),
                verticalArrangement = Arrangement.spacedBy(PhotoSyncSpacing.sm),
            ) {
                Text(
                    text = "Backup folder",
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = "New uploads organize into Year/Month subfolders here without overwriting existing files.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                SelectionContainer {
                    Text(
                        text = desktopSettings.backupFolder.toAbsolutePath().toString(),
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                if (storageStats.totalBytes > 0L) {
                    val librarySizeText = PhotoInfoFormatter.formatByteSize(storageStats.libraryBytes)
                    val freeText = PhotoInfoFormatter.formatByteSize(storageStats.usableBytes)
                    val totalText = PhotoInfoFormatter.formatByteSize(storageStats.totalBytes)
                    Text(
                        text = "Library: ${storageStats.libraryItemCount} items ($librarySizeText) · Free: $freeText of $totalText",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (storageStats.lowSpaceWarning) {
                            LocalSyncStatusColors.current.pending
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                    if (storageStats.lowSpaceWarning) {
                        Text(
                            text = "Backup drive is almost full. Choose another drive or free up space.",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = LocalSyncStatusColors.current.failed,
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(PhotoSyncSpacing.sm)) {
                    Button(onClick = onPickBackupFolder) {
                        Text("Change folder")
                    }
                    OutlinedButton(onClick = onOpenBackupFolder) {
                        Text("Open folder")
                    }
                }
            }
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(PhotoSyncRadiusTokens.CARD.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        ) {
            Column(
                modifier = Modifier.padding(PhotoSyncSpacing.lg),
                verticalArrangement = Arrangement.spacedBy(PhotoSyncSpacing.sm),
            ) {
                Text(
                    text = "Appearance",
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = "Choose how PhotoSync looks on Windows.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(PhotoSyncSpacing.sm)) {
                    ThemeMode.entries.forEach { mode ->
                        FilterChip(
                            selected = themeMode == mode,
                            onClick = { onThemeModeChange(mode) },
                            label = { Text(mode.label) },
                        )
                    }
                }
            }
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(PhotoSyncRadiusTokens.CARD.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        ) {
            Column(
                modifier = Modifier.padding(PhotoSyncSpacing.lg),
                verticalArrangement = Arrangement.spacedBy(PhotoSyncSpacing.md),
            ) {
                Text(
                    text = "System tray & sync",
                    style = MaterialTheme.typography.titleMedium,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Keep running in system tray on close", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            "Minimizes to the Windows notification area so phone backups stay active.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = desktopSettings.minimizeToTrayOnClose,
                        onCheckedChange = onMinimizeToTrayChange,
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Start automatically with Windows", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            "Launches PhotoSync minimized in the tray when you sign in.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (!autoStartMessage.isNullOrBlank()) {
                            Text(
                                text = autoStartMessage,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                    Switch(
                        checked = desktopSettings.autoStartEnabled,
                        onCheckedChange = onAutoStartChange,
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Pause incoming sync", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            "Temporarily pause uploads from paired phones.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = syncPaused,
                        onCheckedChange = onToggleSyncPaused,
                    )
                }
            }
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(PhotoSyncRadiusTokens.CARD.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        ) {
            Column(
                modifier = Modifier.padding(PhotoSyncSpacing.lg),
                verticalArrangement = Arrangement.spacedBy(PhotoSyncSpacing.md),
            ) {
                Text(
                    text = "Privacy & App Lock",
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = if (appLockState.isConfigured) {
                        "App Lock PIN is enabled. Hidden items inside the Private album require your PIN."
                    } else {
                        "Protect PhotoSync and the Private album with a PIN or passcode."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(PhotoSyncSpacing.sm)) {
                    Button(
                        onClick = {
                            currentPinInput = ""
                            newPinInput = ""
                            confirmPinInput = ""
                            pinDialogError = null
                            showPinDialog = true
                        },
                    ) {
                        Text(if (appLockState.isConfigured) "Change PIN" else "Set PIN")
                    }
                    if (appLockState.isConfigured) {
                        OutlinedButton(onClick = onLockAppNow) {
                            Text("Lock now")
                        }
                        OutlinedButton(
                            onClick = {
                                currentPinInput = ""
                                pinDialogError = null
                                showDisablePinDialog = true
                            },
                        ) {
                            Text("Disable PIN")
                        }
                    }
                }
                if (appLockState.isConfigured) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Lock automatically on minimize or close to tray", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                "Requires your PIN again when reopening PhotoSync.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = appLockState.lockOnMinimize,
                            onCheckedChange = onSetLockOnMinimize,
                        )
                    }
                }
            }
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(PhotoSyncRadiusTokens.CARD.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        ) {
            Column(
                modifier = Modifier.padding(PhotoSyncSpacing.lg),
                verticalArrangement = Arrangement.spacedBy(PhotoSyncSpacing.md),
            ) {
                Text(
                    text = "Local AI Runtime & GPU",
                    style = MaterialTheme.typography.titleMedium,
                )
                val vramLabel = if (aiCapabilities.vramGb > 0f) {
                    String.format(Locale.US, " · %.1f GB VRAM", aiCapabilities.vramGb)
                } else {
                    ""
                }
                Text(
                    text = "${aiCapabilities.gpuName}$vramLabel · Backend: ${aiCapabilities.backendName}",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = "${aiCapabilities.supportedOperations.size} AI operations enabled · " +
                        "${AiModelLicenseRegistry.BUILTIN_V4_COMPONENTS.size + AiModelLicenseRegistry.BUILTIN_V5_COMPONENTS.size} Apache-2.0 local modules verified.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                aiCapabilities.unavailableReason?.let { reason ->
                    Text(
                        text = reason,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Accept background AI jobs", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            "Runs local AI Studio jobs and remote requests from paired phones on this PC.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = aiAcceptingJobs,
                        onCheckedChange = onToggleAiAcceptingJobs,
                    )
                }

                Text(
                    text = "V5 Generative AI execution mode",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(PhotoSyncSpacing.sm),
                    verticalArrangement = Arrangement.spacedBy(PhotoSyncSpacing.sm),
                ) {
                    GenerativeExecutionMode.entries.forEach { mode ->
                        FilterChip(
                            selected = generativeSettings.mode == mode,
                            onClick = {
                                onUpdateGenerativeSettings { current ->
                                    current.copy(
                                        mode = mode,
                                        cloudApiEnabled = if (mode == GenerativeExecutionMode.CLOUD_OPT_IN) true else current.cloudApiEnabled,
                                    )
                                }
                            },
                            label = { Text(mode.label) },
                        )
                    }
                }

                if (generativeSettings.mode == GenerativeExecutionMode.LOCAL_PYTHON_BRIDGE) {
                    val statusText = when {
                        pythonBridgeStatus == null -> "Checking local Python environment..."
                        pythonBridgeStatus.pythonAvailable && pythonBridgeStatus.diffusersInstalled ->
                            "Detected ${pythonBridgeStatus.versionLabel ?: "Python"} with Diffusers ready."
                        pythonBridgeStatus.pythonAvailable ->
                            "Detected ${pythonBridgeStatus.versionLabel ?: "Python"} (Diffusers optional; built-in local fallback active)."
                        else ->
                            "Python not found on '${generativeSettings.pythonCommand}'; built-in local generative fallback active."
                    }
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = generativeSettings.pythonCommand,
                        onValueChange = { cmd ->
                            onUpdateGenerativeSettings { it.copy(pythonCommand = cmd) }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Python command") },
                        singleLine = true,
                    )
                    OutlinedTextField(
                        value = generativeSettings.localBridgeScriptPath,
                        onValueChange = { path ->
                            onUpdateGenerativeSettings { it.copy(localBridgeScriptPath = path) }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Diffusers bridge script path (optional)") },
                        singleLine = true,
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Cloud Generative AI (Opt-In)", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            "Disabled by default. Photos stay strictly on this PC unless you opt in with your own endpoint.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = generativeSettings.cloudApiEnabled,
                        onCheckedChange = { enabled ->
                            onUpdateGenerativeSettings { current ->
                                current.copy(
                                    cloudApiEnabled = enabled,
                                    mode = if (!enabled && current.mode == GenerativeExecutionMode.CLOUD_OPT_IN) {
                                        GenerativeExecutionMode.LOCAL_AUTO
                                    } else {
                                        current.mode
                                    },
                                )
                            }
                        },
                    )
                }

                if (generativeSettings.cloudApiEnabled) {
                    OutlinedTextField(
                        value = generativeSettings.cloudEndpointUrl,
                        onValueChange = { url ->
                            onUpdateGenerativeSettings { it.copy(cloudEndpointUrl = url) }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Cloud endpoint URL (https://...)") },
                        singleLine = true,
                    )
                    OutlinedTextField(
                        value = generativeSettings.cloudApiKey,
                        onValueChange = { key ->
                            onUpdateGenerativeSettings { it.copy(cloudApiKey = key) }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("API key (optional)") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                    )
                }

                if (aiJobs.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "Recent AI queue (${aiJobs.size})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        if (aiJobs.any { it.status.isTerminal }) {
                            OutlinedButton(onClick = onClearFinishedAiJobs) {
                                Text("Clear finished")
                            }
                        }
                    }
                    aiJobs.take(5).forEach { job ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.background.copy(alpha = 0.55f))
                                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(8.dp))
                                .padding(horizontal = PhotoSyncSpacing.md, vertical = PhotoSyncSpacing.sm),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${job.operation.displayName} · ${job.fileName}",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    text = "${job.status.name} (${job.progressPercent}%)" +
                                        (job.statusMessage?.let { " - $it" } ?: ""),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (!job.status.isTerminal) {
                                OutlinedButton(onClick = { onCancelAiJob(job.jobId) }) {
                                    Text("Cancel")
                                }
                            }
                        }
                    }
                }
            }
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(PhotoSyncRadiusTokens.CARD.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        ) {
            Column(
                modifier = Modifier.padding(PhotoSyncSpacing.lg),
                verticalArrangement = Arrangement.spacedBy(PhotoSyncSpacing.xs),
            ) {
                Text(
                    text = "About",
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = "${DesktopAppConfig.APP_NAME} v${DesktopAppConfig.APP_VERSION} · Protocol v${DesktopAppConfig.protocolVersion}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        }
    }

    if (showPinDialog) {
        AlertDialog(
            onDismissRequest = { showPinDialog = false },
            title = { Text(if (appLockState.isConfigured) "Change App Lock PIN" else "Set App Lock PIN") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(PhotoSyncSpacing.sm)) {
                    if (appLockState.isConfigured) {
                        OutlinedTextField(
                            value = currentPinInput,
                            onValueChange = { currentPinInput = it; pinDialogError = null },
                            label = { Text("Current PIN") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                        )
                    }
                    OutlinedTextField(
                        value = newPinInput,
                        onValueChange = { newPinInput = it; pinDialogError = null },
                        label = { Text("New PIN / Passcode (min 4 chars)") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                    )
                    OutlinedTextField(
                        value = confirmPinInput,
                        onValueChange = { confirmPinInput = it; pinDialogError = null },
                        label = { Text("Confirm new PIN") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                    )
                    if (pinDialogError != null) {
                        Text(
                            text = pinDialogError.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (newPinInput != confirmPinInput) {
                            pinDialogError = "New PIN entries do not match."
                            return@Button
                        }
                        when (val res = onSetPin(newPinInput, if (appLockState.isConfigured) currentPinInput else null)) {
                            PinSetupResult.Success -> showPinDialog = false
                            is PinSetupResult.Error -> pinDialogError = res.message
                        }
                    },
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { showPinDialog = false }) {
                    Text("Cancel")
                }
            },
        )
    }

    if (showDisablePinDialog) {
        AlertDialog(
            onDismissRequest = { showDisablePinDialog = false },
            title = { Text("Disable App Lock?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(PhotoSyncSpacing.sm)) {
                    OutlinedTextField(
                        value = currentPinInput,
                        onValueChange = { currentPinInput = it; pinDialogError = null },
                        label = { Text("Enter current PIN") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                    )
                    if (pinDialogError != null) {
                        Text(
                            text = pinDialogError.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (onDisablePin(currentPinInput)) {
                            showDisablePinDialog = false
                        } else {
                            pinDialogError = "Incorrect PIN."
                        }
                    },
                ) {
                    Text("Disable")
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { showDisablePinDialog = false }) {
                    Text("Cancel")
                }
            },
        )
    }
}

@Composable
private fun ScreenPlaceholder(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(PhotoSyncSpacing.xl),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = title,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(32.dp),
        )
        Spacer(modifier = Modifier.height(PhotoSyncSpacing.md))
        Text(
            text = title,
            style = MaterialTheme.typography.headlineSmall,
        )
        Spacer(modifier = Modifier.height(PhotoSyncSpacing.xs))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
