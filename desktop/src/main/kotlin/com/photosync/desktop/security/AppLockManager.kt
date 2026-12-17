package com.photosync.desktop.security

import com.photosync.desktop.ui.theme.AppDataPaths
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import java.util.Properties
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

data class AppLockState(
    val isConfigured: Boolean = false,
    val lockOnMinimize: Boolean = true,
    val isAppLocked: Boolean = false,
    val isPrivateAlbumUnlocked: Boolean = false,
    val failedAttempts: Int = 0,
    val lockoutUntilMillis: Long? = null,
)

sealed interface PinSetupResult {
    data object Success : PinSetupResult
    data class Error(val message: String) : PinSetupResult
}

sealed interface UnlockResult {
    data object Unlocked : UnlockResult
    data class InvalidPin(val remainingBeforeCooldown: Int) : UnlockResult
    data class LockedOut(val secondsRemaining: Long) : UnlockResult
}

/**
 * Manages the desktop app lock and gated Private album passcode using salted PBKDF2-HMAC-SHA256.
 */
class AppLockManager(
    private val configFile: Path = AppDataPaths.appDataDir().resolve("security").resolve("app-lock.properties"),
) {
    private val lock = Any()
    private val random = SecureRandom()
    private var storedSaltBytes: ByteArray? = null
    private var storedHashBytes: ByteArray? = null

    private val _state = MutableStateFlow(loadInitialState())
    val state: StateFlow<AppLockState> = _state.asStateFlow()

    fun setPin(
        newPin: String,
        currentPin: String? = null,
    ): PinSetupResult = synchronized(lock) {
        val trimmed = newPin.trim()
        if (trimmed.length < MIN_PIN_LENGTH) {
            return PinSetupResult.Error("PIN/passcode must be at least $MIN_PIN_LENGTH characters.")
        }
        val existingHash = storedHashBytes
        val existingSalt = storedSaltBytes
        if (existingHash != null && existingSalt != null) {
            if (currentPin == null || !verifyPinBytes(currentPin.trim(), existingSalt, existingHash)) {
                return PinSetupResult.Error("Current PIN is incorrect.")
            }
        }
        val newSalt = ByteArray(16).also { random.nextBytes(it) }
        val newHash = pbkdf2(trimmed, newSalt)
        storedSaltBytes = newSalt
        storedHashBytes = newHash
        val lockOnMinimize = _state.value.lockOnMinimize
        persist(newSalt, newHash, lockOnMinimize)
        _state.value = AppLockState(
            isConfigured = true,
            lockOnMinimize = lockOnMinimize,
            isAppLocked = false,
            isPrivateAlbumUnlocked = true,
            failedAttempts = 0,
            lockoutUntilMillis = null,
        )
        PinSetupResult.Success
    }

    fun disablePin(currentPin: String): Boolean = synchronized(lock) {
        val salt = storedSaltBytes ?: return true
        val hash = storedHashBytes ?: return true
        if (!verifyPinBytes(currentPin.trim(), salt, hash)) return false
        storedSaltBytes = null
        storedHashBytes = null
        runCatching { Files.deleteIfExists(configFile) }
        _state.value = AppLockState(
            isConfigured = false,
            lockOnMinimize = _state.value.lockOnMinimize,
            isAppLocked = false,
            isPrivateAlbumUnlocked = false,
        )
        true
    }

    fun setLockOnMinimize(enabled: Boolean) {
        synchronized(lock) {
            val next = _state.value.copy(lockOnMinimize = enabled)
            _state.value = next
            val salt = storedSaltBytes
            val hash = storedHashBytes
            if (salt != null && hash != null) {
                persist(salt, hash, enabled)
            }
        }
    }

    fun unlockApp(
        pin: String,
        nowMillis: Long = System.currentTimeMillis(),
    ): UnlockResult = synchronized(lock) {
        verifyAndUnlock(pin = pin, unlockPrivateOnly = false, nowMillis = nowMillis)
    }

    fun unlockPrivateAlbum(
        pin: String,
        nowMillis: Long = System.currentTimeMillis(),
    ): UnlockResult = synchronized(lock) {
        verifyAndUnlock(pin = pin, unlockPrivateOnly = true, nowMillis = nowMillis)
    }

    fun lockNow() {
        synchronized(lock) {
            if (_state.value.isConfigured) {
                _state.value = _state.value.copy(
                    isAppLocked = true,
                    isPrivateAlbumUnlocked = false,
                )
            }
        }
    }

    fun lockPrivateAlbum() {
        synchronized(lock) {
            _state.value = _state.value.copy(isPrivateAlbumUnlocked = false)
        }
    }

    fun onWindowMinimizedOrHidden() {
        synchronized(lock) {
            val current = _state.value
            if (current.isConfigured && current.lockOnMinimize) {
                _state.value = current.copy(
                    isAppLocked = true,
                    isPrivateAlbumUnlocked = false,
                )
            }
        }
    }

    private fun verifyAndUnlock(
        pin: String,
        unlockPrivateOnly: Boolean,
        nowMillis: Long,
    ): UnlockResult {
        val current = _state.value
        if (!current.isConfigured) {
            _state.value = current.copy(
                isAppLocked = false,
                isPrivateAlbumUnlocked = true,
            )
            return UnlockResult.Unlocked
        }
        val until = current.lockoutUntilMillis
        if (until != null && nowMillis < until) {
            val remainingSec = ((until - nowMillis) / 1000L).coerceAtLeast(1L)
            return UnlockResult.LockedOut(remainingSec)
        }
        val salt = storedSaltBytes
        val hash = storedHashBytes
        if (salt == null || hash == null) {
            return UnlockResult.Unlocked
        }
        return if (verifyPinBytes(pin.trim(), salt, hash)) {
            _state.value = current.copy(
                isAppLocked = if (unlockPrivateOnly) current.isAppLocked else false,
                isPrivateAlbumUnlocked = true,
                failedAttempts = 0,
                lockoutUntilMillis = null,
            )
            UnlockResult.Unlocked
        } else {
            val nextAttempts = current.failedAttempts + 1
            val nextLockout = if (nextAttempts >= MAX_ATTEMPTS_BEFORE_COOLDOWN) {
                nowMillis + COOLDOWN_MILLIS
            } else {
                null
            }
            _state.value = current.copy(
                failedAttempts = if (nextLockout != null) 0 else nextAttempts,
                lockoutUntilMillis = nextLockout,
            )
            if (nextLockout != null) {
                UnlockResult.LockedOut(COOLDOWN_MILLIS / 1000L)
            } else {
                UnlockResult.InvalidPin(MAX_ATTEMPTS_BEFORE_COOLDOWN - nextAttempts)
            }
        }
    }

    private fun loadInitialState(): AppLockState {
        if (!Files.exists(configFile)) return AppLockState()
        return runCatching {
            val props = Properties()
            Files.newInputStream(configFile).use { props.load(it) }
            val saltB64 = props.getProperty(KEY_SALT).orEmpty()
            val hashB64 = props.getProperty(KEY_HASH).orEmpty()
            if (saltB64.isBlank() || hashB64.isBlank()) return AppLockState()
            val decoder = Base64.getDecoder()
            storedSaltBytes = decoder.decode(saltB64)
            storedHashBytes = decoder.decode(hashB64)
            val lockOnMinimize = props.getProperty(KEY_LOCK_ON_MINIMIZE)?.toBooleanStrictOrNull() ?: true
            AppLockState(
                isConfigured = true,
                lockOnMinimize = lockOnMinimize,
                isAppLocked = true,
                isPrivateAlbumUnlocked = false,
            )
        }.getOrDefault(AppLockState())
    }

    private fun persist(salt: ByteArray, hash: ByteArray, lockOnMinimize: Boolean) {
        configFile.parent?.let { Files.createDirectories(it) }
        val encoder = Base64.getEncoder()
        val props = Properties()
        props.setProperty(KEY_SALT, encoder.encodeToString(salt))
        props.setProperty(KEY_HASH, encoder.encodeToString(hash))
        props.setProperty(KEY_LOCK_ON_MINIMIZE, lockOnMinimize.toString())
        Files.newOutputStream(configFile).use { out ->
            props.store(out, "PhotoSync App Lock")
        }
    }

    private fun verifyPinBytes(pin: String, salt: ByteArray, expectedHash: ByteArray): Boolean {
        val candidate = pbkdf2(pin, salt)
        return MessageDigest.isEqual(candidate, expectedHash)
    }

    private fun pbkdf2(pin: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(pin.toCharArray(), salt, PBKDF2_ITERATIONS, HASH_BITS)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    companion object {
        const val MIN_PIN_LENGTH = 4
        const val MAX_ATTEMPTS_BEFORE_COOLDOWN = 5
        const val COOLDOWN_MILLIS = 15_000L
        private const val PBKDF2_ITERATIONS = 100_000
        private const val HASH_BITS = 256
        private const val KEY_SALT = "pin_salt_b64"
        private const val KEY_HASH = "pin_hash_b64"
        private const val KEY_LOCK_ON_MINIMIZE = "lock_on_minimize"
    }
}
