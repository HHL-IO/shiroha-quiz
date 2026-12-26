package com.yiqiu.shirohaquiz.sync.lan

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicBoolean

internal data class DiscoveredLanPeer(
    val serviceName: String,
    val deviceId: String,
    val deviceName: String,
    val host: String,
    val port: Int,
    val lastSeenAt: Long = System.currentTimeMillis()
)

/**
 * Discovers and advertises Shiroha Quiz instances on the local Wi-Fi subnet via mDNS / DNS-SD.
 */
internal class LanNsdDiscovery(
    context: Context,
    private val localDeviceId: String,
    private val localDeviceName: String,
    private val onPeersChanged: (List<DiscoveredLanPeer>) -> Unit
) {
    private val appContext = context.applicationContext
    private val nsdManager = appContext.getSystemService(Context.NSD_SERVICE) as? NsdManager
    private val wifiManager = appContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
    private var multicastLock: WifiManager.MulticastLock? = null
    private val ownServiceName = "ShirohaQuiz-${localDeviceId.takeLast(6)}"
    private val peers = ConcurrentHashMap<String, DiscoveredLanPeer>()
    private val pendingResolves = ConcurrentLinkedQueue<NsdServiceInfo>()
    private val resolving = AtomicBoolean(false)
    private var registrationListener: NsdManager.RegistrationListener? = null
    private var discoveryListener: NsdManager.DiscoveryListener? = null
    private var registered = false
    private var discovering = false

    fun start(port: Int) {
        val manager = nsdManager ?: return
        acquireMulticastLock()
        if (!registered && port > 0) {
            val info = NsdServiceInfo().apply {
                serviceName = ownServiceName
                serviceType = SERVICE_TYPE
                this.port = port
                setAttribute("id", localDeviceId)
                setAttribute("name", localDeviceName.take(24))
            }
            val listener = object : NsdManager.RegistrationListener {
                override fun onServiceRegistered(serviceInfo: NsdServiceInfo) {
                    registered = true
                }
                override fun onRegistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
                    registered = false
                }
                override fun onServiceUnregistered(serviceInfo: NsdServiceInfo) {
                    registered = false
                }
                override fun onUnregistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {}
            }
            registrationListener = listener
            runCatching { manager.registerService(info, NsdManager.PROTOCOL_DNS_SD, listener) }
        }
        if (!discovering) {
            val listener = object : NsdManager.DiscoveryListener {
                override fun onDiscoveryStarted(regType: String) {
                    discovering = true
                }
                override fun onServiceFound(service: NsdServiceInfo) {
                    if (!service.serviceType.contains("_shirohaquiz")) return
                    if (service.serviceName == ownServiceName) return
                    resolvePeer(service)
                }
                override fun onServiceLost(service: NsdServiceInfo) {
                    val removed = peers.entries.removeIf { it.value.serviceName == service.serviceName }
                    if (removed) emitPeers()
                }
                override fun onDiscoveryStopped(serviceType: String) {
                    discovering = false
                }
                override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                    discovering = false
                }
                override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {
                    discovering = false
                }
            }
            discoveryListener = listener
            runCatching { manager.discoverServices(SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, listener) }
        }
    }

    fun stop() {
        val manager = nsdManager
        if (manager != null) {
            registrationListener?.let { listener ->
                if (registered) runCatching { manager.unregisterService(listener) }
            }
            discoveryListener?.let { listener ->
                if (discovering) runCatching { manager.stopServiceDiscovery(listener) }
            }
        }
        registrationListener = null
        discoveryListener = null
        registered = false
        discovering = false
        pendingResolves.clear()
        releaseMulticastLock()
    }

    fun currentPeers(): List<DiscoveredLanPeer> = peers.values.toList()

    private fun resolvePeer(service: NsdServiceInfo) {
        pendingResolves.add(service)
        drainResolveQueue()
    }

    @Suppress("DEPRECATION")
    private fun drainResolveQueue() {
        val manager = nsdManager ?: run {
            pendingResolves.clear()
            return
        }
        if (!resolving.compareAndSet(false, true)) return
        val next = pendingResolves.poll() ?: run {
            resolving.set(false)
            return
        }
        runCatching {
            manager.resolveService(next, object : NsdManager.ResolveListener {
                override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
                    resolving.set(false)
                    drainResolveQueue()
                }

                override fun onServiceResolved(serviceInfo: NsdServiceInfo) {
                    resolving.set(false)
                    val host = serviceInfo.host?.hostAddress
                    if (host != null) {
                        val id = serviceInfo.attributes["id"]?.toString(Charsets.UTF_8).orEmpty().ifBlank { serviceInfo.serviceName }
                        if (id != localDeviceId) {
                            val name = serviceInfo.attributes["name"]?.toString(Charsets.UTF_8).orEmpty().ifBlank { serviceInfo.serviceName }
                            peers[id] = DiscoveredLanPeer(
                                serviceName = serviceInfo.serviceName,
                                deviceId = id,
                                deviceName = name,
                                host = host,
                                port = serviceInfo.port
                            )
                            emitPeers()
                        }
                    }
                    drainResolveQueue()
                }
            })
        }.onFailure {
            resolving.set(false)
            drainResolveQueue()
        }
    }

    private fun emitPeers() {
        onPeersChanged(peers.values.sortedByDescending { it.lastSeenAt })
    }

    private fun acquireMulticastLock() {
        if (multicastLock?.isHeld == true) return
        runCatching {
            val lock = wifiManager?.createMulticastLock("shiroha_lan_sync_nsd")?.apply {
                setReferenceCounted(false)
                acquire()
            }
            multicastLock = lock
        }
    }

    private fun releaseMulticastLock() {
        runCatching {
            if (multicastLock?.isHeld == true) multicastLock?.release()
        }
        multicastLock = null
    }

    companion object {
        const val SERVICE_TYPE = "_shirohaquiz._tcp."
    }
}
