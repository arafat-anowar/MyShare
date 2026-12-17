package com.photosync.desktop.storage

import com.photosync.shared.hashing.Sha256Hasher
import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest

/**
 * Desktop file-system SHA-256 helpers built on top of the shared [Sha256Hasher].
 */
object FileHashing {

    fun sha256(path: Path): String {
        require(Files.isRegularFile(path)) { "Cannot hash non-regular file: $path" }
        return Files.newInputStream(path).use { input ->
            Sha256Hasher.hashStream(input)
        }
    }

    fun sha256(bytes: ByteArray): String = Sha256Hasher.hashBytes(bytes)

    fun verifyFile(path: Path, expectedHex: String): Boolean {
        val normalized = normalizeHex(expectedHex) ?: return false
        if (!Files.isRegularFile(path)) return false
        val actual = sha256(path)
        return MessageDigest.isEqual(
            actual.toByteArray(Charsets.US_ASCII),
            normalized.toByteArray(Charsets.US_ASCII),
        )
    }

    fun normalizeHex(hex: String?): String? {
        if (hex.isNullOrBlank()) return null
        val cleaned = hex.trim().lowercase()
        if (cleaned.length != 64 || !cleaned.all { it in '0'..'9' || it in 'a'..'f' }) {
            return null
        }
        return cleaned
    }
}
