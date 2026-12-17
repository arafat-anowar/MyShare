package com.photosync.android.ui.sync

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.rounded.BatterySaver
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.photosync.android.data.SyncMediaEntity
import com.photosync.android.data.SyncSummaryCounts
import com.photosync.android.sync.BackupProgressState
import com.photosync.android.ui.components.PcConnectionStatus
import com.photosync.android.ui.theme.LocalSyncStatusColors
import com.photosync.android.ui.theme.PhotoSyncTheme

/**
 * Sync screen matching design-mobile.md Section 4.5:
 * overall progress, current file with thumbnail, pause/resume, "Sync now",
 * failed list with retry, and battery optimization guidance.
 */
@Composable
fun SyncScreen(
    status: PcConnectionStatus,
    pairedPcName: String?,
    pairedPcAddress: String?,
    isCheckingConnection: Boolean,
    isPaused: Boolean,
    summaryCounts: SyncSummaryCounts,
    progressState: BackupProgressState,
    failedItems: List<SyncMediaEntity>,
    onSyncNowClick: () -> Unit,
    onTogglePauseClick: () -> Unit,
    onCheckConnectionClick: () -> Unit,
    onPairOrUpdateIpClick: () -> Unit,
    onRetryFailedClick: () -> Unit,
    onBackClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val syncColors = LocalSyncStatusColors.current

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (onBackClick != null) {
                IconButton(onClick = onBackClick) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                        contentDescription = "Back",
                        tint = MaterialTheme.colorScheme.onBackground,
                    )
                }
            }
            Text(
                text = "Sync",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onBackground,
            )
        }

        PcConnectionCard(
            status = status,
            pairedPcName = pairedPcName,
            pairedPcAddress = pairedPcAddress,
            isChecking = isCheckingConnection,
            onCheckConnectionClick = onCheckConnectionClick,
            onPairOrUpdateIpClick = onPairOrUpdateIpClick,
        )

        if (status != PcConnectionStatus.NotPaired) {
            OverallProgressCard(
                summaryCounts = summaryCounts,
                progressState = progressState,
                isPaused = isPaused,
                onSyncNowClick = onSyncNowClick,
                onTogglePauseClick = onTogglePauseClick,
            )
        }

        if (progressState.isSyncing && progressState.currentFileName != null) {
            CurrentFileCard(progressState = progressState)
        }

        if (failedItems.isNotEmpty()) {
            FailedItemsCard(
                failedItems = failedItems,
                onRetryFailedClick = onRetryFailedClick,
                failedColor = syncColors.failed,
            )
        }

        BatteryOptimizationNoticeCard(
            onOpenBatterySettingsClick = { openBatterySettings(context) },
        )
    }
}

@Composable
private fun PcConnectionCard(
    status: PcConnectionStatus,
    pairedPcName: String?,
    pairedPcAddress: String?,
    isChecking: Boolean,
    onCheckConnectionClick: () -> Unit,
    onPairOrUpdateIpClick: () -> Unit,
) {
    val syncColors = LocalSyncStatusColors.current
    val (title, detail, icon, tint) = when (status) {
        PcConnectionStatus.NotPaired -> Quad(
            "Not paired",
            "Pair your PC to start backing up.",
            Icons.Rounded.LinkOff,
            MaterialTheme.colorScheme.onSurfaceVariant,
        )
        PcConnectionStatus.Online -> Quad(
            pairedPcName ?: "PC online",
            "Connected at ${pairedPcAddress ?: "local network"}",
            Icons.Rounded.CloudDone,
            syncColors.synced,
        )
        PcConnectionStatus.Syncing -> Quad(
            pairedPcName ?: "Syncing",
            "Uploading media to ${pairedPcAddress ?: "PC"}",
            Icons.Rounded.Sync,
            MaterialTheme.colorScheme.primary,
        )
        PcConnectionStatus.Offline -> Quad(
            pairedPcName ?: "PC offline",
            "Can't find your PC. Check that both are on the same Wi-Fi.",
            Icons.Rounded.CloudOff,
            syncColors.pending,
        )
    }

    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(28.dp),
                )
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = detail,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (status == PcConnectionStatus.NotPaired) {
                    Button(
                        onClick = onPairOrUpdateIpClick,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp),
                    ) {
                        Text("Scan QR")
                    }
                } else {
                    OutlinedButton(
                        onClick = onCheckConnectionClick,
                        enabled = !isChecking,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp),
                    ) {
                        Text(if (isChecking) "Checking..." else "Check PC")
                    }
                    OutlinedButton(
                        onClick = onPairOrUpdateIpClick,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp),
                    ) {
                        Text("Pair / IP")
                    }
                }
            }
        }
    }
}

@Composable
private fun OverallProgressCard(
    summaryCounts: SyncSummaryCounts,
    progressState: BackupProgressState,
    isPaused: Boolean,
    onSyncNowClick: () -> Unit,
    onTogglePauseClick: () -> Unit,
) {
    val total = summaryCounts.totalCount
    val synced = summaryCounts.syncedCount
    val progress = if (total > 0) (synced.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f
    val statusText = when {
        isPaused -> "Backup paused"
        progressState.isSyncing -> "Backing up (${progressState.completedCount + 1} of ${progressState.totalCount})"
        total == 0 -> "No media scanned yet"
        synced == total -> "All $total items backed up"
        else -> "$synced of $total backed up"
    }

    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = statusText,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier.fillMaxWidth(),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = onSyncNowClick,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 48.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Sync,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = "Sync now",
                        modifier = Modifier.padding(start = 6.dp),
                    )
                }
                OutlinedButton(
                    onClick = onTogglePauseClick,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 48.dp),
                ) {
                    Icon(
                        imageVector = if (isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = if (isPaused) "Resume" else "Pause",
                        modifier = Modifier.padding(start = 6.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun CurrentFileCard(progressState: BackupProgressState) {
    val fileProgress = if (progressState.currentFileTotalBytes > 0L) {
        (progressState.currentBytesUploaded.toFloat() / progressState.currentFileTotalBytes.toFloat())
            .coerceIn(0f, 1f)
    } else {
        0f
    }

    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AsyncImage(
                model = progressState.currentContentUri,
                contentDescription = progressState.currentFileName,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(4.dp)),
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = progressState.currentFileName.orEmpty(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                LinearProgressIndicator(
                    progress = { fileProgress },
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    text = "${formatMegabytes(progressState.currentBytesUploaded)} / ${formatMegabytes(progressState.currentFileTotalBytes)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun FailedItemsCard(
    failedItems: List<SyncMediaEntity>,
    onRetryFailedClick: () -> Unit,
    failedColor: androidx.compose.ui.graphics.Color,
) {
    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ErrorOutline,
                        contentDescription = null,
                        tint = failedColor,
                    )
                    Text(
                        text = "${failedItems.size} failed",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                TextButton(
                    onClick = onRetryFailedClick,
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                ) {
                    Text("Retry")
                }
            }

            failedItems.take(5).forEachIndexed { idx, item ->
                if (idx > 0) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
                }
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = item.displayName,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (!item.lastError.isNullOrBlank()) {
                        Text(
                            text = item.lastError,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BatteryOptimizationNoticeCard(
    onOpenBatterySettingsClick: () -> Unit,
) {
    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.BatterySaver,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
            Text(
                text = "Background backups may be delayed when battery optimization restricts PhotoSync.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            TextButton(
                onClick = onOpenBatterySettingsClick,
                modifier = Modifier.defaultMinSize(minHeight = 48.dp),
            ) {
                Text("Settings")
            }
        }
    }
}

private fun openBatterySettings(context: Context) {
    val intent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(intent) }
        .onFailure {
            val fallback = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = android.net.Uri.fromParts("package", context.packageName, null)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(fallback)
        }
}

private fun formatMegabytes(bytes: Long): String {
    val mb = bytes.toDouble() / (1024.0 * 1024.0)
    return "%.1f MB".format(mb)
}

private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

@Preview(name = "Sync Dark")
@Composable
private fun SyncScreenDarkPreview() {
    PhotoSyncTheme(darkTheme = true) {
        SyncScreen(
            status = PcConnectionStatus.Syncing,
            pairedPcName = "Desktop-PC",
            pairedPcAddress = "192.168.1.42:8443",
            isCheckingConnection = false,
            isPaused = false,
            summaryCounts = SyncSummaryCounts(totalCount = 128, syncedCount = 96, pendingCount = 32),
            progressState = BackupProgressState(
                isSyncing = true,
                currentFileName = "IMG_20261217.jpg",
                currentBytesUploaded = 2 * 1024 * 1024L,
                currentFileTotalBytes = 5 * 1024 * 1024L,
                completedCount = 96,
                totalCount = 128,
            ),
            failedItems = emptyList(),
            onSyncNowClick = {},
            onTogglePauseClick = {},
            onCheckConnectionClick = {},
            onPairOrUpdateIpClick = {},
            onRetryFailedClick = {},
        )
    }
}
