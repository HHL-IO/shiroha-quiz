package com.yiqiu.shirohaquiz.sync.lan

import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

internal object LanSyncCrypto {
    private const val HMAC_ALGORITHM = "HmacSHA256"
    const val MAX_TIMESTAMP_SKEW_MS = 120_000L
    private val random = SecureRandom()

    fun generatePin(): String {
        val code = random.nextInt(1_000_000)
        return "%06d".format(code)
    }

    fun generateToken(): String {
        val bytes = ByteArray(32)
        random.nextBytes(bytes)
        return bytes.toHex()
    }

    fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).toHex()

    fun signRequest(
        pairToken: String,
        deviceId: String,
        method: String,
        path: String,
        timestampMs: Long,
        bodyBytes: ByteArray
    ): String {
        val bodyHash = sha256Hex(bodyBytes)
        val canonical = "$deviceId\n${method.uppercase()}\n$path\n$timestampMs\n$bodyHash"
        val mac = Mac.getInstance(HMAC_ALGORITHM)
        mac.init(SecretKeySpec(pairToken.toByteArray(Charsets.UTF_8), HMAC_ALGORITHM))
        return mac.doFinal(canonical.toByteArray(Charsets.UTF_8)).toHex()
    }

    fun verifyRequest(
        pairToken: String,
        deviceId: String,
        method: String,
        path: String,
        timestampHeader: String?,
        signatureHeader: String?,
        bodyBytes: ByteArray,
        nowMs: Long = System.currentTimeMillis()
    ): Boolean {
        val ts = timestampHeader?.toLongOrNull() ?: return false
        val sig = signatureHeader?.trim()?.lowercase() ?: return false
        if (sig.length != 64) return false
        if (kotlin.math.abs(nowMs - ts) > MAX_TIMESTAMP_SKEW_MS) return false
        val expected = signRequest(pairToken, deviceId, method, path, ts, bodyBytes)
        return MessageDigest.isEqual(
            expected.toByteArray(Charsets.US_ASCII),
            sig.toByteArray(Charsets.US_ASCII)
        )
    }

    fun constantTimeEquals(a: String, b: String): Boolean =
        MessageDigest.isEqual(a.toByteArray(Charsets.UTF_8), b.toByteArray(Charsets.UTF_8))

    private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it.toInt() and 255) }
}
