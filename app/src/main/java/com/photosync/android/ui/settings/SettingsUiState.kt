package com.photosync.android.ui.settings

enum class ThemeMode(val label: String) {
    System("System"),
    Light("Light"),
    Dark("Dark"),
}

/**
 * UI state for the Settings screen shell.
 */
data class SettingsUiState(
    val pairedPcName: String? = null,
    val pairedPcAddress: String? = null,
    val wifiOnly: Boolean = true,
    val chargingOnly: Boolean = false,
    val backupVideos: Boolean = true,
    val themeMode: ThemeMode = ThemeMode.System,
    val appLockEnabled: Boolean = false,
    val lockOnBackground: Boolean = true,
) {
    val isPaired: Boolean
        get() = !pairedPcName.isNullOrBlank()
}
