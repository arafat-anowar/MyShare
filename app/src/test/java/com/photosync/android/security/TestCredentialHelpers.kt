package com.photosync.android.security

import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class InMemoryStorage : KeyValueStorage {
    val entries = mutableMapOf<String, String>()
    override fun getString(key: String): String? = entries[key]
    override fun putString(key: String, value: String) {
        entries[key] = value
    }
    override fun remove(key: String) {
        entries.remove(key)
    }
}

class JvmAesGcmCipher : CredentialCipher {
    private val key: SecretKey = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
    private val random = SecureRandom()
    var keyDeleted: Boolean = false
        private set

    override fun encrypt(plaintext: ByteArray): EncryptedPayload {
        keyDeleted = false
        val iv = ByteArray(12).also(random::nextBytes)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, iv))
        return EncryptedPayload(iv = iv, ciphertext = cipher.doFinal(plaintext))
    }

    override fun decrypt(payload: EncryptedPayload): ByteArray {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, payload.iv))
        return cipher.doFinal(payload.ciphertext)
    }

    override fun deleteKey() {
        keyDeleted = true
    }
}

fun createTestCredentialStore(storage: InMemoryStorage = InMemoryStorage()): DeviceCredentialStore =
    DeviceCredentialStore(
        storage = storage,
        cipher = JvmAesGcmCipher(),
        encodeBase64 = { Base64.getEncoder().encodeToString(it) },
        decodeBase64 = { Base64.getDecoder().decode(it) },
    )
