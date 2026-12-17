package com.photosync.android.pairing

import com.photosync.android.ui.components.PcConnectionStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Tracks live PC availability via `GET /ping` + mDNS rediscovery.
 */
class ConnectionMonitor(
    private val pairingRepository: PairingRepository,
) {
    private val refreshMutex = Mutex()

    private val _status = MutableStateFlow(
        if (pairingRepository.credentials.value == null) {
            PcConnectionStatus.NotPaired
        } else {
            PcConnectionStatus.Offline
        },
    )
    val status: StateFlow<PcConnectionStatus> = _status.asStateFlow()

    private val _isChecking = MutableStateFlow(false)
    val isChecking: StateFlow<Boolean> = _isChecking.asStateFlow()

    suspend fun refreshStatus(): PcConnectionStatus = refreshMutex.withLock {
        val creds = pairingRepository.credentials.value
        if (creds == null) {
            _status.value = PcConnectionStatus.NotPaired
            return@withLock PcConnectionStatus.NotPaired
        }

        _isChecking.value = true
        return@withLock try {
            val reachable = pairingRepository.pingOrRediscover()
            val next = if (reachable) PcConnectionStatus.Online else PcConnectionStatus.Offline
            _status.value = next
            next
        } finally {
            _isChecking.value = false
        }
    }

    fun markPairedOnline() {
        _status.value = PcConnectionStatus.Online
    }

    fun markUnpaired() {
        _status.value = PcConnectionStatus.NotPaired
    }
}
