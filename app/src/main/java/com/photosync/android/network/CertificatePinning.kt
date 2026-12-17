package com.photosync.android.network

import com.photosync.shared.hashing.Sha256Hasher
import java.security.MessageDigest
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import javax.net.ssl.X509TrustManager

/**
 * Thrown when the PC server presents a certificate whose SHA-256 fingerprint
 * does not match the pinned fingerprint obtained during pairing.
 */
class CertificateMismatchException(
    expectedHex: String,
    actualHex: String,
) : CertificateException(
    "PC certificate fingerprint mismatch (expected=$expectedHex, actual=$actualHex)",
)

/**
 * Normalizes and compares X.509 certificate SHA-256 fingerprints.
 */
object CertificateFingerprint {
    fun normalize(fingerprint: String): String {
        val cleaned = fingerprint
            .trim()
            .removePrefix("SHA256:")
            .removePrefix("sha256:")
            .replace(":", "")
            .replace(" ", "")
            .lowercase()
        require(cleaned.length == 64 && cleaned.all { it in '0'..'9' || it in 'a'..'f' }) {
            "Invalid SHA-256 certificate fingerprint"
        }
        return cleaned
    }

    fun ofCertificate(certificate: X509Certificate): String =
        Sha256Hasher.hashBytes(certificate.encoded)

    fun matches(expectedNormalizedHex: String, actualNormalizedHex: String): Boolean =
        MessageDigest.isEqual(
            expectedNormalizedHex.toByteArray(Charsets.US_ASCII),
            actualNormalizedHex.toByteArray(Charsets.US_ASCII),
        )
}

/**
 * Trust manager that enforces exact SHA-256 leaf certificate pinning for the paired PC.
 */
class PinnedX509TrustManager(
    expectedFingerprint: String,
) : X509TrustManager {

    private val expectedNormalizedHex = CertificateFingerprint.normalize(expectedFingerprint)

    override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) {
        throw CertificateException("Client certificates are not supported")
    }

    override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {
        val leaf = chain?.firstOrNull()
            ?: throw CertificateException("Server presented an empty certificate chain")
        val actualHex = CertificateFingerprint.ofCertificate(leaf)
        if (!CertificateFingerprint.matches(expectedNormalizedHex, actualHex)) {
            throw CertificateMismatchException(expectedNormalizedHex, actualHex)
        }
    }

    override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
}
