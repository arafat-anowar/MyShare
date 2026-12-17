package com.photosync.android.network

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import com.photosync.shared.protocol.ProtocolConstants
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.net.Inet4Address
import java.net.InetAddress
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume

data class DiscoveredPcEndpoint(
    val serviceName: String,
    val ip: String,
    val port: Int,
)

/**
 * Discovers PhotoSync PC instances advertised over mDNS (`_photosync._tcp.`).
 */
open class MdnsDiscoveryManager(
    private val context: Context? = null,
) {
    open suspend fun discoverFirst(
        preferredServiceName: String? = null,
        timeoutMillis: Long = 5_000L,
    ): DiscoveredPcEndpoint? {
        val appContext = context?.applicationContext ?: return null
        if (!LocalNetworkPermission.isGranted(appContext)) return null
        val nsdManager = appContext.getSystemService(Context.NSD_SERVICE) as? NsdManager ?: return null

        return withTimeoutOrNull(timeoutMillis) {
            suspendCancellableCoroutine { continuation ->
                val resolved = AtomicBoolean(false)
                val callbackExecutor = Executors.newSingleThreadExecutor()
                var activeServiceCallback: Any? = null

                lateinit var discoveryListener: NsdManager.DiscoveryListener

                fun finishWith(endpoint: DiscoveredPcEndpoint?) {
                    if (resolved.compareAndSet(false, true)) {
                        runCatching { nsdManager.stopServiceDiscovery(discoveryListener) }
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                            (activeServiceCallback as? NsdManager.ServiceInfoCallback)?.let { cb ->
                                runCatching { nsdManager.unregisterServiceInfoCallback(cb) }
                            }
                        }
                        callbackExecutor.shutdown()
                        if (continuation.isActive) {
                            continuation.resume(endpoint)
                        }
                    }
                }

                fun handleServiceFound(serviceInfo: NsdServiceInfo) {
                    if (resolved.get()) return
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                        val cb = object : NsdManager.ServiceInfoCallback {
                            override fun onServiceInfoCallbackRegistrationFailed(errorCode: Int) = Unit

                            override fun onServiceUpdated(updatedInfo: NsdServiceInfo) {
                                val endpoint = selectPreferredEndpoint(
                                    serviceName = updatedInfo.serviceName,
                                    addresses = updatedInfo.hostAddresses,
                                    port = updatedInfo.port,
                                )
                                if (endpoint != null && matchesPreferred(endpoint.serviceName, preferredServiceName)) {
                                    finishWith(endpoint)
                                }
                            }

                            override fun onServiceLost() = Unit
                            override fun onServiceInfoCallbackUnregistered() = Unit
                        }
                        activeServiceCallback = cb
                        runCatching {
                            nsdManager.registerServiceInfoCallback(serviceInfo, callbackExecutor, cb)
                        }
                    } else {
                        @Suppress("DEPRECATION")
                        nsdManager.resolveService(
                            serviceInfo,
                            object : NsdManager.ResolveListener {
                                override fun onResolveFailed(info: NsdServiceInfo, errorCode: Int) = Unit

                                override fun onServiceResolved(resolvedInfo: NsdServiceInfo) {
                                    @Suppress("DEPRECATION")
                                    val host = resolvedInfo.host
                                    val endpoint = selectPreferredEndpoint(
                                        serviceName = resolvedInfo.serviceName,
                                        addresses = listOfNotNull(host),
                                        port = resolvedInfo.port,
                                    )
                                    if (endpoint != null && matchesPreferred(endpoint.serviceName, preferredServiceName)) {
                                        finishWith(endpoint)
                                    }
                                }
                            },
                        )
                    }
                }

                discoveryListener = object : NsdManager.DiscoveryListener {
                    override fun onDiscoveryStarted(regType: String) = Unit

                    override fun onServiceFound(service: NsdServiceInfo) {
                        if (service.serviceType.contains("_photosync._tcp")) {
                            handleServiceFound(service)
                        }
                    }

                    override fun onServiceLost(service: NsdServiceInfo) = Unit
                    override fun onDiscoveryStopped(serviceType: String) = Unit

                    override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                        finishWith(null)
                    }

                    override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) = Unit
                }

                continuation.invokeOnCancellation {
                    if (resolved.compareAndSet(false, true)) {
                        runCatching { nsdManager.stopServiceDiscovery(discoveryListener) }
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                            (activeServiceCallback as? NsdManager.ServiceInfoCallback)?.let { cb ->
                                runCatching { nsdManager.unregisterServiceInfoCallback(cb) }
                            }
                        }
                        callbackExecutor.shutdown()
                    }
                }

                runCatching {
                    nsdManager.discoverServices(
                        ProtocolConstants.MDNS_SERVICE_TYPE,
                        NsdManager.PROTOCOL_DNS_SD,
                        discoveryListener,
                    )
                }.onFailure {
                    finishWith(null)
                }
            }
        }
    }

    companion object {
        fun matchesPreferred(discoveredName: String, preferredName: String?): Boolean {
            if (preferredName.isNullOrBlank()) return true
            return discoveredName.equals(preferredName, ignoreCase = true) ||
                discoveredName.contains(preferredName, ignoreCase = true)
        }

        fun selectPreferredEndpoint(
            serviceName: String,
            addresses: List<InetAddress>,
            port: Int,
        ): DiscoveredPcEndpoint? {
            if (port !in 1..65535 || addresses.isEmpty()) return null
            val preferred = addresses.firstOrNull { it is Inet4Address && !it.isLoopbackAddress }
                ?: addresses.firstOrNull { !it.isLoopbackAddress }
                ?: addresses.first()
            val ip = preferred.hostAddress ?: return null
            return DiscoveredPcEndpoint(
                serviceName = serviceName,
                ip = ip,
                port = port,
            )
        }
    }
}
