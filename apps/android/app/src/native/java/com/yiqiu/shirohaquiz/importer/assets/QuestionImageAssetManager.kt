package com.yiqiu.shirohaquiz.importer.assets

import android.content.Context
import com.yiqiu.shirohaquiz.importer.model.QuestionImage
import com.yiqiu.shirohaquiz.ui.text.QuestionImageProtocol
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.Base64
import java.util.Locale
import java.util.UUID
import kotlin.math.max

/**
 * 导入期图片资产治理：压缩重采样、按内容哈希去重（单份存储）、可选外链抓取与本地占用统计。
 *
 * 去重命中时复用已有图片文件（同一 localPath），仅为新 marker id 建立绑定映射，
 * 最终由 QuestionImageBinder 按 localPath 去重，避免同图双份落盘。
 */
object QuestionImageAssetManager {
    private const val MAX_REMOTE_BYTES = 3_000_000
    private const val REMOTE_TIMEOUT_MS = 2_500

    data class IngestResult(
        val entry: QuestionImportAssetExtractor.ExtractedImportImage,
        val reused: Boolean
    )

    data class StorageStats(
        val imageBytes: Long,
        val imageCount: Int,
        val directoryCount: Int
    )

    fun newSessionDir(context: Context): File =
        File(context.filesDir, "question_assets/paste_${UUID.randomUUID()}").apply { mkdirs() }

    fun nextId(existing: List<QuestionImportAssetExtractor.ExtractedImportImage>, text: String): String {
        val ids = existing.mapNotNull { QuestionImageMarker.markerId(it.marker) }
        return QuestionImageProtocol.nextImageId(ids, text)
    }

    fun decodeDataUri(src: String): ByteArray? {
        val comma = src.indexOf(',')
        if (comma < 0 || !src.startsWith("data:image/", ignoreCase = true)) return null
        val meta = src.substring(0, comma)
        if (!meta.contains(";base64", ignoreCase = true)) return null
        return runCatching { Base64.getDecoder().decode(src.substring(comma + 1).replace(Regex("""\s+"""), "")) }
            .getOrNull()
            ?.takeIf { it.isNotEmpty() }
    }

    /** 仅在用户显式开启外链抓取时调用；不做登录态请求、严格超时并限制体积。 */
    fun fetchRemoteImage(src: String): ByteArray? {
        val lower = src.trim().lowercase(Locale.ROOT)
        if (!lower.startsWith("https://") && !lower.startsWith("http://")) return null
        return runCatching {
            val conn = URL(src).openConnection() as HttpURLConnection
            conn.connectTimeout = REMOTE_TIMEOUT_MS
            conn.readTimeout = REMOTE_TIMEOUT_MS
            conn.instanceFollowRedirects = true
            conn.requestMethod = "GET"
            try {
                val mime = conn.contentType?.lowercase(Locale.ROOT).orEmpty()
                if (!mime.startsWith("image/")) return null
                if (conn.responseCode != HttpURLConnection.HTTP_OK) return null
                val declared = conn.contentLengthLong
                if (declared > MAX_REMOTE_BYTES) return null
                conn.inputStream.use { stream ->
                    val buffer = ByteArrayOutputStreamLimited(MAX_REMOTE_BYTES)
                    val chunk = ByteArray(8192)
                    while (true) {
                        val read = stream.read(chunk)
                        if (read <= 0) break
                        buffer.write(chunk, 0, read)
                    }
                    buffer.toByteArray().takeIf { it.isNotEmpty() }
                }
            } finally {
                conn.disconnect()
            }
        }.getOrNull()
    }

    fun ingest(
        context: Context,
        bytes: ByteArray,
        sourceName: String,
        id: String,
        existing: List<QuestionImportAssetExtractor.ExtractedImportImage>,
        sessionDir: File
    ): IngestResult? {
        val initial = QuestionImportAssetExtractor.saveQuestionImage(
            sessionDir,
            sourceName.ifBlank { "$id.png" },
            existing.size + 1,
            bytes
        )
        val file = File(initial.localPath)
        val digest = sha256(file.readBytes())
        existing.firstOrNull { candidate ->
            val candidateFile = File(candidate.image.localPath)
            candidateFile.isFile && digest.contentEquals(sha256(candidateFile.readBytes()))
        }?.let {
            file.delete()
            val alias = it.image.copy(id = id, sizeBytes = File(it.image.localPath).length())
            return IngestResult(
                QuestionImportAssetExtractor.ExtractedImportImage(QuestionImageProtocol.formatMarker(id), alias),
                true
            )
        }

        val image = initial.copy(id = id, sizeBytes = file.length())
        return IngestResult(
            QuestionImportAssetExtractor.ExtractedImportImage(QuestionImageProtocol.formatMarker(id), image),
            false
        )
    }

    fun measureStorage(context: Context): StorageStats {
        val root = File(context.filesDir, "question_assets")
        if (!root.isDirectory) return StorageStats(0, 0, 0)
        var bytes = 0L
        var count = 0
        var dirs = 0
        root.walkTopDown().forEach { file ->
            if (file.isDirectory) {
                if (file != root) dirs++
            } else if (file.isFile && file.extension.lowercase(Locale.ROOT) in setOf("png", "jpg", "jpeg", "webp", "gif", "bmp")) {
                bytes += file.length()
                count++
            }
        }
        return StorageStats(bytes, count, dirs)
    }

    private fun sha256(bytes: ByteArray): ByteArray =
        MessageDigest.getInstance("SHA-256").digest(bytes)

    private class ByteArrayOutputStreamLimited(private val limit: Int) {
        private val data = ArrayList<Byte>(max(1024, limit / 16))
        private var total = 0

        fun write(buffer: ByteArray, offset: Int, length: Int) {
            if (total + length > limit) throw IllegalStateException("Remote image too large")
            for (i in offset until offset + length) data.add(buffer[i])
            total += length
        }

        fun toByteArray(): ByteArray = ByteArray(total) { i -> data[i] }
    }
}
