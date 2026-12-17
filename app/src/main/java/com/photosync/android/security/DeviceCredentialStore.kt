package com.photosync.android.security

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.security.KeyStore
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

@Serializable
data class PairedPcCredentials(
    val deviceId: String,
    val deviceKey: String,
    val serverName: String,
    val ip: String,
    val port: Int,
    val certFingerprint: String,
)

data class EncryptedPayload(
    val iv: ByteArray,
    val ciphertext: ByteArray,
)

interface CredentialCipher {
    fun encrypt(plaintext: ByteArray): EncryptedPayload
    fun decrypt(payload: EncryptedPayload): ByteArray
    fun deleteKey() = Unit
}

interface KeyValueStorage {
    fun getString(key: String): String?
    fun putString(key: String, value: String)
    fun remove(key: String)
}

/**
 * SharedPreferences-backed [KeyValueStorage].
 */
class SharedPreferencesStorage(
    private val prefs: SharedPreferences,
) : KeyValueStorage {
    override fun getString(key: String): String? = prefs.getString(key, null)

    override fun putString(key: String, value: String) {
        prefs.edit().putString(key, value).apply()
    }

    override fun remove(key: String) {
        prefs.edit().remove(key).apply()
    }
}

/**
 * AES-256-GCM cipher backed by Android Keystore.
 */
class AndroidKeystoreCipher(
    private val keyAlias: String = DEFAULT_KEY_ALIAS,
) : CredentialCipher {

    override fun encrypt(plaintext: ByteArray): EncryptedPayload {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val ciphertext = cipher.doFinal(plaintext)
        return EncryptedPayload(iv = cipher.iv, ciphertext = ciphertext)
    }

    override fun decrypt(payload: EncryptedPayload): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        val spec = GCMParameterSpec(GCM_TAG_LENGTH_BITS, payload.iv)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), spec)
        return cipher.doFinal(payload.ciphertext)
    }

    override fun deleteKey() {
        runCatching {
            val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            if (keyStore.containsAlias(keyAlias)) {
                keyStore.deleteEntry(keyAlias)
            }
        }
    }

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = (keyStore.getEntry(keyAlias, null) as? KeyStore.SecretKeyEntry)?.secretKey
        if (existing != null) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            keyAlias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val DEFAULT_KEY_ALIAS = "photosync_device_key_aes_gcm"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_TAG_LENGTH_BITS = 128
    }
}

/**
 * Encrypts and persists the paired PC's device key and connection metadata.
 */
class DeviceCredentialStore(
    private val storage: KeyValueStorage,
    private val cipher: CredentialCipher,
    private val encodeBase64: (ByteArray) -> String = { Base64.encodeToString(it, Base64.NO_WRAP) },
    private val decodeBase64: (String) -> ByteArray = { Base64.decode(it, Base64.NO_WRAP) },
) {
    private val json = Json { ignoreUnknownKeys = true }

    @Serializable
    private data class StoredBlob(
        val ivBase64: String,
        val ciphertextBase64: String,
    )

    fun getOrCreateDeviceId(): String {
        val existing = storage.getString(KEY_DEVICE_ID)
        if (!existing.isNullOrBlank()) return existing
        val created = "android-${UUID.randomUUID()}"
        storage.putString(KEY_DEVICE_ID, created)
        return created
    }

    fun save(credentials: PairedPcCredentials) {
        val rawJson = json.encodeToString(credentials).toByteArray(Charsets.UTF_8)
        val encrypted = cipher.encrypt(rawJson)
        val blob = StoredBlob(
            ivBase64 = encodeBase64(encrypted.iv),
            ciphertextBase64 = encodeBase64(encrypted.ciphertext),
        )
        storage.putString(KEY_CREDENTIALS_BLOB, json.encodeToString(blob))
    }

    fun load(): PairedPcCredentials? = runCatching {
        val rawBlob = storage.getString(KEY_CREDENTIALS_BLOB) ?: return null
        val blob = json.decodeFromString<StoredBlob>(rawBlob)
        val decrypted = cipher.decrypt(
            EncryptedPayload(
                iv = decodeBase64(blob.ivBase64),
                ciphertext = decodeBase64(blob.ciphertextBase64),
            ),
        )
        json.decodeFromString<PairedPcCredentials>(decrypted.toString(Charsets.UTF_8))
    }.getOrNull()

    fun updateEndpoint(ip: String, port: Int): PairedPcCredentials? {
        val current = load() ?: return null
        if (current.ip == ip && current.port == port) return current
        val updated = current.copy(ip = ip, port = port)
        save(updated)
        return updated
    }

    fun clear() {
        storage.remove(KEY_CREDENTIALS_BLOB)
        cipher.deleteKey()
    }

    companion object {
        private const val PREFS_NAME = "photosync_secure_credentials"
        private const val KEY_DEVICE_ID = "device_id"
        private const val KEY_CREDENTIALS_BLOB = "credentials_blob"

        fun create(context: Context): DeviceCredentialStore {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            return DeviceCredentialStore(
                storage = SharedPreferencesStorage(prefs),
                cipher = AndroidKeystoreCipher(),
            )
        }
    }
}
