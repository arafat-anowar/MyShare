package com.veylco.photosync.ui.settings

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BrightnessAuto
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PhonelinkLock
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.veylco.photosync.BuildConfig
import com.veylco.photosync.ui.theme.LocalSyncStatusColors
import com.veylco.photosync.ui.theme.PhotoSyncTheme

/**
 * Redesigned One UI-inspired Settings screen with a PC Connection hero card,
 * icon-badged grouped preference surfaces, segmented theme selector, and privacy controls.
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
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        SettingsTopHeader(onBackClick = onBackClick)

        PcConnectionHeroCard(
            state = state,
            syncedColor = syncColors.synced,
            failedColor = syncColors.failed,
            onPairClick = onPairClick,
            onSyncHubClick = onSyncHubClick,
            onUnpairRequest = { showUnpairConfirm = true },
        )

        val hasSyncDestinations = onSyncHubClick != null ||
            onRestoreFromPcClick != null ||
            onFreeUpSpaceClick != null ||
            onPendingClick != null

        if (hasSyncDestinations) {
            SettingsGroup(title = "Sync & Storage") {
                val rows = buildList<@Composable () -> Unit> {
                    if (onSyncHubClick != null) {
                        add {
                            SettingsNavRow(
                                icon = Icons.Rounded.CloudSync,
                                badgeColor = MaterialTheme.colorScheme.primary,
                                title = "Sync hub",
                                subtitle = "Connection status, progress, and failed uploads",
                                onClick = onSyncHubClick,
                            )
                        }
                    }
                    if (onRestoreFromPcClick != null) {
                        add {
                            SettingsNavRow(
                                icon = Icons.Rounded.CloudDownload,
                                badgeColor = Color(0xFF0091EA),
                                title = "Restore from PC",
                                subtitle = "Browse and download PC backups to phone",
                                onClick = onRestoreFromPcClick,
                            )
                        }
                    }
                    if (onFreeUpSpaceClick != null) {
                        add {
                            SettingsNavRow(
                                icon = Icons.Rounded.CleaningServices,
                                badgeColor = syncColors.synced,
                                title = "Free up space",
                                subtitle = "Remove local copies verified on your PC",
                                onClick = onFreeUpSpaceClick,
                            )
                        }
                    }
                    if (onPendingClick != null) {
                        add {
                            SettingsNavRow(
                                icon = Icons.Rounded.Schedule,
                                badgeColor = Color(0xFFFF8F00),
                                title = "Pending backups",
                                subtitle = "Review photos and videos waiting to upload",
                                onClick = onPendingClick,
                            )
                        }
                    }
                }
                rows.forEachIndexed { index, row ->
                    if (index > 0) SettingsDivider()
                    row()
                }
            }
        }

        SettingsGroup(title = "Backup Rules") {
            SettingsSwitchRow(
                icon = Icons.Rounded.Wifi,
                badgeColor = MaterialTheme.colorScheme.primary,
                title = "Wi-Fi only",
                subtitle = "Back up automatically only on Wi-Fi networks",
                checked = state.wifiOnly,
                onCheckedChange = onWifiOnlyChange,
            )
            SettingsDivider()
            SettingsSwitchRow(
                icon = Icons.Rounded.BatteryChargingFull,
                badgeColor = Color(0xFF2E7D32),
                title = "Charging only",
                subtitle = "Wait until the device is plugged in",
                checked = state.chargingOnly,
                onCheckedChange = onChargingOnlyChange,
            )
            SettingsDivider()
            SettingsSwitchRow(
                icon = Icons.Rounded.Videocam,
                badgeColor = Color(0xFF7B1FA2),
                title = "Include videos",
                subtitle = "Upload videos alongside photos during backup",
                checked = state.backupVideos,
                onCheckedChange = onBackupVideosChange,
            )
        }

        if (onLocationsClick != null) {
            SettingsGroup(title = "Library") {
                SettingsNavRow(
                    icon = Icons.Rounded.LocationOn,
                    badgeColor = Color(0xFFE53935),
                    title = "Photo locations",
                    subtitle = "Browse photos organized by captured city and coordinates",
                    onClick = onLocationsClick,
                )
            }
        }

        SettingsGroup(title = "Privacy & Security") {
            SettingsSwitchRow(
                icon = Icons.Rounded.Lock,
                badgeColor = MaterialTheme.colorScheme.primary,
                title = "App lock",
                subtitle = "Require fingerprint or screen lock when opening PhotoSync",
                checked = state.appLockEnabled,
                onCheckedChange = onAppLockChange,
            )
            SettingsDivider()
            SettingsSwitchRow(
                icon = Icons.Rounded.PhonelinkLock,
                badgeColor = Color(0xFF5C6BC0),
                title = "Lock when backgrounded",
                subtitle = "Re-lock immediately whenever you leave the app",
                checked = state.lockOnBackground,
                enabled = state.appLockEnabled,
                onCheckedChange = onLockOnBackgroundChange,
            )
            if (!privacyError.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = syncColors.failed.copy(alpha = 0.12f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = syncColors.failed,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = privacyError,
                            style = MaterialTheme.typography.bodySmall,
                            color = syncColors.failed,
                        )
                    }
                }
            }
        }

        SettingsGroup(title = "Appearance") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    SettingsIconBadge(
                        icon = Icons.Rounded.Palette,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "App theme",
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "Choose how PhotoSync adapts light and dark colors",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                ThemeSegmentedControl(
                    selectedMode = state.themeMode,
                    onThemeModeChange = onThemeModeChange,
                )
            }
        }

        SettingsFooterCard()
        Spacer(modifier = Modifier.height(10.dp))
    }

    if (showUnpairConfirm) {
        UnpairConfirmDialog(
            pcName = state.pairedPcName ?: "PC",
            errorColor = syncColors.failed,
            onDismiss = { showUnpairConfirm = false },
            onConfirm = {
                showUnpairConfirm = false
                onUnpairClick()
            },
        )
    }
}

@Composable
private fun SettingsTopHeader(onBackClick: (() -> Unit)?) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (onBackClick != null) {
            Surface(
                onClick = onBackClick,
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.size(40.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                        contentDescription = "Back",
                        tint = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                text = "Settings",
                fontSize = 26.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
                text = "PC backup, library & security",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun PcConnectionHeroCard(
    state: SettingsUiState,
    syncedColor: Color,
    failedColor: Color,
    onPairClick: () -> Unit,
    onSyncHubClick: (() -> Unit)?,
    onUnpairRequest: () -> Unit,
) {
    val accent = if (state.isPaired) syncedColor else MaterialTheme.colorScheme.primary
    Surface(
        shape = RoundedCornerShape(26.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.22f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = accent.copy(alpha = 0.14f),
                    modifier = Modifier.size(52.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Computer,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(26.dp),
                        )
                    }
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = accent.copy(alpha = 0.14f),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(accent),
                            )
                            Text(
                                text = if (state.isPaired) "Connected PC" else "Not paired",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = accent,
                            )
                        }
                    }
                    Text(
                        text = state.pairedPcName ?: "Connect to your PC",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = if (state.isPaired) {
                            state.pairedPcAddress ?: "Local Wi-Fi backup active"
                        } else {
                            "Scan the QR code in the PhotoSync PC app to start backing up"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = onPairClick,
                    shape = RoundedCornerShape(999.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = if (state.isPaired) Icons.Rounded.SwapHoriz else Icons.Rounded.QrCodeScanner,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.size(6.dp))
                    Text(
                        text = if (state.isPaired) "Switch PC" else "Pair PC",
                        fontWeight = FontWeight.SemiBold,
                    )
                }

                if (state.isPaired && onSyncHubClick != null) {
                    FilledTonalButton(
                        onClick = onSyncHubClick,
                        shape = RoundedCornerShape(999.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CloudSync,
                            contentDescription = "Open sync hub",
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.size(6.dp))
                        Text("Sync hub", fontWeight = FontWeight.Medium)
                    }
                }

                if (state.isPaired) {
                    Surface(
                        onClick = onUnpairRequest,
                        shape = RoundedCornerShape(999.dp),
                        color = failedColor.copy(alpha = 0.12f),
                        modifier = Modifier.defaultMinSize(minWidth = 42.dp, minHeight = 40.dp),
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 12.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.LinkOff,
                                contentDescription = "Unpair PC",
                                tint = failedColor,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        }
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
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 8.dp),
        )
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(content = content)
        }
    }
}

@Composable
private fun SettingsIconBadge(
    icon: ImageVector,
    tint: Color,
    enabled: Boolean = true,
) {
    val alpha = if (enabled) 1f else 0.45f
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = tint.copy(alpha = 0.14f * alpha),
        modifier = Modifier.size(38.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint.copy(alpha = alpha),
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun SettingsDivider() {
    HorizontalDivider(
        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f),
        modifier = Modifier.padding(start = 68.dp, end = 16.dp),
    )
}

@Composable
private fun SettingsNavRow(
    icon: ImageVector,
    badgeColor: Color,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 66.dp)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        SettingsIconBadge(icon = icon, tint = badgeColor, enabled = enabled)
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
private fun SettingsSwitchRow(
    icon: ImageVector,
    badgeColor: Color,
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
            .defaultMinSize(minHeight = 66.dp)
            .clickable(enabled = enabled, role = Role.Switch) { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        SettingsIconBadge(icon = icon, tint = badgeColor, enabled = enabled)
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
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
            colors = SwitchDefaults.colors(
                checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                checkedTrackColor = MaterialTheme.colorScheme.primary,
            ),
        )
    }
}

@Composable
private fun ThemeSegmentedControl(
    selectedMode: ThemeMode,
    onThemeModeChange: (ThemeMode) -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            ThemeMode.entries.forEach { mode ->
                val selected = selectedMode == mode
                val containerColor by animateColorAsState(
                    targetValue = if (selected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        Color.Transparent
                    },
                    label = "theme_segment_bg",
                )
                val contentColor by animateColorAsState(
                    targetValue = if (selected) {
                        MaterialTheme.colorScheme.onPrimary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    label = "theme_segment_fg",
                )
                val icon = when (mode) {
                    ThemeMode.System -> Icons.Rounded.BrightnessAuto
                    ThemeMode.Light -> Icons.Rounded.LightMode
                    ThemeMode.Dark -> Icons.Rounded.DarkMode
                }
                Surface(
                    onClick = { onThemeModeChange(mode) },
                    shape = RoundedCornerShape(14.dp),
                    color = containerColor,
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 44.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = contentColor,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.size(6.dp))
                        Text(
                            text = mode.label,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            color = contentColor,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsFooterCard() {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Security,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "PhotoSync v${BuildConfig.VERSION_NAME}",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "Private local Wi-Fi backup • Zero third-party cloud storage",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun UnpairConfirmDialog(
    pcName: String,
    errorColor: Color,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Surface(
                    shape = CircleShape,
                    color = errorColor.copy(alpha = 0.14f),
                    modifier = Modifier.size(52.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.LinkOff,
                            contentDescription = null,
                            tint = errorColor,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }
                Text(
                    text = "Unpair $pcName?",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = "This removes the stored pairing key from your phone. Photos already backed up on your PC stay safe.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    FilledTonalButton(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(999.dp),
                        contentPadding = PaddingValues(vertical = 12.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Cancel", fontWeight = FontWeight.SemiBold)
                    }
                    Button(
                        onClick = onConfirm,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = errorColor,
                            contentColor = Color.White,
                        ),
                        shape = RoundedCornerShape(999.dp),
                        contentPadding = PaddingValues(vertical = 12.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Unpair", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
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
            onSyncHubClick = {},
            onRestoreFromPcClick = {},
            onFreeUpSpaceClick = {},
            onPendingClick = {},
            onLocationsClick = {},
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
