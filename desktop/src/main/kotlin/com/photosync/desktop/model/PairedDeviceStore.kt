package com.photosync.desktop.model

import com.photosync.desktop.ui.theme.AppDataPaths
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.Json
import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest

/**
 * Thread-safe JSON store for paired phones in the user's app data folder.
 */
class PairedDeviceStore(
    private val storageFile: Path = AppDataPaths.appDataDir().resolve("paired-devices.json"),
) {
    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
    }
    private val lock = Any()
    private val _devices = MutableStateFlow(loadFromDisk())
    val devices: StateFlow<List<PairedDevice>> = _devices.asStateFlow()

    fun listAll(): List<PairedDevice> = _devices.value

    fun upsert(device: PairedDevice) {
        synchronized(lock) {
            val updated = _devices.value
                .filterNot { it.deviceId == device.deviceId }
                .plus(device)
                .sortedByDescending { it.pairedAtMillis }
            persist(updated)
        }
    }

    fun findByDeviceKey(candidateKey: String): PairedDevice? {
        if (candidateKey.isBlank()) return null
        val candidateBytes = candidateKey.toByteArray(Charsets.UTF_8)
        return _devices.value.firstOrNull { device ->
            val storedBytes = device.deviceKey.toByteArray(Charsets.UTF_8)
            MessageDigest.isEqual(storedBytes, candidateBytes)
        }
    }

    fun touchLastSeen(deviceId: String, timestampMillis: Long) {
        synchronized(lock) {
            val current = _devices.value
            val existing = current.firstOrNull { it.deviceId == deviceId } ?: return
            val updated = current.map {
                if (it.deviceId == deviceId) existing.copy(lastSeenMillis = timestampMillis) else it
            }
            persist(updated)
        }
    }

    fun remove(deviceId: String): Boolean {
        synchronized(lock) {
            val current = _devices.value
            val updated = current.filterNot { it.deviceId == deviceId }
            if (updated.size == current.size) return false
            persist(updated)
            return true
        }
    }

    private fun loadFromDisk(): List<PairedDevice> {
        if (!Files.exists(storageFile)) return emptyList()
        return runCatching {
            val content = Files.readString(storageFile)
            if (content.isBlank()) emptyList()
            else json.decodeFromString<List<PairedDevice>>(content)
        }.getOrDefault(emptyList())
    }

    private fun persist(devices: List<PairedDevice>) {
        val parent = storageFile.parent
        if (parent != null) {
            Files.createDirectories(parent)
        }
        Files.writeString(storageFile, json.encodeToString(devices))
        _devices.value = devices
    }
}
