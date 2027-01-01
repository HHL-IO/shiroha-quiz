package com.yiqiu.shirohaquiz.ui.components

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.yiqiu.shirohaquiz.importer.model.QuestionImage
import java.io.File
import java.net.URLConnection

/** Shares the original, un-cropped question asset through a short-lived app cache URI. */
internal fun shareQuestionImage(context: Context, image: QuestionImage) {
    val source = File(image.localPath)
    require(source.isFile) { "Image file is unavailable" }
    val shareDir = File(context.cacheDir, "shared_question_images").apply { mkdirs() }
    val safeName = safeQuestionImageFileName(image)
    val shared = File(shareDir, "${System.currentTimeMillis()}-$safeName")
    source.inputStream().use { input -> shared.outputStream().use(input::copyTo) }

    val uri = FileProvider.getUriForFile(
        context,
        "${context.packageName}.question-images",
        shared
    )
    val mimeType = URLConnection.guessContentTypeFromName(safeName) ?: "image/*"
    val send = Intent(Intent.ACTION_SEND).apply {
        type = mimeType
        putExtra(Intent.EXTRA_STREAM, uri)
        clipData = android.content.ClipData.newUri(context.contentResolver, safeName, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(send, "分享图片"))
}

/** Saves the original image bytes to Pictures/Shiroha Quiz+ using scoped storage (Android 10+). */
internal fun saveQuestionImageToGallery(context: Context, image: QuestionImage): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return false
    val source = File(image.localPath)
    if (!source.isFile) return false
    val safeName = safeQuestionImageFileName(image)
    val mimeType = URLConnection.guessContentTypeFromName(safeName) ?: "image/png"
    val values = ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME, safeName)
        put(MediaStore.Images.Media.MIME_TYPE, mimeType)
        put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Shiroha Quiz+")
        put(MediaStore.Images.Media.IS_PENDING, 1)
    }
    val resolver = context.contentResolver
    val destination: Uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return false
    return try {
        val output = resolver.openOutputStream(destination) ?: error("Cannot open gallery destination")
        source.inputStream().use { input -> output.use(input::copyTo) }
        resolver.update(
            destination,
            ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) },
            null,
            null
        )
        true
    } catch (_: Exception) {
        resolver.delete(destination, null, null)
        false
    }
}

private fun safeQuestionImageFileName(image: QuestionImage): String {
    val leaf = image.sourceName.substringAfterLast('/').substringAfterLast('\\')
    val safe = buildString(leaf.length) {
        leaf.forEach { ch ->
            append(
                if (ch.isISOControl() || ch in "<>:\"|?*") '_' else ch
            )
        }
    }.trim().trim('.')
    return safe.take(180).ifBlank { "question-image-${image.order}.png" }
}
