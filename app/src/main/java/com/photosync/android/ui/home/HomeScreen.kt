package com.photosync.android.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.photosync.android.permissions.MediaAccessLevel
import com.photosync.android.ui.components.PcConnectionStatus
import com.photosync.android.ui.components.PcStatusChip
import com.photosync.android.ui.components.SyncThreadBar
import com.photosync.android.ui.theme.LocalSyncStatusColors
import com.photosync.android.ui.theme.PhotoSyncTheme

/**
 * Photos home screen featuring the top bar, signature sync thread, and state-aware gallery shell.
 */
@Composable
fun HomeScreen(
    state: HomeUiState,
    onStatusClick: () -> Unit,
    onScanQrClick: () -> Unit,
    onRetryClick: () -> Unit,
    onRequestMediaPermissionClick: () -> Unit,
    onOpenSettingsClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxSize(),
    ) {
        HomeTopBar(
            pcStatus = state.pcStatus,
            onStatusClick = onStatusClick,
        )
        SyncThreadBar(
            visible = state.isSyncThreadVisible,
            progress = state.syncThreadProgress,
        )
        if (state.mediaAccessLevel == MediaAccessLevel.PartialSelected) {
            PartialAccessWarningBanner(
                onAllowAllClick = onOpenSettingsClick,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            contentAlignment = Alignment.Center,
        ) {
            when (state.bodyState) {
                HomeBodyState.NotPaired -> HomeStateCard(
                    icon = Icons.Rounded.QrCodeScanner,
                    message = "Pair your PC to start backing up.",
                    actionLabel = "Scan QR",
                    onAction = onScanQrClick,
                )
                HomeBodyState.PcOffline -> HomeStateCard(
                    icon = Icons.Rounded.CloudOff,
                    message = "Can't find your PC. Check that both are on the same Wi-Fi.",
                    actionLabel = "Retry",
                    onAction = onRetryClick,
                )
                HomeBodyState.NoPermission -> HomeStateCard(
                    icon = Icons.Rounded.Lock,
                    message = "Allow photo access to back up.",
                    actionLabel = "Open settings",
                    onAction = onRequestMediaPermissionClick,
                )
                HomeBodyState.Empty -> HomeStateCard(
                    icon = Icons.Rounded.PhotoLibrary,
                    message = "Photos you take will appear here.",
                    actionLabel = null,
                    onAction = null,
                )
                HomeBodyState.Ready -> HomeGalleryShell(pairedPcName = state.pairedPcName)
            }
        }
    }
}

@Composable
private fun PartialAccessWarningBanner(
    onAllowAllClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val syncColors = LocalSyncStatusColors.current
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = syncColors.pending.copy(alpha = 0.14f),
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.WarningAmber,
                contentDescription = null,
                tint = syncColors.pending,
                modifier = Modifier.size(20.dp),
            )
            Text(
                text = "Only selected photos are accessible. Allow full access to back up all photos.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            TextButton(
                onClick = onAllowAllClick,
                modifier = Modifier.defaultMinSize(minHeight = 48.dp),
            ) {
                Text("Allow all")
            }
        }
    }
}

@Composable
private fun HomeTopBar(
    pcStatus: PcConnectionStatus,
    onStatusClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = "PhotoSync",
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onBackground,
        )
        PcStatusChip(
            status = pcStatus,
            onClick = onStatusClick,
        )
    }
}

@Composable
private fun HomeStateCard(
    icon: ImageVector,
    message: String,
    actionLabel: String?,
    onAction: (() -> Unit)?,
) {
    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface,
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(36.dp),
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            if (actionLabel != null && onAction != null) {
                Spacer(modifier = Modifier.height(4.dp))
                Button(
                    onClick = onAction,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                ) {
                    Text(
                        text = actionLabel,
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
            }
        }
    }
}

@Composable
private fun HomeGalleryShell(pairedPcName: String?) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Recent",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
                text = pairedPcName?.let { "Connected to $it" } ?: "0 synced",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Card(
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surface,
            ),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = "Photos you take will appear here.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(16.dp),
            )
        }
    }
}

@Preview(name = "Home Not Paired Dark")
@Composable
private fun HomeScreenNotPairedDarkPreview() {
    PhotoSyncTheme(darkTheme = true) {
        HomeScreen(
            state = HomeUiState(
                pcStatus = PcConnectionStatus.NotPaired,
                bodyState = HomeBodyState.NotPaired,
            ),
            onStatusClick = {},
            onScanQrClick = {},
            onRetryClick = {},
            onRequestMediaPermissionClick = {},
            onOpenSettingsClick = {},
        )
    }
}

@Preview(name = "Home Syncing Light")
@Composable
private fun HomeScreenSyncingLightPreview() {
    PhotoSyncTheme(darkTheme = false) {
        HomeScreen(
            state = HomeUiState(
                pcStatus = PcConnectionStatus.Syncing,
                bodyState = HomeBodyState.Ready,
                mediaAccessLevel = MediaAccessLevel.PartialSelected,
                totalPendingOrActive = 10,
                completedInBatch = 6,
                pairedPcName = "Desktop-PC",
            ),
            onStatusClick = {},
            onScanQrClick = {},
            onRetryClick = {},
            onRequestMediaPermissionClick = {},
            onOpenSettingsClick = {},
        )
    }
}
