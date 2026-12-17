package com.photosync.android.pairing

import com.photosync.android.network.DiscoveredPcEndpoint
import com.photosync.android.network.MdnsDiscoveryManager
import com.photosync.android.security.createTestCredentialStore
import com.photosync.shared.mock.MockPhotoSyncServer
import com.photosync.shared.protocol.PairingQrParser
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Integration tests covering Commit 38 (`test: pairing`) against [MockPhotoSyncServer].
 */
class PairingIntegrationTest {

    @Test
    fun `qr payload pairs over pinned TLS persists credentials and survives repo reload`() = runTest {
        MockPhotoSyncServer(serverName = "LivingRoom-PC").use { server ->
            val port = server.start()
            val payload = server.issuePairingPayload(advertiseIp = "127.0.0.1")
            val rawQr = Json.encodeToString(payload)
            val parsed = PairingQrParser.parse(rawQr).getOrThrow()
            assertEquals(port, parsed.port)

            val store = createTestCredentialStore()
            val repo = PairingRepository(store, deviceNameProvider = { "Galaxy-S" })

            val paired = repo.pairWithQr(parsed).getOrThrow()
            assertEquals("LivingRoom-PC", paired.serverName)
            assertEquals("127.0.0.1", paired.ip)
            assertEquals(port, paired.port)
            assertEquals(payload.certFingerprint, paired.certFingerprint)

            // Reload into a brand new repository backed by the same credential store.
            val reloaded = PairingRepository(store)
            assertNotNull(reloaded.credentials.value)
            assertTrue(reloaded.pingOrRediscover())
        }
    }

    @Test
    fun `rejects pairing when certificate fingerprint mismatches`() = runTest {
        MockPhotoSyncServer(serverName = "Trusted-PC").use { server ->
            server.start()
            val validPayload = server.issuePairingPayload(advertiseIp = "127.0.0.1")
            val spoofedPayload = validPayload.copy(
                certFingerprint = "SHA256:" + List(32) { "AA" }.joinToString(":"),
            )
            val store = createTestCredentialStore()
            val repo = PairingRepository(store)

            val result = repo.pairWithQr(spoofedPayload)
            assertTrue(result.isFailure)
            assertNull(repo.credentials.value)
            assertNull(store.load())
        }
    }

    @Test
    fun `rejects expired pairing token`() = runTest {
        var now = 1_000_000L
        MockPhotoSyncServer(
            serverName = "Expiry-PC",
            tokenTtlMillis = 10_000L,
            clockMillis = { now },
        ).use { server ->
            server.start()
            val qr = server.issuePairingPayload(advertiseIp = "127.0.0.1")
            now += 20_000L

            val store = createTestCredentialStore()
            val repo = PairingRepository(store)
            val result = repo.pairWithQr(qr)

            assertTrue(result.isFailure)
            assertNull(store.load())
        }
    }

    @Test
    fun `reconnectManual validates pinned cert and device key before updating endpoint`() = runTest {
        MockPhotoSyncServer(serverName = "Desk-PC").use { server ->
            val actualPort = server.start()
            val qr = server.issuePairingPayload(advertiseIp = "127.0.0.1")
            val store = createTestCredentialStore()
            val repo = PairingRepository(store)
            repo.pairWithQr(qr).getOrThrow()

            // Simulate stale saved IP before user manually enters current host and port.
            repo.updateEndpoint("127.0.0.2", 55555)
            assertFalse(repo.pingOrRediscover())

            // Reconnect against an unrelated server with different cert/key must fail.
            MockPhotoSyncServer(serverName = "Other-PC").use { otherServer ->
                val otherPort = otherServer.start()
                val wrongEndpoint = repo.reconnectManual("127.0.0.1", otherPort.toString())
                assertTrue(wrongEndpoint.isFailure)
                assertEquals("127.0.0.2", repo.credentials.value?.ip)
            }

            // Reconnect to genuine PC succeeds and updates endpoint.
            val restored = repo.reconnectManual("127.0.0.1", actualPort.toString())
            assertTrue(restored.isSuccess)
            assertEquals("127.0.0.1", restored.getOrThrow().ip)
            assertEquals(actualPort, restored.getOrThrow().port)
            assertTrue(repo.pingOrRediscover())
        }
    }

    @Test
    fun `pingOrRediscover updates endpoint via mDNS discovery and clears cleanly on unpair`() = runTest {
        MockPhotoSyncServer(serverName = "Mdns-PC").use { server ->
            val livePort = server.start()
            val qr = server.issuePairingPayload(advertiseIp = "127.0.0.1")
            val store = createTestCredentialStore()
            val mdnsFake = object : MdnsDiscoveryManager() {
                override suspend fun discoverFirst(
                    preferredServiceName: String?,
                    timeoutMillis: Long,
                ): DiscoveredPcEndpoint = DiscoveredPcEndpoint(
                    serviceName = "Mdns-PC",
                    ip = "127.0.0.1",
                    port = livePort,
                )
            }
            val repo = PairingRepository(store, mdnsDiscovery = mdnsFake)
            repo.pairWithQr(qr).getOrThrow()

            // Break saved port so ping falls back to mDNS.
            repo.updateEndpoint("127.0.0.2", 54321)
            assertTrue(repo.pingOrRediscover())
            assertEquals("127.0.0.1", repo.credentials.value?.ip)
            assertEquals(livePort, repo.credentials.value?.port)

            repo.unpair()
            assertNull(repo.credentials.value)
            assertNull(store.load())
            assertFalse(repo.pingOrRediscover())
        }
    }
}
