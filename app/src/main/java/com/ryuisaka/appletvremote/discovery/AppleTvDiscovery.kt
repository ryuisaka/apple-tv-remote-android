package com.ryuisaka.appletvremote.discovery

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import com.ryuisaka.appletvremote.protocol.DiscoveredAppleTv
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import java.net.Inet4Address
import java.util.concurrent.ConcurrentHashMap

/**
 * Discovers Apple TVs advertising _companion-link._tcp on the local Wi-Fi network.
 * Acquires WifiManager.MulticastLock so Android devices receive mDNS multicast replies reliably.
 */
class AppleTvDiscovery(private val context: Context) {

    companion object {
        private const val SERVICE_TYPE = "_companion-link._tcp."
    }

    fun discoverDevices(): Flow<List<DiscoveredAppleTv>> = callbackFlow {
        val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        val multicastLock = wifiManager?.createMulticastLock("AppleTvRemoteMdnsLock")?.apply {
            setReferenceCounted(true)
            runCatching { acquire() }
        }

        val nsdManager = context.getSystemService(Context.NSD_SERVICE) as NsdManager
        val foundMap = ConcurrentHashMap<String, DiscoveredAppleTv>()

        fun emitCurrent() {
            trySend(foundMap.values.sortedBy { it.name.lowercase() })
        }

        val discoveryListener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(regType: String) {}

            override fun onServiceFound(service: NsdServiceInfo) {
                @Suppress("DEPRECATION")
                nsdManager.resolveService(service, object : NsdManager.ResolveListener {
                    override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {}

                    override fun onServiceResolved(resolved: NsdServiceInfo) {
                        @Suppress("DEPRECATION")
                        val inetAddress = resolved.host ?: return
                        val hostStr = inetAddress.hostAddress ?: return
                        val cleanHost = if (hostStr.contains('%')) hostStr.substringBefore('%') else hostStr
                        val port = resolved.port
                        if (port <= 0) return

                        val attrs = resolved.attributes
                        val model = attrs["rpMd"]?.let { String(it, Charsets.UTF_8) }
                        // Filter out non-AppleTV Macs/iPhones if rpMd clearly says MacBook/iPhone, unless unknown
                        if (model != null && (model.startsWith("Mac") || model.startsWith("iPhone") || model.startsWith("iPad"))) {
                            return
                        }

                        val rpId = attrs["rpBA"]?.let { String(it, Charsets.UTF_8) }
                            ?: attrs["rpMac"]?.let { String(it, Charsets.UTF_8) }
                            ?: resolved.serviceName

                        val device = DiscoveredAppleTv(
                            id = rpId,
                            name = resolved.serviceName,
                            host = cleanHost,
                            port = port,
                            model = model
                        )

                        // Prefer IPv4 address if duplicate entries arrive for IPv4 & IPv6
                        val existing = foundMap[rpId]
                        if (existing == null || inetAddress is Inet4Address) {
                            foundMap[rpId] = device
                            emitCurrent()
                        }
                    }
                })
            }

            override fun onServiceLost(service: NsdServiceInfo) {
                foundMap.entries.removeIf { it.value.name == service.serviceName }
                emitCurrent()
            }

            override fun onDiscoveryStopped(serviceType: String) {}

            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                runCatching { nsdManager.stopServiceDiscovery(this) }
            }

            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {
                runCatching { nsdManager.stopServiceDiscovery(this) }
            }
        }

        runCatching {
            nsdManager.discoverServices(SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, discoveryListener)
        }

        awaitClose {
            runCatching { nsdManager.stopServiceDiscovery(discoveryListener) }
            runCatching {
                if (multicastLock?.isHeld == true) multicastLock.release()
            }
        }
    }
}
