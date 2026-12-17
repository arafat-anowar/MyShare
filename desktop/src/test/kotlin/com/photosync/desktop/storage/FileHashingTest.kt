package com.photosync.desktop.storage

import com.photosync.shared.hashing.Sha256Hasher
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.nio.file.Files
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FileHashingTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `hashes multi-megabyte file consistently with shared Sha256Hasher`() {
        val file = tempFolder.newFile("large-upload.bin").toPath()
        // 4.5 MB payload spanning multiple 64 KB buffers and exceeding 4 MB chunk size
        val payload = ByteArray(4 * 1024 * 1024 + 512 * 1024) { idx -> (idx * 31 % 256).toByte() }
        Files.write(file, payload)

        val expected = Sha256Hasher.hashBytes(payload)
        assertEquals(expected, FileHashing.sha256(file))
        assertTrue(FileHashing.verifyFile(file, expected.uppercase()))
        assertFalse(FileHashing.verifyFile(file, "f".repeat(64)))
    }

    @Test
    fun `normalizeHex rejects malformed hashes`() {
        assertNull(FileHashing.normalizeHex(null))
        assertNull(FileHashing.normalizeHex(""))
        assertNull(FileHashing.normalizeHex("abcd"))
        assertNull(FileHashing.normalizeHex("z".repeat(64)))

        val valid = "A".repeat(64)
        assertEquals("a".repeat(64), FileHashing.normalizeHex(valid))
    }
}
