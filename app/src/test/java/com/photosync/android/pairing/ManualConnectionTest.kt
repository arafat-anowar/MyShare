package com.photosync.android.pairing

import com.photosync.android.security.createTestCredentialStore
import com.photosync.shared.mock.MockPhotoSyncServer
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ManualConnectionTest {

    @Test
    fun `validator normalizes host and rejects invalid port or fingerprint`() {
        val valid = ManualConnectionValidator.buildManualPairingPayload(
            rawHost = "https://192.168.1.42/",
            rawPort = "8443",
            rawFingerprint = "SHA256:" + "AB:".repeat(31) + "AB",
            rawToken = "tok-123",
        )
        assertTrue(valid.isSuccess)
        assertEquals("192.168.1.42", valid.getOrThrow().ip)

        assertTrue(
            ManualConnectionValidator.buildManualPairingPayload(
                rawHost = "192.168.1.42",
                rawPort = "99999",
                rawFingerprint = "a".repeat(64),
                rawToken = "tok",
            ).isFailure,
        )
        assertTrue(
            ManualConnectionValidator.buildManualPairingPayload(
                rawHost = "192.168.1.42",
                rawPort = "8443",
                rawFingerprint = "invalid-fp",
                rawToken = "tok",
            ).isFailure,
        )
    }

    @Test
    fun `reconnectManual updates stored endpoint after verifying ping`() = runTest {
        MockPhotoSyncServer(serverName = "Manual-PC").use { server ->
            val newPort = server.start()
            val qr = server.issuePairingPayload(advertiseIp = "127.0.0.1")
            val store = createTestCredentialStore()
            val repo = PairingRepository(store, deviceNameProvider = { "Test" })

            assertTrue(repo.pairWithQr(qr).isSuccess)
            repo.updateEndpoint("127.0.0.1", 1)

            val reconnected = repo.reconnectManual("127.0.0.1", newPort.toString())
            assertTrue(reconnected.isSuccess)
            assertEquals(newPort, repo.credentials.value?.port)
        }
    }
}
