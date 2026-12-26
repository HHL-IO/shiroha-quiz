package com.yiqiu.shirohaquiz.sync.lan

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import com.yiqiu.shirohaquiz.security.LocalSecretStore
import com.yiqiu.shirohaquiz.security.SecureSecretStore
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

internal data class PairedLanPeer(
    val peerId: String,
    val peerName: String,
    val lastHost: String,
    val lastPort: Int,
    val lastSyncAt: Long = 0L,
    val lastSyncSummary: String = ""
)

internal class LanSyncStore(
    context: Context,
    private val secretStore: LocalSecretStore = SecureSecretStore(context)
) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    val deviceId: String by lazy {
        prefs.getString(KEY_DEVICE_ID, null)?.takeIf { it.isNotBlank() } ?: run {
            val id = "dev_${UUID.randomUUID().toString().replace("-", "").take(16)}"
            prefs.edit().putString(KEY_DEVICE_ID, id).apply()
            id
        }
    }

    fun getDeviceName(): String {
        val saved = prefs.getString(KEY_DEVICE_NAME, null)?.takeIf { it.isNotBlank() }
        if (saved != null) return saved
        val model = Build.MODEL.orEmpty().trim()
        return model.ifBlank { "Android 设备" }.take(32)
    }

    fun setDeviceName(name: String) {
        val clean = name.trim().take(32)
        if (clean.isNotBlank()) prefs.edit().putString(KEY_DEVICE_NAME, clean).apply()
    }

    fun isAutoSyncEnabled(): Boolean = prefs.getBoolean(KEY_AUTO_SYNC, true)

    fun setAutoSyncEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_SYNC, enabled).apply()
    }

    fun loadPeers(): List<PairedLanPeer> {
        val raw = prefs.getString(KEY_PEERS, null) ?: return emptyList()
        val arr = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optString("peerId").trim()
                if (id.isBlank()) continue
                add(
                    PairedLanPeer(
                        peerId = id,
                        peerName = obj.optString("peerName").ifBlank { id },
                        lastHost = obj.optString("lastHost"),
                        lastPort = obj.optInt("lastPort", 0),
                        lastSyncAt = obj.optLong("lastSyncAt", 0L),
                        lastSyncSummary = obj.optString("lastSyncSummary")
                    )
                )
            }
        }
    }

    fun savePeer(peer: PairedLanPeer, pairToken: String) {
        secretStore.put(tokenKey(peer.peerId), pairToken)
        upsertPeer(peer)
    }

    fun upsertPeer(peer: PairedLanPeer) {
        val updated = loadPeers().filterNot { it.peerId == peer.peerId } + peer
        writePeers(updated)
    }

    fun removePeer(peerId: String) {
        secretStore.remove(tokenKey(peerId))
        writePeers(loadPeers().filterNot { it.peerId == peerId })
    }

    fun tokenFor(peerId: String): String? = secretStore.get(tokenKey(peerId))

    private fun writePeers(peers: List<PairedLanPeer>) {
        val arr = JSONArray()
        peers.forEach { p ->
            arr.put(
                JSONObject()
                    .put("peerId", p.peerId)
                    .put("peerName", p.peerName)
                    .put("lastHost", p.lastHost)
                    .put("lastPort", p.lastPort)
                    .put("lastSyncAt", p.lastSyncAt)
                    .put("lastSyncSummary", p.lastSyncSummary)
            )
        }
        prefs.edit().putString(KEY_PEERS, arr.toString()).commit()
    }

    private fun tokenKey(peerId: String) = "lan_sync_token_$peerId"

    companion object {
        private const val PREFS_NAME = "shiroha_lan_sync"
        private const val KEY_DEVICE_ID = "device_id"
        private const val KEY_DEVICE_NAME = "device_name"
        private const val KEY_AUTO_SYNC = "auto_sync_enabled"
        private const val KEY_PEERS = "paired_peers"
    }
}
