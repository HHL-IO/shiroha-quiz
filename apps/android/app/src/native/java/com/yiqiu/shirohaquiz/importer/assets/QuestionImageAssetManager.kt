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

    data class OrphanScanResult(
        val orphanCount: Int,
        val reclaimableBytes: Long,
        val totalImageCount: Int
    )

    data class OrphanCleanupResult(
        val deletedCount: Int,
        val reclaimedBytes: Long,
        val removedDirCount: Int
    )

    private val imageExtensions = setOf("png", "jpg", "jpeg", "webp", "gif", "bmp")
    private val draftPathProviders =
        java.util.Collections.synchronizedMap(java.util.WeakHashMap<Any, () -> Set<String>>())

    /** 登记内存中未保存草稿的图片路径来源（弱引用持有 owner，避免泄漏页面草稿对象）。 */
    fun registerDraftPathProvider(owner: Any, provider: () -> Set<String>) {
        synchronized(draftPathProviders) {
            draftPathProviders[owner] = provider
        }
    }

    fun unregisterDraftPathProvider(owner: Any) {
        synchronized(draftPathProviders) {
            draftPathProviders.remove(owner)
        }
    }

    fun activeDraftImagePaths(): Set<String> = synchronized(draftPathProviders) {
        draftPathProviders.values.flatMap { provider ->
            runCatching { provider() }.getOrDefault(emptySet())
        }.toSet()
    }

    private fun isProtectedOrReferenced(
        file: File,
        rootDir: File,
        corpusNormalized: String,
        protectedPaths: Set<String>,
        minAgeMs: Long,
        nowMs: Long
    ): Boolean {
        if (minAgeMs > 0 && nowMs - file.lastModified() < minAgeMs) return true
        val absPath = file.absolutePath.replace('\\', '/')
        val canonicalPath = runCatching { file.canonicalPath.replace('\\', '/') }.getOrDefault(absPath)
        val relPath = runCatching {
            file.relativeTo(rootDir.parentFile ?: rootDir).path.replace('\\', '/')
        }.getOrDefault(file.name)
        for (p in protectedPaths) {
            val np = p.replace('\\', '/')
            if (np == absPath || np == canonicalPath || np == relPath || np.endsWith("/$relPath")) return true
        }
        if (absPath.isNotBlank() && corpusNormalized.contains(absPath)) return true
        if (canonicalPath.isNotBlank() && corpusNormalized.contains(canonicalPath)) return true
        if (relPath.isNotBlank() && corpusNormalized.contains(relPath)) return true
        return false
    }

    private fun orphanCandidates(
        rootDir: File,
        referenceCorpus: String,
        protectedPaths: Set<String>,
        minAgeMs: Long,
        nowMs: Long
    ): List<File> {
        if (!rootDir.isDirectory) return emptyList()
        val corpus = referenceCorpus.replace('\\', '/')
        return rootDir.walkTopDown()
            .filter { file ->
                file.isFile && file.extension.lowercase(Locale.ROOT) in imageExtensions &&
                    !isProtectedOrReferenced(file, rootDir, corpus, protectedPaths, minAgeMs, nowMs)
            }
            .toList()
    }

    fun scanOrphanFiles(
        rootDir: File,
        referenceCorpus: String,
        protectedPaths: Set<String> = emptySet(),
        minAgeMs: Long = 0L,
        nowMs: Long = System.currentTimeMillis()
    ): OrphanScanResult {
        val orphans = orphanCandidates(rootDir, referenceCorpus, protectedPaths, minAgeMs, nowMs)
        val totalCount = if (!rootDir.isDirectory) 0 else rootDir.walkTopDown().count {
            it.isFile && it.extension.lowercase(Locale.ROOT) in imageExtensions
        }
        return OrphanScanResult(orphans.size, orphans.sumOf { it.length() }, totalCount)
    }

    fun cleanupOrphanFiles(
        rootDir: File,
        referenceCorpus: String,
        protectedPaths: Set<String> = emptySet(),
        minAgeMs: Long = 0L,
        nowMs: Long = System.currentTimeMillis()
    ): OrphanCleanupResult {
        val orphans = orphanCandidates(rootDir, referenceCorpus, protectedPaths, minAgeMs, nowMs)
        var deleted = 0
        var reclaimed = 0L
        orphans.forEach { file ->
            val size = file.length()
            if (file.delete()) {
                deleted++
                reclaimed += size
            }
        }
        var removedDirs = 0
        if (rootDir.isDirectory) {
            val emptyDirs = rootDir.walkBottomUp().filter {
                it.isDirectory && it != rootDir && it.listFiles()?.isEmpty() == true
            }.toList()
            emptyDirs.forEach { if (it.delete()) removedDirs++ }
        }
        return OrphanCleanupResult(deleted, reclaimed, removedDirs)
    }

    fun questionAssetsRoot(context: Context): File = File(context.filesDir, "question_assets")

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
