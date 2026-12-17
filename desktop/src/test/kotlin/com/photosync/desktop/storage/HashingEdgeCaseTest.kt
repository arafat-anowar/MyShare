package com.photosync.desktop.storage

import com.photosync.shared.hashing.Sha256Hasher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.nio.file.Files
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class HashingEdgeCaseTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `matches empty vector and detects single-bit corruption across 9 MB stream`() {
        val emptyFile = tempFolder.newFile("empty.bin").toPath()
        assertEquals(
            "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
            FileHashing.sha256(emptyFile),
        )

        val largeSize = 9 * 1024 * 1024 + 137
        val payload = ByteArray(largeSize) { idx -> (idx * 17 % 256).toByte() }
        val largeFile = tempFolder.newFile("large_9mb.bin").toPath()
        Files.write(largeFile, payload)

        val expected = Sha256Hasher.hashBytes(payload)
        assertEquals(expected, FileHashing.sha256(largeFile))
        assertTrue(FileHashing.verifyFile(largeFile, expected))

        // Flip a single bit in the middle of the 9 MB file
        payload[largeSize / 2] = (payload[largeSize / 2].toInt() xor 0x01).toByte()
        Files.write(largeFile, payload)
        assertFalse(FileHashing.verifyFile(largeFile, expected))
    }

    @Test
    fun `hashes non-English filenames and concurrent streams accurately`() = runTest {
        val dir = tempFolder.newFolder("unicode").toPath()
        val files = listOf(
            "ছবি_২০২৬_ঢাকা.jpg" to "Bangla photo payload".toByteArray(Charsets.UTF_8),
            "写真_テスト_2026.png" to "Japanese photo payload".toByteArray(Charsets.UTF_8),
            "фото_отпуск.mp4" to "Cyrillic video payload".toByteArray(Charsets.UTF_8),
        ).map { (name, bytes) ->
            val p = dir.resolve(name)
            Files.write(p, bytes)
            p to Sha256Hasher.hashBytes(bytes)
        }

        val actual = files.map { (path, _) ->
            async(Dispatchers.IO) { FileHashing.sha256(path) }
        }.awaitAll()

        assertEquals(files.map { it.second }, actual)
    }
}
