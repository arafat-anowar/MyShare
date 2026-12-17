package com.photosync.desktop.server

import com.photosync.desktop.ui.theme.AppDataPaths
import com.photosync.shared.hashing.Sha256Hasher
import io.ktor.network.tls.certificates.buildKeyStore
import java.net.Inet4Address
import java.net.NetworkInterface
import java.nio.file.Files
import java.nio.file.Path
import java.security.KeyStore
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.util.Base64

data class ServerTlsMaterial(
    val keyStore: KeyStore,
    val keyAlias: String,
    val keyPassword: CharArray,
    val certFingerprintHex: String,
    val certFingerprintFormatted: String,
)

/**
 * Generates and persists the PC's self-signed X.509 certificate and private key
 * inside the user's app data folder so paired phones keep trusting the same fingerprint.
 */
class TlsCertificateManager(
    private val securityDir: Path = AppDataPaths.appDataDir().resolve("security"),
) {
    private val keystoreFile: Path = securityDir.resolve("photosync-server.jks")
    private val passwordFile: Path = securityDir.resolve("photosync-server.secret")

    @Synchronized
    fun loadOrCreate(extraDomains: List<String> = emptyList()): ServerTlsMaterial {
        Files.createDirectories(securityDir)
        val password = loadOrCreatePassword()
        val keyStore = if (Files.exists(keystoreFile)) {
            runCatching {
                KeyStore.getInstance(KEYSTORE_TYPE).apply {
                    Files.newInputStream(keystoreFile).use { input ->
                        load(input, password)
                    }
                }
            }.getOrElse {
                createAndPersistKeyStore(password, extraDomains)
            }
        } else {
            createAndPersistKeyStore(password, extraDomains)
        }

        val cert = keyStore.getCertificate(KEY_ALIAS) as? X509Certificate
            ?: error("Keystore missing certificate for alias $KEY_ALIAS")
        val fingerprintHex = Sha256Hasher.hashBytes(cert.encoded)
        val formatted = "SHA256:" + fingerprintHex.uppercase().chunked(2).joinToString(":")

        return ServerTlsMaterial(
            keyStore = keyStore,
            keyAlias = KEY_ALIAS,
            keyPassword = password,
            certFingerprintHex = fingerprintHex,
            certFingerprintFormatted = formatted,
        )
    }

    private fun createAndPersistKeyStore(
        password: CharArray,
        extraDomains: List<String>,
    ): KeyStore {
        val passwordString = String(password)
        val sans = (listOf("localhost", "127.0.0.1") + collectLocalIpv4Addresses() + extraDomains)
            .filter { it.isNotBlank() }
            .distinct()

        val generated = buildKeyStore {
            certificate(KEY_ALIAS) {
                this.password = passwordString
                this.daysValid = CERT_VALIDITY_DAYS
                this.domains = sans
            }
        }
        Files.newOutputStream(keystoreFile).use { out ->
            generated.store(out, password)
        }
        return generated
    }

    private fun loadOrCreatePassword(): CharArray {
        if (Files.exists(passwordFile)) {
            val existing = Files.readString(passwordFile).trim()
            if (existing.isNotEmpty()) return existing.toCharArray()
        }
        val randomBytes = ByteArray(24).also { SecureRandom().nextBytes(it) }
        val generated = Base64.getUrlEncoder().withoutPadding().encodeToString(randomBytes)
        Files.writeString(passwordFile, generated)
        return generated.toCharArray()
    }

    companion object {
        const val KEY_ALIAS = "photosync"
        private const val KEYSTORE_TYPE = "JKS"
        private const val CERT_VALIDITY_DAYS = 3650L

        fun collectLocalIpv4Addresses(): List<String> = runCatching {
            NetworkInterface.getNetworkInterfaces()
                .toList()
                .filter { it.isUp && !it.isLoopback }
                .flatMap { it.inetAddresses.toList() }
                .filterIsInstance<Inet4Address>()
                .filter { !it.isLoopbackAddress && !it.isLinkLocalAddress }
                .mapNotNull { it.hostAddress }
        }.getOrDefault(emptyList())
    }
}
