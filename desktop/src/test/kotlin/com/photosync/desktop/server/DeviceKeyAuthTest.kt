package com.photosync.desktop.server

import com.photosync.desktop.model.PairedDevice
import com.photosync.desktop.model.PairedDeviceStore
import com.photosync.shared.protocol.ApiEndpoints
import com.photosync.shared.protocol.ProtocolConstants
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import kotlin.test.assertEquals

class DeviceKeyAuthTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `rejects missing, invalid, and unpaired device keys with 401`() = runTest {
        var now = 5_000L
        val certManager = TlsCertificateManager(tempFolder.newFolder("tls").toPath())
        val deviceStore = PairedDeviceStore(tempFolder.newFolder("dev").toPath().resolve("devices.json"))
        deviceStore.upsert(
            PairedDevice(
                deviceId = "dev-1",
                deviceName = "Pixel 9",
                deviceKey = "dk_live_key",
                pairedAtMillis = 1_000L,
            ),
        )

        val server = PhotoSyncServer(
            host = "127.0.0.1",
            requestedPort = 0,
            serverName = "Test-PC",
            tlsCertificateManager = certManager,
            deviceStore = deviceStore,
            clockMillis = { now },
        )
        val port = server.start()
        try {
            PinnedTestClient.create(server.tlsMaterial.certFingerprintFormatted).use { client ->
                val missingKey = client.get("https://127.0.0.1:$port${ApiEndpoints.PING}")
                assertEquals(HttpStatusCode.Unauthorized, missingKey.status)

                val wrongKey = client.get("https://127.0.0.1:$port${ApiEndpoints.PING}") {
                    header(ProtocolConstants.HEADER_DEVICE_KEY, "dk_wrong")
                }
                assertEquals(HttpStatusCode.Unauthorized, wrongKey.status)

                now = 9_999L
                val valid = client.get("https://127.0.0.1:$port${ApiEndpoints.PING}") {
                    header(ProtocolConstants.HEADER_DEVICE_KEY, "dk_live_key")
                }
                assertEquals(HttpStatusCode.OK, valid.status)
                assertEquals(9_999L, deviceStore.listAll().first().lastSeenMillis)

                // Unpair immediately revokes device key access
                deviceStore.remove("dev-1")
                val afterUnpair = client.get("https://127.0.0.1:$port${ApiEndpoints.PING}") {
                    header(ProtocolConstants.HEADER_DEVICE_KEY, "dk_live_key")
                }
                assertEquals(HttpStatusCode.Unauthorized, afterUnpair.status)
            }
        } finally {
            server.close()
        }
    }
}
