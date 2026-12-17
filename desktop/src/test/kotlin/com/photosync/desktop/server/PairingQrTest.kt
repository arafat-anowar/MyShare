package com.photosync.desktop.server

import com.photosync.desktop.ui.components.QrCodeGenerator
import com.photosync.shared.protocol.PairingQrParser
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PairingQrTest {

    @Test
    fun `issued QR payload parses via shared PairingQrParser and enforces single use`() {
        var now = 1_000_000L
        val manager = PairingManager(tokenTtlMillis = 120_000L, clockMillis = { now })

        val session = manager.issueSession(
            port = 8443,
            certFingerprint = "SHA256:AA:BB:CC",
            ipAddress = "192.168.1.42",
        )

        val parsed = PairingQrParser.parse(session.jsonPayload)
        assertTrue(parsed.isSuccess)
        assertEquals("192.168.1.42", parsed.getOrThrow().ip)
        assertEquals(8443, parsed.getOrThrow().port)
        assertEquals("SHA256:AA:BB:CC", parsed.getOrThrow().certFingerprint)

        // Single-use token succeeds once, then fails
        assertTrue(manager.consumeToken(session.payload.pairingToken))
        assertFalse(manager.consumeToken(session.payload.pairingToken))
    }

    @Test
    fun `expired pairing token is rejected after 2 minutes`() {
        var now = 1_000_000L
        val manager = PairingManager(tokenTtlMillis = 120_000L, clockMillis = { now })

        val session = manager.issueSession(
            port = 8443,
            certFingerprint = "SHA256:AA:BB:CC",
            ipAddress = "192.168.1.42",
        )
        assertFalse(session.isExpired(now))
        assertEquals(120L, session.remainingSeconds(now))

        now += 120_001L
        assertTrue(session.isExpired(now))
        assertFalse(manager.consumeToken(session.payload.pairingToken))
    }

    @Test
    fun `QR generator renders bitmap of requested dimensions`() {
        val bitmap = QrCodeGenerator.toImageBitmap(
            """{"ip":"192.168.1.42","port":8443,"certFingerprint":"SHA256:AA","pairingToken":"tok"}""",
            sizePx = 240,
        )
        assertEquals(240, bitmap.width)
        assertEquals(240, bitmap.height)
    }
}
