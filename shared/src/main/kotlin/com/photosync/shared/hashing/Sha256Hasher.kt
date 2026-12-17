package com.photosync.shared.hashing

import java.io.File
import java.io.InputStream
import java.security.MessageDigest

/**
 * SHA-256 hashing helper for media integrity verification and deduplication.
 */
object Sha256Hasher {
    private const val ALGORITHM = "SHA-256"
    private const val BUFFER_SIZE = 64 * 1024

    /**
     * Computes the lowercase hexadecimal SHA-256 digest of [bytes].
     */
    fun hashBytes(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance(ALGORITHM).digest(bytes)
        return digest.toHexString()
    }

    /**
     * Streams [input] in chunks and returns its lowercase hexadecimal SHA-256 digest.
     * Does not close [input].
     */
    fun hashStream(input: InputStream): String {
        val digest = MessageDigest.getInstance(ALGORITHM)
        val buffer = ByteArray(BUFFER_SIZE)
        while (true) {
            val read = input.read(buffer)
            if (read <= 0) break
            digest.update(buffer, 0, read)
        }
        return digest.digest().toHexString()
    }

    /**
     * Computes the lowercase hexadecimal SHA-256 digest of [file].
     */
    fun hashFile(file: File): String =
        file.inputStream().use { stream -> hashStream(stream) }

    /**
     * Returns true when [input] matches [expectedHex] (case-insensitive).
     */
    fun verifyStream(input: InputStream, expectedHex: String): Boolean =
        hashStream(input).equals(expectedHex, ignoreCase = true)

    private fun ByteArray.toHexString(): String =
        joinToString(separator = "") { byte -> "%02x".format(byte) }
}
