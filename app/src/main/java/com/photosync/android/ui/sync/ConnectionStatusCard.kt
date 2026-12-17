package com.photosync.android.ui.sync

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.photosync.android.ui.components.PcConnectionStatus
import com.photosync.android.ui.theme.LocalSyncStatusColors

/**
 * Sync tab overview displaying live PC connection status and quick actions.
 */
@Composable
fun SyncConnectionShellScreen(
    status: PcConnectionStatus,
    pairedPcName: String?,
    pairedPcAddress: String?,
    isChecking: Boolean,
    isPaused: Boolean = false,
    onCheckConnectionClick: () -> Unit,
    onPairOrUpdateIpClick: () -> Unit,
    onTogglePauseClick: () -> Unit = {},
    modifier: Modifier = Modifier,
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

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            text = "Sync",
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onBackground,
        )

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
                        Button(
                            onClick = onCheckConnectionClick,
                            enabled = !isChecking,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp),
                        ) {
                            Text(if (isChecking) "Checking..." else "Retry")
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

                if (status != PcConnectionStatus.NotPaired) {
                    OutlinedButton(
                        onClick = onTogglePauseClick,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp),
                    ) {
                        Text(if (isPaused) "Resume backup" else "Pause backup")
                    }
                }
            }
        }
    }
}

private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)
