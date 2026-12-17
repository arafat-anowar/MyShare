package com.photosync.desktop.server

import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TlsCertificateManagerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `generates self-signed certificate and preserves fingerprint across reloads`() {
        val securityDir = tempFolder.newFolder("security").toPath()
        val manager = TlsCertificateManager(securityDir)

        val first = manager.loadOrCreate()
        assertEquals(64, first.certFingerprintHex.length)
        assertTrue(first.certFingerprintFormatted.startsWith("SHA256:"))

        val reloaded = TlsCertificateManager(securityDir).loadOrCreate()
        assertEquals(first.certFingerprintHex, reloaded.certFingerprintHex)
        assertEquals(first.certFingerprintFormatted, reloaded.certFingerprintFormatted)
    }
}
