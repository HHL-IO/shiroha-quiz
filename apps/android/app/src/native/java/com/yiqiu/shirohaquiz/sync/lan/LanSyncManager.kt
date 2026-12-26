package com.yiqiu.shirohaquiz.sync.lan

import android.content.Context
import android.os.Looper
import com.yiqiu.shirohaquiz.ai.AiEndpointPolicy
import com.yiqiu.shirohaquiz.state.QuizRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import java.net.Inet4Address
import java.net.NetworkInterface
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

internal data class LanSyncUiStatus(
    val syncing: Boolean = false,
    val message: String = "",
    val isError: Boolean = false
)

/**
 * Application-scoped coordinator for pair-once, auto-sync-on-same-LAN.
 * Starts embedded LAN server + mDNS discovery when app is foregrounded and either:
 * - autoSyncEnabled is true and at least one paired peer exists, OR
 * - the user is currently viewing LanSyncScreen (for one-time pairing).
 */
internal class LanSyncManager private constructor(context: Context) {
    private val appContext = context.applicationContext
    private val store = LanSyncStore(appContext)
    private val client = LanSyncClient()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val syncingNow = AtomicBoolean(false)
    private val lastSyncAttemptByPeer = ConcurrentHashMap<String, Long>()
    @Volatile private var appForeground = false
    @Volatile private var screenOpen = false
    @Volatile private var applyingRemoteMerge = false
    private var debounceJob: Job? = null

    private val mutableLocalAddress = MutableStateFlow("")
    private val mutableServerPort = MutableStateFlow(-1)
    private val mutableActivePin = MutableStateFlow("")
    private val mutablePinExpiresAt = MutableStateFlow(0L)
    private val mutableAutoSyncEnabled = MutableStateFlow(store.isAutoSyncEnabled())
    private val mutablePairedPeers = MutableStateFlow(store.loadPeers())
    private val mutableDiscoveredPeers = MutableStateFlow<List<DiscoveredLanPeer>>(emptyList())
    private val mutableStatus = MutableStateFlow(LanSyncUiStatus())

    val deviceId: String get() = store.deviceId
    val deviceName: String get() = store.getDeviceName()
    val localAddress: StateFlow<String> = mutableLocalAddress.asStateFlow()
    val serverPort: StateFlow<Int> = mutableServerPort.asStateFlow()
    val activePin: StateFlow<String> = mutableActivePin.asStateFlow()
    val pinExpiresAt: StateFlow<Long> = mutablePinExpiresAt.asStateFlow()
    val autoSyncEnabled: StateFlow<Boolean> = mutableAutoSyncEnabled.asStateFlow()
    val pairedPeers: StateFlow<List<PairedLanPeer>> = mutablePairedPeers.asStateFlow()
    val discoveredPeers: StateFlow<List<DiscoveredLanPeer>> = mutableDiscoveredPeers.asStateFlow()
    val status: StateFlow<LanSyncUiStatus> = mutableStatus.asStateFlow()

    private val serverDelegate = object : LanSyncServerDelegate {
        override val deviceId: String get() = store.deviceId
        override val deviceName: String get() = store.getDeviceName()

        override fun currentContentHash(): String = runOnMain {
            QuizRepository.currentContentFingerprint()
        }

        override fun currentBankCount(): Int = runOnMain { QuizRepository.banks.size }
        override fun currentWrongCount(): Int = runOnMain { QuizRepository.wrongBook.size }

        override fun verifyActivePin(pin: String): Boolean {
            val currentPin = mutableActivePin.value
            val expires = mutablePinExpiresAt.value
            if (currentPin.isBlank() || System.currentTimeMillis() > expires) return false
            return LanSyncCrypto.constantTimeEquals(currentPin, pin.trim())
        }

        override fun onPaired(peerId: String, peerName: String, host: String, port: Int, pairToken: String) {
            store.savePeer(
                PairedLanPeer(
                    peerId = peerId,
                    peerName = peerName,
                    lastHost = host,
                    lastPort = port,
                    lastSyncAt = 0L,
                    lastSyncSummary = "已配对"
                ),
                pairToken
            )
            mutablePairedPeers.value = store.loadPeers()
            mutableStatus.value = LanSyncUiStatus(false, "已与 $peerName 完成配对。")
        }

        override fun tokenForPeer(peerId: String): String? = store.tokenFor(peerId)

        override fun exportBackupZip(): ByteArray = runOnMain {
            QuizRepository.exportFullBackupZip()
        }

        override fun mergeIncomingZip(peerId: String, bytes: ByteArray): Pair<Boolean, String> {
            val result = runOnMain {
                applyingRemoteMerge = true
                try {
                    QuizRepository.mergeFromBackupBytes(bytes)
                } finally {
                    applyingRemoteMerge = false
                }
            }
            val peer = store.loadPeers().firstOrNull { it.peerId == peerId }
            if (peer != null) {
                store.upsertPeer(
                    peer.copy(
                        lastSyncAt = System.currentTimeMillis(),
                        lastSyncSummary = result.second
                    )
                )
                mutablePairedPeers.value = store.loadPeers()
            }
            mutableStatus.value = LanSyncUiStatus(false, "收到同步：${result.second}")
            return result
        }
    }

    private val server = LanSyncServer(serverDelegate)
    private val discovery = LanNsdDiscovery(
        context = appContext,
        localDeviceId = store.deviceId,
        localDeviceName = store.getDeviceName(),
        onPeersChanged = { peers ->
            mutableDiscoveredPeers.value = peers
            handleDiscoveredPeers(peers)
        }
    )

    fun onAppStart() {
        appForeground = true
        refreshServiceState()
        if (mutableAutoSyncEnabled.value && mutablePairedPeers.value.isNotEmpty()) {
            triggerAutoSyncAll(forceCooldownBypass = false)
        }
    }

    fun onAppStop() {
        appForeground = false
        debounceJob?.cancel()
        refreshServiceState()
    }

    fun setScreenOpen(open: Boolean) {
        screenOpen = open
        if (open) {
            if (mutableActivePin.value.isBlank() || System.currentTimeMillis() > mutablePinExpiresAt.value) {
                regeneratePin()
            }
            refreshLocalAddress()
        }
        refreshServiceState()
    }

    fun onLocalContentChanged() {
        if (applyingRemoteMerge || !appForeground || !mutableAutoSyncEnabled.value) return
        if (mutablePairedPeers.value.isEmpty()) return
        debounceJob?.cancel()
        debounceJob = scope.launch {
            delay(LOCAL_MUTATION_DEBOUNCE_MS)
            triggerAutoSyncAll(forceCooldownBypass = false)
        }
    }

    fun setAutoSyncEnabled(enabled: Boolean) {
        store.setAutoSyncEnabled(enabled)
        mutableAutoSyncEnabled.value = enabled
        refreshServiceState()
        if (enabled && appForeground && mutablePairedPeers.value.isNotEmpty()) {
            triggerAutoSyncAll(forceCooldownBypass = true)
        }
    }

    fun setDeviceName(name: String) {
        store.setDeviceName(name)
    }

    fun regeneratePin() {
        server.resetPinLockout()
        mutableActivePin.value = LanSyncCrypto.generatePin()
        mutablePinExpiresAt.value = System.currentTimeMillis() + PIN_TTL_MS
    }

    fun pairWith(host: String, port: Int, pin: String) {
        val cleanHost = host.trim()
        val cleanPin = pin.trim()
        if (cleanHost.isBlank() || port !in 1..65535 || cleanPin.length != 6) {
            mutableStatus.value = LanSyncUiStatus(false, "请填写有效的局域网地址、端口和 6 位配对码。", isError = true)
            return
        }
        scope.launch {
            mutableStatus.value = LanSyncUiStatus(true, "正在与 $cleanHost:$port 配对…")
            try {
                val localPort = ensureServerStarted()
                val res = client.pair(cleanHost, port, cleanPin, store.deviceId, store.getDeviceName(), localPort)
                store.savePeer(
                    PairedLanPeer(
                        peerId = res.deviceId,
                        peerName = res.deviceName,
                        lastHost = cleanHost,
                        lastPort = port,
                        lastSyncAt = 0L,
                        lastSyncSummary = "配对成功"
                    ),
                    res.pairToken
                )
                mutablePairedPeers.value = store.loadPeers()
                mutableStatus.value = LanSyncUiStatus(false, "已配对：${res.deviceName}，正在执行首次同步…")
                syncPeerInternal(
                    PairedLanPeer(res.deviceId, res.deviceName, cleanHost, port),
                    cleanHost,
                    port,
                    forceExchange = true
                )
            } catch (e: Exception) {
                mutableStatus.value = LanSyncUiStatus(false, e.message ?: "配对失败，请确认双方在同一 Wi-Fi 且配对码正确。", isError = true)
            }
        }
    }

    fun syncPeerNow(peer: PairedLanPeer) {
        scope.launch {
            val discovered = mutableDiscoveredPeers.value.firstOrNull { it.deviceId == peer.peerId }
            val host = discovered?.host ?: peer.lastHost
            val port = discovered?.port?.takeIf { it > 0 } ?: peer.lastPort
            if (host.isBlank() || port <= 0) {
                mutableStatus.value = LanSyncUiStatus(false, "未找到 ${peer.peerName} 的局域网地址，请确认对方已打开应用。", isError = true)
                return@launch
            }
            syncPeerInternal(peer, host, port, forceExchange = true)
        }
    }

    fun unpair(peerId: String) {
        store.removePeer(peerId)
        mutablePairedPeers.value = store.loadPeers()
        lastSyncAttemptByPeer.remove(peerId)
        mutableStatus.value = LanSyncUiStatus(false, "已解除设备配对。")
        refreshServiceState()
    }

    fun refreshDiscovery() {
        refreshLocalAddress()
        if (server.isRunning) {
            discovery.stop()
            discovery.start(server.port)
        } else {
            refreshServiceState()
        }
    }

    private fun refreshServiceState() {
        val shouldRun = screenOpen || (appForeground && mutableAutoSyncEnabled.value && mutablePairedPeers.value.isNotEmpty())
        if (shouldRun) {
            scope.launch {
                val port = ensureServerStarted()
                refreshLocalAddress()
                discovery.start(port)
            }
        } else {
            discovery.stop()
            server.stop()
            mutableServerPort.value = -1
        }
    }

    private fun ensureServerStarted(): Int {
        val port = if (server.isRunning) server.port else server.start()
        mutableServerPort.value = port
        return port
    }

    private fun handleDiscoveredPeers(discovered: List<DiscoveredLanPeer>) {
        if (!mutableAutoSyncEnabled.value || !appForeground) return
        val pairedMap = store.loadPeers().associateBy { it.peerId }
        discovered.forEach { d ->
            val peer = pairedMap[d.deviceId] ?: return@forEach
            if (peer.lastHost != d.host || peer.lastPort != d.port) {
                store.upsertPeer(peer.copy(lastHost = d.host, lastPort = d.port))
                mutablePairedPeers.value = store.loadPeers()
            }
            if (canAutoSyncPeer(peer.peerId)) {
                scope.launch {
                    syncPeerInternal(peer, d.host, d.port, forceExchange = false)
                }
            }
        }
    }

    private fun triggerAutoSyncAll(forceCooldownBypass: Boolean) {
        val discoveredMap = mutableDiscoveredPeers.value.associateBy { it.deviceId }
        store.loadPeers().forEach { peer ->
            if (!forceCooldownBypass && !canAutoSyncPeer(peer.peerId)) return@forEach
            val d = discoveredMap[peer.peerId]
            val host = d?.host ?: peer.lastHost
            val port = d?.port?.takeIf { it > 0 } ?: peer.lastPort
            if (host.isNotBlank() && port > 0) {
                scope.launch {
                    syncPeerInternal(peer, host, port, forceExchange = false)
                }
            }
        }
    }

    private fun canAutoSyncPeer(peerId: String): Boolean {
        val last = lastSyncAttemptByPeer[peerId] ?: 0L
        return System.currentTimeMillis() - last >= AUTO_SYNC_COOLDOWN_MS
    }

    private suspend fun syncPeerInternal(
        peer: PairedLanPeer,
        host: String,
        port: Int,
        forceExchange: Boolean
    ) {
        val token = store.tokenFor(peer.peerId) ?: run {
            mutableStatus.value = LanSyncUiStatus(false, "缺少 ${peer.peerName} 的配对密钥，请重新配对。", isError = true)
            return
        }
        if (!syncingNow.compareAndSet(false, true)) return
        lastSyncAttemptByPeer[peer.peerId] = System.currentTimeMillis()
        try {
            withContext(Dispatchers.IO) {
                val remoteStatus = client.status(host, port, store.deviceId, token)
                val localHash = runOnMain { QuizRepository.currentContentFingerprint() }
                if (!forceExchange && remoteStatus.contentHash == localHash) {
                    store.upsertPeer(
                        peer.copy(
                            peerName = remoteStatus.deviceName.ifBlank { peer.peerName },
                            lastHost = host,
                            lastPort = port,
                            lastSyncAt = System.currentTimeMillis(),
                            lastSyncSummary = "已是最新"
                        )
                    )
                    mutablePairedPeers.value = store.loadPeers()
                    if (screenOpen) {
                        mutableStatus.value = LanSyncUiStatus(false, "与 ${peer.peerName} 已是最新状态。")
                    }
                    return@withContext
                }
                mutableStatus.value = LanSyncUiStatus(true, "正在与 ${peer.peerName} 双向合并…")
                val localZip = runOnMain { QuizRepository.exportFullBackupZip() }
                val exchange = client.exchange(host, port, store.deviceId, token, localZip)
                val (_, summary) = runOnMain {
                    applyingRemoteMerge = true
                    try {
                        QuizRepository.mergeFromBackupBytes(exchange.mergedZip)
                    } finally {
                        applyingRemoteMerge = false
                    }
                }
                store.upsertPeer(
                    peer.copy(
                        peerName = remoteStatus.deviceName.ifBlank { peer.peerName },
                        lastHost = host,
                        lastPort = port,
                        lastSyncAt = System.currentTimeMillis(),
                        lastSyncSummary = summary
                    )
                )
                mutablePairedPeers.value = store.loadPeers()
                mutableStatus.value = LanSyncUiStatus(false, "已完成与 ${peer.peerName} 的同步：$summary")
            }
        } catch (e: Exception) {
            if (forceExchange || screenOpen) {
                mutableStatus.value = LanSyncUiStatus(
                    false,
                    "同步 ${peer.peerName} 失败：${e.message ?: "请确认对方与本机处于同一局域网"}",
                    isError = true
                )
            }
        } finally {
            syncingNow.set(false)
        }
    }

    private fun refreshLocalAddress() {
        mutableLocalAddress.value = findLocalIpv4Address().orEmpty()
    }

    private fun findLocalIpv4Address(): String? = runCatching {
        NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
            .filter { it.isUp && !it.isLoopback }
            .flatMap { it.inetAddresses.toList() }
            .firstOrNull { it is Inet4Address && AiEndpointPolicy.isPrivateAddress(it) }
            ?.hostAddress
    }.getOrNull()

    private fun <T> runOnMain(block: () -> T): T {
        return if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            runBlocking(Dispatchers.Main.immediate) { block() }
        }
    }

    companion object {
        private const val PIN_TTL_MS = 5 * 60_000L
        private const val LOCAL_MUTATION_DEBOUNCE_MS = 8_000L
        private const val AUTO_SYNC_COOLDOWN_MS = 10_000L

        @Volatile private var instance: LanSyncManager? = null

        fun getInstance(context: Context): LanSyncManager =
            instance ?: synchronized(this) {
                instance ?: LanSyncManager(context.applicationContext).also { instance = it }
            }
    }
}
