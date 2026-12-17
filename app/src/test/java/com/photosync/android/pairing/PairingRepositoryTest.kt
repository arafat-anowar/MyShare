package com.photosync.android.pairing

import com.photosync.android.security.createTestCredentialStore
import com.photosync.shared.mock.MockPhotoSyncServer
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PairingRepositoryTest {

    @Test
    fun `pairs via QR against mock server and persists encrypted device key`() = runTest {
        MockPhotoSyncServer(serverName = "Studio-PC").use { server ->
            server.start()
            val qr = server.issuePairingPayload()
            val store = createTestCredentialStore()
            val repo = PairingRepository(store, deviceNameProvider = { "UnitTest-Phone" })

            val result = repo.pairWithQr(qr)
            assertTrue(result.isSuccess)
            val saved = result.getOrThrow()
            assertEquals("Studio-PC", saved.serverName)
            assertTrue(saved.deviceKey.isNotBlank())
            assertNotNull(store.load())

            // Single-use pairing token cannot be reused.
            val reuse = repo.pairWithQr(qr)
            assertTrue(reuse.isFailure)

            repo.unpair()
            assertNull(repo.credentials.value)
            assertNull(store.load())
        }
    }
}
