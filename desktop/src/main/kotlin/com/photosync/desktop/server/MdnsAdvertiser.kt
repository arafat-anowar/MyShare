package com.photosync.desktop.server

import com.photosync.desktop.DesktopAppConfig
import com.photosync.shared.protocol.ProtocolConstants
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface
import javax.jmdns.JmDNS
import javax.jmdns.ServiceInfo

/**
 * Advertises the PhotoSync PC server over mDNS (`_photosync._tcp.local.`)
 * so paired Android clients can rediscover the PC if its LAN IP changes.
 */
class MdnsAdvertiser : AutoCloseable {

    private var jmdns: JmDNS? = null
    private var registeredInfo: ServiceInfo? = null

    @Synchronized
    fun start(
        port: Int,
        serviceName: String,
        bindAddress: InetAddress? = findPreferredLanInetAddress(),
    ) {
        if (jmdns != null) return
        val address = bindAddress ?: InetAddress.getLocalHost()
        val instance = JmDNS.create(address, serviceName)
        val info = buildServiceInfo(serviceName = serviceName, port = port)
        instance.registerService(info)
        jmdns = instance
        registeredInfo = info
    }

    val isAdvertising: Boolean
        get() = jmdns != null && registeredInfo != null

    @Synchronized
    override fun close() {
        runCatching { jmdns?.unregisterAllServices() }
        runCatching { jmdns?.close() }
        registeredInfo = null
        jmdns = null
    }

    companion object {
        fun jmdnsServiceType(): String =
            ProtocolConstants.MDNS_SERVICE_TYPE.trimEnd('.') + ".local."

        fun buildServiceInfo(serviceName: String, port: Int): ServiceInfo =
            ServiceInfo.create(
                jmdnsServiceType(),
                serviceName,
                port,
                0,
                0,
                mapOf(
                    "protocol" to ProtocolConstants.PROTOCOL_VERSION.toString(),
                    "version" to DesktopAppConfig.APP_VERSION,
                ),
            )

        fun findPreferredLanInetAddress(): InetAddress? {
            val candidates = runCatching {
                NetworkInterface.getNetworkInterfaces()
                    .toList()
                    .filter { iface ->
                        iface.isUp &&
                            !iface.isLoopback &&
                            !iface.isVirtual &&
                            !iface.displayName.contains("Loopback", ignoreCase = true) &&
                            !iface.displayName.contains("vEthernet", ignoreCase = true) &&
                            !iface.displayName.contains("WSL", ignoreCase = true)
                    }
                    .flatMap { it.inetAddresses.toList() }
                    .filterIsInstance<Inet4Address>()
                    .filter { !it.isLoopbackAddress && !it.isLinkLocalAddress }
            }.getOrDefault(emptyList())

            return candidates.firstOrNull {
                val ip = it.hostAddress ?: ""
                ip.startsWith("192.168.") || ip.startsWith("10.")
            } ?: candidates.firstOrNull()
        }
    }
}
