package com.yiqiu.shirohaquiz.importer.assets

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import com.yiqiu.shirohaquiz.importer.model.QuestionImage
import com.yiqiu.shirohaquiz.ui.text.QuestionImageProtocol
import java.io.ByteArrayOutputStream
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
    private const val REMOTE_TIMEOUT_MS = 6_000
    private const val MAX_REMOTE_REDIRECTS = 3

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

    data class VisionPayloadImage(
        val mimeType: String,
        val base64Data: String,
        val width: Int,
        val height: Int
    )

    /** 将本地图片按 EXIF 校正并压缩为适合 Vision 多模态请求的 JPEG Base64 载荷。 */
    fun prepareVisionPayloadImage(
        bytes: ByteArray,
        maxLongEdge: Int = 1600,
        maxBytes: Int = 800 * 1024
    ): VisionPayloadImage? {
        if (bytes.isEmpty()) return null
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            val rawW = bounds.outWidth
            val rawH = bounds.outHeight
            if (rawW <= 0 || rawH <= 0) return null

            var sampleSize = 1
            val rawLong = max(rawW, rawH)
            while (rawLong / sampleSize > maxLongEdge * 2) {
                sampleSize *= 2
            }

            val rawDecoded = BitmapFactory.decodeByteArray(
                bytes,
                0,
                bytes.size,
                BitmapFactory.Options().apply { inSampleSize = sampleSize }
            ) ?: return null

            val orientationMatrix = exifOrientationMatrix(bytes)
            val oriented = if (orientationMatrix != null) {
                Bitmap.createBitmap(rawDecoded, 0, 0, rawDecoded.width, rawDecoded.height, orientationMatrix, true)
                    .also { if (it !== rawDecoded) rawDecoded.recycle() }
            } else {
                rawDecoded
            }

            val currentLong = max(oriented.width, oriented.height)
            val scaled = if (currentLong > maxLongEdge) {
                val scale = maxLongEdge.toFloat() / currentLong.toFloat()
                val targetW = max(1, (oriented.width * scale).toInt())
                val targetH = max(1, (oriented.height * scale).toInt())
                Bitmap.createScaledBitmap(oriented, targetW, targetH, true)
                    .also { if (it !== oriented) oriented.recycle() }
            } else {
                oriented
            }

            try {
                val qualities = intArrayOf(85, 72, 60, 48)
                var bestBytes: ByteArray? = null
                for (quality in qualities) {
                    val out = ByteArrayOutputStream()
                    scaled.compress(Bitmap.CompressFormat.JPEG, quality, out)
                    val candidate = out.toByteArray()
                    bestBytes = candidate
                    if (candidate.size <= maxBytes) break
                }
                val encodedBytes = bestBytes?.takeIf { it.isNotEmpty() } ?: return null
                VisionPayloadImage(
                    mimeType = "image/jpeg",
                    base64Data = android.util.Base64.encodeToString(encodedBytes, android.util.Base64.NO_WRAP),
                    width = scaled.width,
                    height = scaled.height
                )
            } finally {
                scaled.recycle()
            }
        }.getOrNull()
    }

    private fun exifOrientationMatrix(bytes: ByteArray): Matrix? {
        val orientation = runCatching {
            ExifInterface(bytes.inputStream()).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
        return when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> Matrix().apply { postRotate(90f) }
            ExifInterface.ORIENTATION_ROTATE_180 -> Matrix().apply { postRotate(180f) }
            ExifInterface.ORIENTATION_ROTATE_270 -> Matrix().apply { postRotate(270f) }
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> Matrix().apply { preScale(-1f, 1f) }
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> Matrix().apply { preScale(1f, -1f) }
            ExifInterface.ORIENTATION_TRANSPOSE -> Matrix().apply {
                postRotate(90f)
                preScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> Matrix().apply {
                postRotate(270f)
                preScale(-1f, 1f)
            }
            else -> null
        }
    }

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

    /** 仅在用户显式开启外链抓取时调用；不做登录态请求、严格超时、限制重定向与体积，并校验图片魔数。 */
    fun fetchRemoteImage(src: String): ByteArray? {
        var currentUrl = src.trim()
        if (!isAllowedRemoteUrl(currentUrl)) return null
        return runCatching {
            var redirects = 0
            while (true) {
                val conn = URL(currentUrl).openConnection() as HttpURLConnection
                conn.connectTimeout = REMOTE_TIMEOUT_MS
                conn.readTimeout = REMOTE_TIMEOUT_MS
                conn.instanceFollowRedirects = false
                conn.requestMethod = "GET"
                conn.setRequestProperty(
                    "User-Agent",
                    "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Mobile Safari/537.36"
                )
                conn.setRequestProperty("Accept", "image/*,*/*;q=0.8")
                try {
                    val code = conn.responseCode
                    if (code in setOf(301, 302, 303, 307, 308)) {
                        if (redirects >= MAX_REMOTE_REDIRECTS) return null
                        val location = conn.getHeaderField("Location")?.trim().orEmpty()
                        if (location.isEmpty()) return null
                        val nextUrl = URL(URL(currentUrl), location).toString()
                        if (!isAllowedRemoteUrl(nextUrl)) return null
                        currentUrl = nextUrl
                        redirects++
                        continue
                    }
                    if (code != HttpURLConnection.HTTP_OK) return null
                    val mime = conn.contentType?.substringBefore(';')?.trim()?.lowercase(Locale.ROOT).orEmpty()
                    if (mime == "image/svg+xml") return null
                    val mimeAllowed = mime.isEmpty() || mime == "application/octet-stream" || mime.startsWith("image/")
                    if (!mimeAllowed) return null
                    val declared = conn.contentLengthLong
                    if (declared > MAX_REMOTE_BYTES) return null
                    val bytes = conn.inputStream.use { stream ->
                        val buffer = ByteArrayOutputStreamLimited(MAX_REMOTE_BYTES)
                        val chunk = ByteArray(8192)
                        while (true) {
                            val read = stream.read(chunk)
                            if (read <= 0) break
                            buffer.write(chunk, 0, read)
                        }
                        buffer.toByteArray()
                    }
                    return bytes.takeIf { it.isNotEmpty() && hasSupportedImageMagic(it) }
                } finally {
                    conn.disconnect()
                }
            }
            @Suppress("UNREACHABLE_CODE")
            null
        }.getOrNull()
    }

    private fun isAllowedRemoteUrl(url: String): Boolean {
        val lower = url.trim().lowercase(Locale.ROOT)
        return lower.startsWith("https://") || lower.startsWith("http://")
    }

    private fun hasSupportedImageMagic(bytes: ByteArray): Boolean {
        if (bytes.size >= 8 &&
            bytes[0] == 0x89.toByte() && bytes[1] == 0x50.toByte() && bytes[2] == 0x4E.toByte() && bytes[3] == 0x47.toByte() &&
            bytes[4] == 0x0D.toByte() && bytes[5] == 0x0A.toByte() && bytes[6] == 0x1A.toByte() && bytes[7] == 0x0A.toByte()
        ) return true // PNG
        if (bytes.size >= 3 &&
            bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte() && bytes[2] == 0xFF.toByte()
        ) return true // JPEG
        if (bytes.size >= 6 &&
            bytes[0] == 'G'.code.toByte() && bytes[1] == 'I'.code.toByte() && bytes[2] == 'F'.code.toByte() &&
            bytes[3] == '8'.code.toByte() && (bytes[4] == '7'.code.toByte() || bytes[4] == '9'.code.toByte()) &&
            bytes[5] == 'a'.code.toByte()
        ) return true // GIF
        if (bytes.size >= 12 &&
            bytes[0] == 'R'.code.toByte() && bytes[1] == 'I'.code.toByte() && bytes[2] == 'F'.code.toByte() && bytes[3] == 'F'.code.toByte() &&
            bytes[8] == 'W'.code.toByte() && bytes[9] == 'E'.code.toByte() && bytes[10] == 'B'.code.toByte() && bytes[11] == 'P'.code.toByte()
        ) return true // WEBP
        if (bytes.size >= 2 && bytes[0] == 'B'.code.toByte() && bytes[1] == 'M'.code.toByte()) return true // BMP
        return false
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
