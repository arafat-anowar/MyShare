package com.photosync.shared.mock

import kotlinx.serialization.json.Json
import java.net.Inet4Address
import java.net.NetworkInterface

/**
 * CLI entry point to run [MockPhotoSyncServer] on the local network for phone testing.
 */
fun main(args: Array<String>) {
    val port = args.firstOrNull()?.toIntOrNull() ?: 8443
    val lanIp = findLanIpAddress() ?: "127.0.0.1"
    val server = MockPhotoSyncServer(host = "0.0.0.0", requestedPort = port)
    server.start()
    val qrPayload = server.issuePairingPayload(advertiseIp = lanIp)
    val jsonPayload = Json.encodeToString(qrPayload)
    println("PhotoSync Mock Server running on https://$lanIp:${server.actualPort}")
    println("Certificate Fingerprint: ${server.certFingerprintFormatted}")
    println("QR Payload JSON: $jsonPayload")
    println("Press Ctrl+C to stop.")
    Thread.currentThread().join()
}

private fun findLanIpAddress(): String? =
    NetworkInterface.getNetworkInterfaces()?.toList()
        ?.asSequence()
        ?.filter { it.isUp && !it.isLoopback && !it.isVirtual }
        ?.flatMap { it.inetAddresses.toList().asSequence() }
        ?.filterIsInstance<Inet4Address>()
        ?.firstOrNull { !it.isLoopbackAddress }
        ?.hostAddress
