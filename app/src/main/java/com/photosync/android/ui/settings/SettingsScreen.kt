package com.photosync.android.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PhonelinkLock
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.photosync.android.BuildConfig
import com.photosync.android.ui.theme.LocalSyncStatusColors
import com.photosync.android.ui.theme.PhotoSyncTheme

/**
 * Grouped settings screen shell matching design-mobile.md Section 4.6.
 */
@Composable
fun SettingsScreen(
    state: SettingsUiState,
    onPairClick: () -> Unit,
    onWifiOnlyChange: (Boolean) -> Unit,
    onChargingOnlyChange: (Boolean) -> Unit,
    onBackupVideosChange: (Boolean) -> Unit,
    onThemeModeChange: (ThemeMode) -> Unit,
    onUnpairClick: () -> Unit,
    onSyncHubClick: (() -> Unit)? = null,
    onRestoreFromPcClick: (() -> Unit)? = null,
    onFreeUpSpaceClick: (() -> Unit)? = null,
    onPendingClick: (() -> Unit)? = null,
    onLocationsClick: (() -> Unit)? = null,
    onAppLockChange: (Boolean) -> Unit = {},
    onLockOnBackgroundChange: (Boolean) -> Unit = {},
    privacyError: String? = null,
    onBackClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val syncColors = LocalSyncStatusColors.current
    var showUnpairConfirm by remember { mutableStateOf(false) }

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
                text = "Settings",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onBackground,
            )
        }

        SettingsGroup(title = "PC Connection") {
            SettingsActionRow(
                icon = Icons.Rounded.Computer,
                iconTint = if (state.isPaired) syncColors.synced else MaterialTheme.colorScheme.primary,
                title = "Paired PC",
                subtitle = if (state.isPaired) {
                    listOfNotNull(state.pairedPcName, state.pairedPcAddress).joinToString(" • ")
                } else {
                    "Not paired — tap to pair"
                },
                onClick = onPairClick,
            )
            if (onSyncHubClick != null) {
                SettingsDivider()
                SettingsActionRow(
                    icon = Icons.Rounded.CloudSync,
                    iconTint = MaterialTheme.colorScheme.primary,
                    title = "Sync hub",
                    subtitle = "Connection status, progress, and failed uploads",
                    onClick = onSyncHubClick,
                )
            }
            if (onRestoreFromPcClick != null) {
                SettingsDivider()
                SettingsActionRow(
                    icon = Icons.Rounded.CloudDownload,
                    iconTint = MaterialTheme.colorScheme.primary,
                    title = "Restore from PC",
                    subtitle = "Browse and download PC backups to phone",
                    onClick = onRestoreFromPcClick,
                )
            }
            if (onFreeUpSpaceClick != null) {
                SettingsDivider()
                SettingsActionRow(
                    icon = Icons.Rounded.CleaningServices,
                    iconTint = syncColors.synced,
                    title = "Free up space",
                    subtitle = "Remove local copies verified on your PC",
                    onClick = onFreeUpSpaceClick,
                )
            }
            SettingsDivider()
            SettingsActionRow(
                icon = Icons.Rounded.LinkOff,
                iconTint = if (state.isPaired) syncColors.failed else MaterialTheme.colorScheme.onSurfaceVariant,
                title = "Unpair PC",
                subtitle = if (state.isPaired) {
                    "Disconnect and remove stored device key"
                } else {
                    "No PC currently paired"
                },
                titleColor = if (state.isPaired) syncColors.failed else MaterialTheme.colorScheme.onSurfaceVariant,
                enabled = state.isPaired,
                onClick = { showUnpairConfirm = true },
            )
        }

        SettingsGroup(title = "Backup") {
            SettingsSwitchRow(
                icon = Icons.Rounded.Wifi,
                title = "Wi-Fi only",
                subtitle = "Back up only on Wi-Fi networks",
                checked = state.wifiOnly,
                onCheckedChange = onWifiOnlyChange,
            )
            SettingsDivider()
            SettingsSwitchRow(
                icon = Icons.Rounded.BatteryChargingFull,
                title = "Charging only",
                subtitle = "Wait until the device is charging",
                checked = state.chargingOnly,
                onCheckedChange = onChargingOnlyChange,
            )
            SettingsDivider()
            SettingsSwitchRow(
                icon = Icons.Rounded.Videocam,
                title = "Videos",
                subtitle = "Include videos in automatic backup",
                checked = state.backupVideos,
                onCheckedChange = onBackupVideosChange,
            )
            if (onPendingClick != null) {
                SettingsDivider()
                SettingsActionRow(
                    icon = Icons.Rounded.Schedule,
                    iconTint = MaterialTheme.colorScheme.primary,
                    title = "Pending backups",
                    subtitle = "View photos and videos waiting to upload",
                    onClick = onPendingClick,
                )
            }
        }

        if (onLocationsClick != null) {
            SettingsGroup(title = "Library Tools") {
                SettingsActionRow(
                    icon = Icons.Rounded.LocationOn,
                    iconTint = MaterialTheme.colorScheme.primary,
                    title = "Photo locations",
                    subtitle = "Browse geotagged photos and videos by place",
                    onClick = onLocationsClick,
                )
            }
        }

        SettingsGroup(title = "Privacy") {
            SettingsSwitchRow(
                icon = Icons.Rounded.Lock,
                title = "App lock",
                subtitle = "Require fingerprint, face unlock, or device PIN",
                checked = state.appLockEnabled,
                onCheckedChange = onAppLockChange,
            )
            SettingsDivider()
            SettingsSwitchRow(
                icon = Icons.Rounded.PhonelinkLock,
                title = "Lock when backgrounded",
                subtitle = "Re-lock immediately when leaving PhotoSync",
                checked = state.lockOnBackground,
                enabled = state.appLockEnabled,
                onCheckedChange = onLockOnBackgroundChange,
            )
        }
        privacyError?.let { msg ->
            Text(
                text = msg,
                style = MaterialTheme.typography.bodySmall,
                color = syncColors.failed,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }

        SettingsGroup(title = "Appearance") {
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
                        imageVector = Icons.Rounded.Palette,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = "Theme",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ThemeMode.entries.forEach { mode ->
                        FilterChip(
                            selected = state.themeMode == mode,
                            onClick = { onThemeModeChange(mode) },
                            label = {
                                Text(
                                    text = mode.label,
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                                selectedLabelColor = MaterialTheme.colorScheme.primary,
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp),
                        )
                    }
                }
            }
        }

        Text(
            text = "PhotoSync v${BuildConfig.VERSION_NAME}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
        Spacer(modifier = Modifier.height(8.dp))
    }

    if (showUnpairConfirm) {
        AlertDialog(
            onDismissRequest = { showUnpairConfirm = false },
            containerColor = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(24.dp),
            title = {
                Text(
                    text = "Unpair ${state.pairedPcName ?: "PC"}?",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            },
            text = {
                Text(
                    text = "This removes the stored device key from your phone. Photos already backed up on your PC will not be deleted.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showUnpairConfirm = false
                        onUnpairClick()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = syncColors.failed,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                ) {
                    Text("Unpair")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showUnpairConfirm = false },
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                ) {
                    Text("Cancel")
                }
            },
        )
    }
}

@Composable
private fun SettingsGroup(
    title: String,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(content = content)
        }
    }
}

@Composable
private fun SettingsDivider() {
    HorizontalDivider(
        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f),
        modifier = Modifier.padding(horizontal = 16.dp),
    )
}

@Composable
private fun SettingsActionRow(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    titleColor: Color = MaterialTheme.colorScheme.onSurface,
    enabled: Boolean = true,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 64.dp)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(24.dp),
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                color = titleColor,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true,
) {
    val contentAlpha = if (enabled) 1f else 0.45f
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 64.dp)
            .clickable(enabled = enabled, role = Role.Switch) { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary.copy(alpha = contentAlpha),
            modifier = Modifier.size(24.dp),
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = contentAlpha),
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = contentAlpha),
            )
        }
        Switch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onCheckedChange,
        )
    }
}

@Preview(name = "Settings Dark")
@Composable
private fun SettingsScreenDarkPreview() {
    PhotoSyncTheme(darkTheme = true) {
        SettingsScreen(
            state = SettingsUiState(
                pairedPcName = "Workstation-PC",
                pairedPcAddress = "192.168.1.42",
                wifiOnly = true,
                chargingOnly = false,
                backupVideos = true,
                themeMode = ThemeMode.Dark,
            ),
            onPairClick = {},
            onWifiOnlyChange = {},
            onChargingOnlyChange = {},
            onBackupVideosChange = {},
            onThemeModeChange = {},
            onUnpairClick = {},
        )
    }
}

@Preview(name = "Settings Light")
@Composable
private fun SettingsScreenLightPreview() {
    PhotoSyncTheme(darkTheme = false) {
        SettingsScreen(
            state = SettingsUiState(),
            onPairClick = {},
            onWifiOnlyChange = {},
            onChargingOnlyChange = {},
            onBackupVideosChange = {},
            onThemeModeChange = {},
            onUnpairClick = {},
        )
    }
}
