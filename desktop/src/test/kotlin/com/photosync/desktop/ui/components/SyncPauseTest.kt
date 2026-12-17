package com.photosync.desktop.ui.components

import com.photosync.desktop.model.PairedDevice
import com.photosync.desktop.model.PairedDeviceStore
import com.photosync.desktop.server.PhotoSyncServer
import com.photosync.desktop.server.PinnedTestClient
import com.photosync.desktop.server.TlsCertificateManager
import com.photosync.shared.protocol.ApiEndpoints
import com.photosync.shared.protocol.FilesCheckRequest
import com.photosync.shared.protocol.ProtocolConstants
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import kotlin.test.assertEquals

class SyncPauseTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `pausing sync returns 503 on upload endpoints while keeping ping reachable`() = runTest {
        val root = tempFolder.newFolder("pause").toPath()
        val certManager = TlsCertificateManager(root.resolve("tls"))
        val deviceStore = PairedDeviceStore(root.resolve("devices.json"))
        deviceStore.upsert(PairedDevice("dev-1", "Pixel 9", "dk_pause_1", 1000L))

        val server = PhotoSyncServer(
            host = "127.0.0.1",
            requestedPort = 0,
            serverName = "Test-PC",
            tlsCertificateManager = certManager,
            deviceStore = deviceStore,
        )
        val port = server.start()
        try {
            server.setSyncPaused(true)
            PinnedTestClient.create(server.tlsMaterial.certFingerprintFormatted).use { client ->
                val pingRes = client.get("https://127.0.0.1:$port${ApiEndpoints.PING}") {
                    header(ProtocolConstants.HEADER_DEVICE_KEY, "dk_pause_1")
                }
                assertEquals(HttpStatusCode.OK, pingRes.status)

                val pausedCheck = client.post("https://127.0.0.1:$port${ApiEndpoints.FILES_CHECK}") {
                    header(ProtocolConstants.HEADER_DEVICE_KEY, "dk_pause_1")
                    contentType(ContentType.Application.Json)
                    setBody(FilesCheckRequest(hashes = listOf("a".repeat(64))))
                }
                assertEquals(HttpStatusCode.ServiceUnavailable, pausedCheck.status)

                server.setSyncPaused(false)
                val activeCheck = client.post("https://127.0.0.1:$port${ApiEndpoints.FILES_CHECK}") {
                    header(ProtocolConstants.HEADER_DEVICE_KEY, "dk_pause_1")
                    contentType(ContentType.Application.Json)
                    setBody(FilesCheckRequest(hashes = listOf("a".repeat(64))))
                }
                assertEquals(HttpStatusCode.OK, activeCheck.status)
            }
        } finally {
            server.close()
        }
    }

    @Test
    fun `tray controller renders icon and formats pause label`() {
        val icon = SystemTrayController.createTrayImage(32)
        assertEquals(32, icon.width)
        assertEquals(32, icon.height)
        assertEquals("Pause sync", SystemTrayController.pauseLabel(false))
        assertEquals("Resume sync", SystemTrayController.pauseLabel(true))
    }
}
