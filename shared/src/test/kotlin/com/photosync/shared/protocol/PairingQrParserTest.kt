package com.photosync.shared.protocol

import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PairingQrParserTest {
    @Test
    fun `parses valid pairing QR JSON`() {
        val raw = """
            {
              "ip": " 192.168.1.50 ",
              "port": 8443,
              "certFingerprint": "SHA256:AABBCC",
              "pairingToken": "tok-999"
            }
        """.trimIndent()

        val result = PairingQrParser.parse(raw)
        assertTrue(result.isSuccess)
        val payload = result.getOrThrow()
        assertEquals("192.168.1.50", payload.ip)
        assertEquals(8443, payload.port)
        assertEquals("SHA256:AABBCC", payload.certFingerprint)
        assertEquals("tok-999", payload.pairingToken)
    }

    @Test
    fun `rejects invalid port or missing fields`() {
        val badPort = """{"ip":"192.168.1.50","port":0,"certFingerprint":"abc","pairingToken":"t"}"""
        assertTrue(PairingQrParser.parse(badPort).isFailure)

        val missingToken = """{"ip":"192.168.1.50","port":8443,"certFingerprint":"abc","pairingToken":""}"""
        assertTrue(PairingQrParser.parse(missingToken).isFailure)

        assertTrue(PairingQrParser.parse("not-json").isFailure)
    }
}
