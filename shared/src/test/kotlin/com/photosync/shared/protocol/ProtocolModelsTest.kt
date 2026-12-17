package com.photosync.shared.protocol

import kotlinx.serialization.json.Json
import org.junit.Test
import kotlin.test.assertEquals

class ProtocolModelsTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `pairing QR payload round-trips through JSON`() {
        val original = PairingQrPayload(
            ip = "192.168.1.42",
            port = 8443,
            certFingerprint = "SHA256:AB:CD:EF",
            pairingToken = "token-123",
        )
        val encoded = json.encodeToString(original)
        val decoded = json.decodeFromString<PairingQrPayload>(encoded)
        assertEquals(original, decoded)
    }

    @Test
    fun `endpoint builders format dynamic path segments`() {
        assertEquals("/upload/up-1/chunk", ApiEndpoints.uploadChunk("up-1"))
        assertEquals("/upload/up-1/complete", ApiEndpoints.uploadComplete("up-1"))
        assertEquals("/media/m-99/thumb", ApiEndpoints.mediaThumb("m-99"))
    }
}
