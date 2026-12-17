package com.photosync.android.network

import com.photosync.android.pairing.PairingRepository
import com.photosync.android.security.createTestCredentialStore
import com.photosync.shared.mock.MockPhotoSyncServer
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetAddress

class MdnsDiscoveryTest {

    @Test
    fun `selectPreferredEndpoint prefers non-loopback IPv4 address`() {
        val v6 = InetAddress.getByName("fe80::1")
        val v4 = InetAddress.getByName("192.168.1.77")
        val endpoint = MdnsDiscoveryManager.selectPreferredEndpoint(
            serviceName = "MyPC",
            addresses = listOf(v6, v4),
            port = 8443,
        )
        assertEquals("192.168.1.77", endpoint?.ip)
        assertEquals(8443, endpoint?.port)
        assertNull(MdnsDiscoveryManager.selectPreferredEndpoint("MyPC", listOf(v4), 0))
    }

    @Test
    fun `pingOrRediscover updates stored IP when mDNS finds moved PC`() = runTest {
        MockPhotoSyncServer(serverName = "Moved-PC").use { server ->
            val newPort = server.start()
            val qr = server.issuePairingPayload(advertiseIp = "127.0.0.1")
            val store = createTestCredentialStore()

            // Pair initially, then simulate stale IP/port before mDNS rediscovery.
            val fakeMdns = object : MdnsDiscoveryManager() {
                override suspend fun discoverFirst(
                    preferredServiceName: String?,
                    timeoutMillis: Long,
                ): DiscoveredPcEndpoint = DiscoveredPcEndpoint(
                    serviceName = "Moved-PC",
                    ip = "127.0.0.1",
                    port = newPort,
                )
            }
            val repo = PairingRepository(store, mdnsDiscovery = fakeMdns, deviceNameProvider = { "Test" })
            assertTrue(repo.pairWithQr(qr).isSuccess)
            repo.updateEndpoint("127.0.0.1", 1) // unreachable port

            assertTrue(repo.pingOrRediscover())
            assertEquals(newPort, repo.credentials.value?.port)
        }
    }
}
