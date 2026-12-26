package com.yiqiu.shirohaquiz.sync

import com.yiqiu.shirohaquiz.sync.lan.LanSyncClient
import com.yiqiu.shirohaquiz.sync.lan.LanSyncCrypto
import com.yiqiu.shirohaquiz.sync.lan.LanSyncServer
import com.yiqiu.shirohaquiz.sync.lan.LanSyncServerDelegate
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LanSyncProtocolTest {
    private val validPin = "482910"
    private val tokens = mutableMapOf<String, String>()
    private var serverContent = "server-v1".toByteArray(Charsets.UTF_8)
    private lateinit var server: LanSyncServer
    private val client = LanSyncClient()
    private var port = -1

    @Before
    fun setUp() {
        tokens.clear()
        val delegate = object : LanSyncServerDelegate {
            override val deviceId = "tablet_1"
            override val deviceName = "Legion Y700"
            override fun currentContentHash() = LanSyncCrypto.sha256Hex(serverContent)
            override fun currentBankCount() = 2
            override fun currentWrongCount() = 5
            override fun verifyActivePin(pin: String) = pin == validPin
            override fun onPaired(peerId: String, peerName: String, host: String, port: Int, pairToken: String) {
                tokens[peerId] = pairToken
            }
            override fun tokenForPeer(peerId: String) = tokens[peerId]
            override fun exportBackupZip() = serverContent
            override fun mergeIncomingZip(peerId: String, bytes: ByteArray): Pair<Boolean, String> {
                serverContent = serverContent + "|".toByteArray() + bytes
                return true to "已合并来自 $peerId 的数据"
            }
        }
        server = LanSyncServer(delegate, bindPort = 0)
        port = server.start()
    }

    @After
    fun tearDown() {
        server.stop()
    }

    @Test
    fun pingPairStatusAndExchange_roundTripWorks() {
        val ping = client.ping("127.0.0.1", port)
        assertEquals("tablet_1", ping.deviceId)
        assertEquals("Legion Y700", ping.deviceName)

        // Wrong PIN rejected
        var rejected = false
        try {
            client.pair("127.0.0.1", port, "000000", "phone_1", "MyPhone", 12345)
        } catch (_: IOException) {
            rejected = true
        }
        assertTrue("Bad PIN must be rejected", rejected)

        // Correct PIN pairs and issues token
        val pair = client.pair("127.0.0.1", port, validPin, "phone_1", "MyPhone", 12345)
        assertEquals("tablet_1", pair.deviceId)
        assertTrue(pair.pairToken.length == 64)

        // Status authenticated via HMAC
        val status = client.status("127.0.0.1", port, "phone_1", pair.pairToken)
        assertEquals(2, status.bankCount)
        assertEquals(5, status.wrongCount)
        assertEquals(LanSyncCrypto.sha256Hex(serverContent), status.contentHash)

        // Bad token rejected
        var authRejected = false
        try {
            client.status("127.0.0.1", port, "phone_1", "deadbeef".repeat(8))
        } catch (_: IOException) {
            authRejected = true
        }
        assertTrue("Invalid HMAC token must be rejected", authRejected)

        // Exchange merges and returns merged bytes with UTF-8 summary header
        val payload = "phone-v1".toByteArray(Charsets.UTF_8)
        val exchange = client.exchange("127.0.0.1", port, "phone_1", pair.pairToken, payload)
        assertArrayEquals("server-v1|phone-v1".toByteArray(Charsets.UTF_8), exchange.mergedZip)
        assertEquals("已合并来自 phone_1 的数据", exchange.remoteSummary)
        assertEquals(LanSyncCrypto.sha256Hex(exchange.mergedZip), exchange.remoteContentHash)
    }

    @Test
    fun verifyRequest_rejectsReplayOutsideWindow() {
        val token = LanSyncCrypto.generateToken()
        val body = "abc".toByteArray()
        val oldTs = System.currentTimeMillis() - LanSyncCrypto.MAX_TIMESTAMP_SKEW_MS - 5000L
        val sig = LanSyncCrypto.signRequest(token, "d1", "POST", "/lan-sync/exchange", oldTs, body)
        assertFalse(LanSyncCrypto.verifyRequest(token, "d1", "POST", "/lan-sync/exchange", oldTs.toString(), sig, body))
    }
}
