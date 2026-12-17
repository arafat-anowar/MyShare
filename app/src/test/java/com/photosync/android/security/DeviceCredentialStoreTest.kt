package com.photosync.android.security

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class DeviceCredentialStoreTest {
    @Test
    fun `encrypts device key at rest and round-trips credentials`() {
        val storage = InMemoryStorage()
        val cipher = JvmAesGcmCipher()
        val store = DeviceCredentialStore(
            storage = storage,
            cipher = cipher,
            encodeBase64 = { java.util.Base64.getEncoder().encodeToString(it) },
            decodeBase64 = { java.util.Base64.getDecoder().decode(it) },
        )
        val creds = PairedPcCredentials(
            deviceId = "android-123",
            deviceKey = "super-secret-device-key",
            serverName = "Home-PC",
            ip = "192.168.1.40",
            port = 8443,
            certFingerprint = "SHA256:AA:BB",
        )

        store.save(creds)
        val persistedRaw = storage.entries.values.joinToString("\n")
        assertFalse(persistedRaw.contains("super-secret-device-key"))
        assertEquals(creds, store.load())

        val updated = store.updateEndpoint("192.168.1.99", 8443)
        assertEquals("192.168.1.99", updated?.ip)
        assertEquals("192.168.1.99", store.load()?.ip)

        store.clear()
        assertNull(store.load())
        org.junit.Assert.assertTrue(cipher.keyDeleted)
    }
}
