package com.photosync.android.pairing

import com.photosync.android.security.createTestCredentialStore
import com.photosync.android.ui.components.PcConnectionStatus
import com.photosync.shared.mock.MockPhotoSyncServer
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ConnectionMonitorTest {

    @Test
    fun `monitor transitions between NotPaired, Online, and Offline`() = runTest {
        val store = createTestCredentialStore()
        val repo = PairingRepository(store, deviceNameProvider = { "Test" })
        val monitor = ConnectionMonitor(repo)

        assertEquals(PcConnectionStatus.NotPaired, monitor.refreshStatus())

        val server = MockPhotoSyncServer(serverName = "Live-PC")
        server.start()
        val qr = server.issuePairingPayload(advertiseIp = "127.0.0.1")
        assertTrue(repo.pairWithQr(qr).isSuccess)
        assertEquals(PcConnectionStatus.Online, monitor.refreshStatus())

        server.close()
        assertEquals(PcConnectionStatus.Offline, monitor.refreshStatus())

        repo.unpair()
        monitor.markUnpaired()
        assertEquals(PcConnectionStatus.NotPaired, monitor.status.value)
    }
}
