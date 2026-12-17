package com.photosync.android.sync

import android.content.Context
import com.photosync.android.security.KeyValueStorage
import com.photosync.android.security.SharedPreferencesStorage
import com.photosync.android.ui.settings.ThemeMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class SyncPreferences(
    val wifiOnly: Boolean = true,
    val chargingOnly: Boolean = false,
    val backupVideos: Boolean = true,
    val isPaused: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.System,
    val appLockEnabled: Boolean = false,
    val lockOnBackground: Boolean = true,
    val firstBackupCompleted: Boolean = false,
    val lastScanMillis: Long = 0L,
)

/**
 * Persists user backup constraints, pause state, theme preference, and scan markers.
 */
class SyncPreferencesStore(
    private val storage: KeyValueStorage,
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val _preferences = MutableStateFlow(readStored())
    val preferences: StateFlow<SyncPreferences> = _preferences.asStateFlow()

    private fun readStored(): SyncPreferences = runCatching {
        val raw = storage.getString(KEY_PREFS_JSON) ?: return SyncPreferences()
        json.decodeFromString<SyncPreferences>(raw)
    }.getOrDefault(SyncPreferences())

    private fun update(transform: (SyncPreferences) -> SyncPreferences) {
        val next = transform(_preferences.value)
        _preferences.value = next
        storage.putString(KEY_PREFS_JSON, json.encodeToString(next))
    }

    fun setWifiOnly(enabled: Boolean) = update { it.copy(wifiOnly = enabled) }

    fun setChargingOnly(enabled: Boolean) = update { it.copy(chargingOnly = enabled) }

    fun setBackupVideos(enabled: Boolean) = update { it.copy(backupVideos = enabled) }

    fun setPaused(paused: Boolean) = update { it.copy(isPaused = paused) }

    fun setThemeMode(mode: ThemeMode) = update { it.copy(themeMode = mode) }

    fun setAppLockEnabled(enabled: Boolean) = update { it.copy(appLockEnabled = enabled) }

    fun setLockOnBackground(enabled: Boolean) = update { it.copy(lockOnBackground = enabled) }

    fun markScanCompleted(timestampMillis: Long, firstBackupCompleted: Boolean? = null) =
        update { current ->
            current.copy(
                lastScanMillis = timestampMillis,
                firstBackupCompleted = firstBackupCompleted ?: current.firstBackupCompleted,
            )
        }

    companion object {
        private const val PREFS_NAME = "photosync_preferences"
        private const val KEY_PREFS_JSON = "sync_preferences_json"

        fun create(context: Context): SyncPreferencesStore {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            return SyncPreferencesStore(SharedPreferencesStorage(prefs))
        }
    }
}
