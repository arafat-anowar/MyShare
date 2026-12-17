package com.photosync.shared.hashing

import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class Sha256HasherTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `hashBytes matches known SHA-256 vector`() {
        val hash = Sha256Hasher.hashBytes("abc".toByteArray(Charsets.UTF_8))
        assertEquals(
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            hash,
        )
    }

    @Test
    fun `hashStream matches hashBytes across multi-buffer input`() {
        val payload = ByteArray(150_000) { index -> (index % 251).toByte() }
        val expected = Sha256Hasher.hashBytes(payload)
        val actual = Sha256Hasher.hashStream(ByteArrayInputStream(payload))
        assertEquals(expected, actual)
    }

    @Test
    fun `hashFile and verifyStream validate file contents`() {
        val file = tempFolder.newFile("sample.bin")
        val content = "PhotoSync integrity check".toByteArray(Charsets.UTF_8)
        file.writeBytes(content)

        val expected = Sha256Hasher.hashBytes(content)
        assertEquals(expected, Sha256Hasher.hashFile(file))
        assertTrue(Sha256Hasher.verifyStream(file.inputStream(), expected.uppercase()))
        assertFalse(Sha256Hasher.verifyStream(file.inputStream(), "0".repeat(64)))
    }
}
