package com.yiqiu.shirohaquiz.sync.lan

import com.yiqiu.shirohaquiz.ai.AiEndpointPolicy
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException
import java.net.InetAddress
import java.net.Proxy
import java.util.concurrent.TimeUnit

internal data class LanPingResult(val deviceId: String, val deviceName: String)
internal data class LanPairResult(val deviceId: String, val deviceName: String, val pairToken: String)
internal data class LanStatusResult(
    val deviceId: String,
    val deviceName: String,
    val contentHash: String,
    val bankCount: Int,
    val wrongCount: Int
)
internal data class LanExchangeResult(
    val mergedZip: ByteArray,
    val remoteContentHash: String,
    val remoteSummary: String
)

internal class LanSyncClient {
    private val client: OkHttpClient = OkHttpClient.Builder()
        .proxy(Proxy.NO_PROXY)
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(45, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .addNetworkInterceptor { chain ->
            val address = chain.connection()?.route()?.socketAddress?.address
            if (address == null || !AiEndpointPolicy.isPrivateAddress(address)) {
                throw IOException("局域网同步仅允许连接私网地址。")
            }
            chain.proceed(chain.request())
        }
        .build()

    private fun baseUrl(host: String, port: Int): String {
        val cleanHost = host.trim()
        require(port in 1..65535) { "端口无效：$port" }
        val resolved = InetAddress.getByName(cleanHost)
        require(AiEndpointPolicy.isPrivateAddress(resolved)) { "仅支持局域网私网地址。" }
        val formattedHost = if (':' in cleanHost && !cleanHost.startsWith('[')) "[$cleanHost]" else cleanHost
        return "http://$formattedHost:$port"
    }

    fun ping(host: String, port: Int): LanPingResult {
        val url = "${baseUrl(host, port)}/lan-sync/ping"
        val req = Request.Builder().url(url).get().build()
        client.newCall(req).execute().use { res ->
            val text = res.body?.string().orEmpty()
            if (!res.isSuccessful) throw IOException("连接失败 (HTTP ${res.code})")
            val json = JSONObject(text)
            if (json.optString("app") != "ShirohaQuiz") throw IOException("目标设备不是 Shiroha Quiz+。")
            return LanPingResult(
                deviceId = json.getString("deviceId"),
                deviceName = json.optString("deviceName", "未知设备")
            )
        }
    }

    fun pair(
        host: String,
        port: Int,
        pin: String,
        localDeviceId: String,
        localDeviceName: String,
        localServerPort: Int
    ): LanPairResult {
        val url = "${baseUrl(host, port)}/lan-sync/pair"
        val payload = JSONObject()
            .put("pin", pin.trim())
            .put("deviceId", localDeviceId)
            .put("deviceName", localDeviceName)
            .put("port", localServerPort)
            .toString()
            .toRequestBody("application/json; charset=utf-8".toMediaType())
        val req = Request.Builder().url(url).post(payload).build()
        client.newCall(req).execute().use { res ->
            val text = res.body?.string().orEmpty()
            if (!res.isSuccessful) {
                val msg = runCatching { JSONObject(text).optString("error") }.getOrNull().orEmpty()
                throw IOException(msg.ifBlank { "配对失败 (HTTP ${res.code})" })
            }
            val json = JSONObject(text)
            return LanPairResult(
                deviceId = json.getString("deviceId"),
                deviceName = json.optString("deviceName", "未知设备"),
                pairToken = json.getString("pairToken")
            )
        }
    }

    fun status(host: String, port: Int, localDeviceId: String, pairToken: String): LanStatusResult {
        val path = "/lan-sync/status"
        val url = "${baseUrl(host, port)}$path"
        val ts = System.currentTimeMillis()
        val sig = LanSyncCrypto.signRequest(pairToken, localDeviceId, "GET", path, ts, ByteArray(0))
        val req = Request.Builder()
            .url(url)
            .header("X-Shiroha-Device-Id", localDeviceId)
            .header("X-Shiroha-Timestamp", ts.toString())
            .header("X-Shiroha-Signature", sig)
            .get()
            .build()
        client.newCall(req).execute().use { res ->
            val text = res.body?.string().orEmpty()
            if (!res.isSuccessful) throw IOException("状态检查失败 (HTTP ${res.code})")
            val json = JSONObject(text)
            return LanStatusResult(
                deviceId = json.getString("deviceId"),
                deviceName = json.optString("deviceName", "未知设备"),
                contentHash = json.optString("contentHash"),
                bankCount = json.optInt("bankCount", 0),
                wrongCount = json.optInt("wrongCount", 0)
            )
        }
    }

    fun exchange(
        host: String,
        port: Int,
        localDeviceId: String,
        pairToken: String,
        zipBytes: ByteArray
    ): LanExchangeResult {
        val path = "/lan-sync/exchange"
        val url = "${baseUrl(host, port)}$path"
        val ts = System.currentTimeMillis()
        val sig = LanSyncCrypto.signRequest(pairToken, localDeviceId, "POST", path, ts, zipBytes)
        val req = Request.Builder()
            .url(url)
            .header("X-Shiroha-Device-Id", localDeviceId)
            .header("X-Shiroha-Timestamp", ts.toString())
            .header("X-Shiroha-Signature", sig)
            .post(zipBytes.toRequestBody("application/zip".toMediaType()))
            .build()
        client.newCall(req).execute().use { res ->
            val body = res.body?.bytes() ?: ByteArray(0)
            if (!res.isSuccessful) throw IOException("同步交换失败 (HTTP ${res.code})")
            return LanExchangeResult(
                mergedZip = body,
                remoteContentHash = res.header("X-Shiroha-Content-Hash").orEmpty(),
                remoteSummary = LanSyncServer.decodeSummaryHeader(res.header("X-Shiroha-Summary"))
            )
        }
    }
}
