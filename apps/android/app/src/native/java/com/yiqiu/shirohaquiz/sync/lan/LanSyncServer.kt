package com.yiqiu.shirohaquiz.sync.lan

import com.yiqiu.shirohaquiz.ai.AiEndpointPolicy
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

internal interface LanSyncServerDelegate {
    val deviceId: String
    val deviceName: String
    fun currentContentHash(): String
    fun currentBankCount(): Int
    fun currentWrongCount(): Int
    fun verifyActivePin(pin: String): Boolean
    fun onPaired(peerId: String, peerName: String, host: String, port: Int, pairToken: String)
    fun tokenForPeer(peerId: String): String?
    fun exportBackupZip(): ByteArray
    fun mergeIncomingZip(peerId: String, bytes: ByteArray): Pair<Boolean, String>
}

/**
 * Lightweight embedded HTTP/1.1 server for LAN-only device pairing and bidirectional sync.
 * Strictly rejects non-private IP addresses and authenticates sync routes via HMAC-SHA256.
 */
internal class LanSyncServer(
    private val delegate: LanSyncServerDelegate,
    private val bindPort: Int = 0
) {
    private val running = AtomicBoolean(false)
    private val executor = Executors.newCachedThreadPool()
    private val failedPinAttempts = AtomicInteger(0)
    @Volatile private var serverSocket: ServerSocket? = null
    @Volatile private var acceptThread: Thread? = null

    val port: Int get() = serverSocket?.localPort ?: -1
    val isRunning: Boolean get() = running.get()

    fun start(): Int {
        if (running.get()) return port
        val socket = ServerSocket()
        socket.reuseAddress = true
        socket.bind(InetSocketAddress(bindPort))
        serverSocket = socket
        running.set(true)
        acceptThread = Thread {
            while (running.get()) {
                val client = try {
                    socket.accept()
                } catch (_: IOException) {
                    break
                }
                executor.execute { handleConnection(client) }
            }
        }.apply {
            isDaemon = true
            name = "ShirohaLanSyncAccept"
            start()
        }
        return socket.localPort
    }

    fun stop() {
        running.set(false)
        runCatching { serverSocket?.close() }
        serverSocket = null
        acceptThread = null
    }

    fun resetPinLockout() {
        failedPinAttempts.set(0)
    }

    private fun handleConnection(socket: Socket) {
        socket.use { s ->
            s.soTimeout = 30_000
            val remoteAddress = s.inetAddress
            if (remoteAddress == null || !AiEndpointPolicy.isPrivateAddress(remoteAddress)) {
                writeJson(s, 403, "Forbidden", JSONObject().put("error", "LAN only"))
                return
            }
            val input = BufferedInputStream(s.getInputStream())
            val request = try {
                readHttpRequest(input) ?: return
            } catch (_: Exception) {
                writeJson(s, 400, "Bad Request", JSONObject().put("error", "Malformed HTTP request"))
                return
            }
            val remoteHost = remoteAddress.hostAddress.orEmpty()
            try {
                when {
                    request.method == "GET" && request.path == "/lan-sync/ping" -> {
                        val body = JSONObject()
                            .put("app", "ShirohaQuiz")
                            .put("protocol", 1)
                            .put("deviceId", delegate.deviceId)
                            .put("deviceName", delegate.deviceName)
                        writeJson(s, 200, "OK", body)
                    }
                    request.method == "POST" && request.path == "/lan-sync/pair" -> handlePair(s, request, remoteHost)
                    request.method == "GET" && request.path == "/lan-sync/status" -> handleStatus(s, request)
                    request.method == "POST" && request.path == "/lan-sync/exchange" -> handleExchange(s, request)
                    else -> writeJson(s, 404, "Not Found", JSONObject().put("error", "Unknown endpoint"))
                }
            } catch (e: Exception) {
                writeJson(s, 500, "Internal Server Error", JSONObject().put("error", e.message ?: "Server error"))
            }
        }
    }

    private fun handlePair(socket: Socket, request: HttpRequest, remoteHost: String) {
        if (failedPinAttempts.get() >= MAX_PIN_ATTEMPTS) {
            writeJson(socket, 429, "Too Many Requests", JSONObject().put("error", "PIN 错误次数过多，请重新生成配对码"))
            return
        }
        val json = runCatching { JSONObject(String(request.body, Charsets.UTF_8)) }.getOrNull()
        if (json == null) {
            writeJson(socket, 400, "Bad Request", JSONObject().put("error", "Invalid JSON"))
            return
        }
        val pin = json.optString("pin").trim()
        val peerId = json.optString("deviceId").trim()
        val peerName = json.optString("deviceName").trim().ifBlank { "未知设备" }
        val peerPort = json.optInt("port", 0)
        if (peerId.isBlank() || pin.isBlank()) {
            writeJson(socket, 400, "Bad Request", JSONObject().put("error", "Missing deviceId or pin"))
            return
        }
        if (!delegate.verifyActivePin(pin)) {
            failedPinAttempts.incrementAndGet()
            writeJson(socket, 403, "Forbidden", JSONObject().put("error", "配对码错误或已过期"))
            return
        }
        failedPinAttempts.set(0)
        val token = LanSyncCrypto.generateToken()
        delegate.onPaired(peerId, peerName, remoteHost, peerPort, token)
        val response = JSONObject()
            .put("deviceId", delegate.deviceId)
            .put("deviceName", delegate.deviceName)
            .put("pairToken", token)
        writeJson(socket, 200, "OK", response)
    }

    private fun authenticate(request: HttpRequest): String? {
        val peerId = request.headers["x-shiroha-device-id"]?.trim().orEmpty()
        if (peerId.isBlank()) return null
        val token = delegate.tokenForPeer(peerId) ?: return null
        val ok = LanSyncCrypto.verifyRequest(
            pairToken = token,
            deviceId = peerId,
            method = request.method,
            path = request.path,
            timestampHeader = request.headers["x-shiroha-timestamp"],
            signatureHeader = request.headers["x-shiroha-signature"],
            bodyBytes = request.body
        )
        return if (ok) peerId else null
    }

    private fun handleStatus(socket: Socket, request: HttpRequest) {
        if (authenticate(request) == null) {
            writeJson(socket, 401, "Unauthorized", JSONObject().put("error", "Invalid signature"))
            return
        }
        val body = JSONObject()
            .put("deviceId", delegate.deviceId)
            .put("deviceName", delegate.deviceName)
            .put("contentHash", delegate.currentContentHash())
            .put("bankCount", delegate.currentBankCount())
            .put("wrongCount", delegate.currentWrongCount())
            .put("updatedAt", System.currentTimeMillis())
        writeJson(socket, 200, "OK", body)
    }

    private fun handleExchange(socket: Socket, request: HttpRequest) {
        val peerId = authenticate(request)
        if (peerId == null) {
            writeJson(socket, 401, "Unauthorized", JSONObject().put("error", "Invalid signature"))
            return
        }
        val (_, summary) = delegate.mergeIncomingZip(peerId, request.body)
        val mergedZip = delegate.exportBackupZip()
        val contentHash = delegate.currentContentHash()
        val encodedSummary = URLEncoder.encode(summary, "UTF-8")
        writeBytes(
            socket = socket,
            code = 200,
            reason = "OK",
            contentType = "application/zip",
            body = mergedZip,
            extraHeaders = mapOf(
                "X-Shiroha-Content-Hash" to contentHash,
                "X-Shiroha-Summary" to encodedSummary,
                "X-Shiroha-Device-Id" to delegate.deviceId
            )
        )
    }

    private fun readHttpRequest(input: BufferedInputStream): HttpRequest? {
        val requestLine = readLineAscii(input) ?: return null
        if (requestLine.isBlank()) return null
        val parts = requestLine.split(' ')
        if (parts.size < 2) throw IOException("Bad request line")
        val method = parts[0].uppercase()
        val rawPath = parts[1].substringBefore('?')
        val headers = linkedMapOf<String, String>()
        while (true) {
            val line = readLineAscii(input) ?: break
            if (line.isEmpty()) break
            val idx = line.indexOf(':')
            if (idx > 0) {
                headers[line.substring(0, idx).trim().lowercase()] = line.substring(idx + 1).trim()
            }
        }
        val contentLength = headers["content-length"]?.toIntOrNull() ?: 0
        if (contentLength < 0 || contentLength > MAX_BODY_BYTES) {
            throw IOException("Payload too large")
        }
        val body = ByteArray(contentLength)
        var read = 0
        while (read < contentLength) {
            val n = input.read(body, read, contentLength - read)
            if (n < 0) throw IOException("Unexpected EOF")
            read += n
        }
        return HttpRequest(method, rawPath, headers, body)
    }

    private fun readLineAscii(input: BufferedInputStream): String? {
        val out = ByteArrayOutputStream()
        var b = input.read()
        if (b < 0) return null
        while (b >= 0) {
            if (b == '\n'.code) break
            if (b != '\r'.code) out.write(b)
            if (out.size() > 8192) throw IOException("Header line too long")
            b = input.read()
        }
        return out.toString("ISO-8859-1")
    }

    private fun writeJson(socket: Socket, code: Int, reason: String, json: JSONObject) {
        writeBytes(socket, code, reason, "application/json; charset=utf-8", json.toString().toByteArray(Charsets.UTF_8))
    }

    private fun writeBytes(
        socket: Socket,
        code: Int,
        reason: String,
        contentType: String,
        body: ByteArray,
        extraHeaders: Map<String, String> = emptyMap()
    ) {
        val out = socket.getOutputStream()
        val sb = StringBuilder()
        sb.append("HTTP/1.1 ").append(code).append(' ').append(reason).append("\r\n")
        sb.append("Content-Type: ").append(contentType).append("\r\n")
        sb.append("Content-Length: ").append(body.size).append("\r\n")
        sb.append("Connection: close\r\n")
        extraHeaders.forEach { (k, v) -> sb.append(k).append(": ").append(v).append("\r\n") }
        sb.append("\r\n")
        out.write(sb.toString().toByteArray(Charsets.ISO_8859_1))
        out.write(body)
        out.flush()
    }

    private class HttpRequest(
        val method: String,
        val path: String,
        val headers: Map<String, String>,
        val body: ByteArray
    )

    companion object {
        private const val MAX_PIN_ATTEMPTS = 5
        private const val MAX_BODY_BYTES = 50 * 1024 * 1024 // 50 MB max ZIP exchange

        fun decodeSummaryHeader(value: String?): String =
            if (value.isNullOrBlank()) "" else runCatching { URLDecoder.decode(value, "UTF-8") }.getOrDefault(value)
    }
}
