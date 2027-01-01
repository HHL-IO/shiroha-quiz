package com.yiqiu.shirohaquiz.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.yiqiu.shirohaquiz.importer.assets.QuestionImageAssetManager
import com.yiqiu.shirohaquiz.importer.assets.QuestionImportAssetExtractor
import com.yiqiu.shirohaquiz.importer.model.QuestionImage
import com.yiqiu.shirohaquiz.ui.text.QuestionImageProtocol
import java.io.File

data class EditorPasteResult(
    val updatedText: String,
    val addedImages: List<QuestionImage>,
    val message: String,
    val warning: Boolean
)

/** 编辑区剪贴板粘贴纯逻辑（与导入页同一协议：截图 / data URI / 富文本 HTML → marker + 落盘图片）。 */
object EditorImagePasteSupport {
    fun readSystemClipboard(context: Context): ClipData? = runCatching {
        (context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager)?.primaryClip
    }.getOrNull()

    fun pasteClipboard(
        context: Context,
        targetDir: File,
        currentText: String,
        otherText: String,
        existingImages: List<QuestionImage>,
        clipboard: ClipData? = readSystemClipboard(context)
    ): EditorPasteResult {
        if (clipboard == null || clipboard.itemCount == 0) {
            return EditorPasteResult(currentText, emptyList(), "剪贴板为空，请先复制图片或网页题目内容。", warning = true)
        }
        if (!targetDir.isDirectory) targetDir.mkdirs()

        val existingIds = existingImages.map { it.id }.filter { it.isNotBlank() }
        val combinedText = currentText + "\n" + otherText

        // 1. 系统图片 URI 或纯 data URI 文本
        val imagePayload = findClipboardImageBytes(context, clipboard)
        if (imagePayload != null) {
            val (bytes, sourceName) = imagePayload
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                return EditorPasteResult(currentText, emptyList(), "剪贴板图片数据无效，未能解码。", warning = true)
            }
            val id = QuestionImageProtocol.nextImageId(existingIds, combinedText)
            val saved = saveWithUniqueOrder(targetDir, sourceName, bytes)
            val image = saved.copy(id = id, sourceName = sourceName, order = existingImages.size)
            val marker = QuestionImageProtocol.formatMarker(id)
            val updatedText = appendBlock(currentText, marker)
            return EditorPasteResult(
                updatedText = updatedText,
                addedImages = listOf(image),
                message = "已粘贴图片并插入锚点 $marker，保存后生效。",
                warning = false
            )
        }

        // 2. 网页富文本 HTML
        var htmlText: String? = null
        for (i in 0 until clipboard.itemCount) {
            val item = clipboard.getItemAt(i)
            if (!item.htmlText.isNullOrBlank()) {
                htmlText = item.htmlText
                break
            }
        }
        if (!htmlText.isNullOrBlank() && QuestionImageProtocol.hasRichHtmlStructure(htmlText)) {
            val converted = QuestionImageProtocol.convertRichHtmlToStructuredText(
                htmlText,
                existingIds = existingIds,
                existingText = combinedText
            )
            val added = mutableListOf<QuestionImage>()
            converted.inlineImages.forEach { inline ->
                val bytes = QuestionImageAssetManager.decodeDataUri(inline.src) ?: return@forEach
                val ext = when {
                    inline.src.contains("image/jpeg") || inline.src.contains("image/jpg") -> "jpg"
                    inline.src.contains("image/webp") -> "webp"
                    else -> "png"
                }
                val saved = saveWithUniqueOrder(targetDir, "${inline.alt}.$ext", bytes)
                added += saved.copy(id = inline.id, order = existingImages.size + added.size)
            }
            val updatedText = appendBlock(currentText, converted.text)
            val summary = buildString {
                append("已将富文本插入编辑框：${converted.tableCount} 个表格、${converted.inputCount} 个空位、${added.size} 张图")
                if (converted.pendingImages.isNotEmpty()) {
                    append("；${converted.pendingImages.size} 张外链图未抓取，对应占位标记需截图粘贴补全或手动删除")
                } else {
                    append("。保存后生效")
                }
            }
            return EditorPasteResult(updatedText, added, summary, warning = converted.pendingImages.isNotEmpty())
        }

        return EditorPasteResult(
            currentText,
            emptyList(),
            "剪贴板中没有图片或网页富文本；普通文字可直接长按输入框使用系统粘贴。",
            warning = true
        )
    }

    private fun findClipboardImageBytes(context: Context, clip: ClipData): Pair<ByteArray, String>? {
        for (i in 0 until clip.itemCount) {
            val item = clip.getItemAt(i)
            val uri = item.uri
            if (uri != null) {
                val mime = runCatching { context.contentResolver.getType(uri) }.getOrNull().orEmpty()
                if (mime.startsWith("image/")) {
                    val bytes = runCatching {
                        context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    }.getOrNull()
                    if (bytes != null && bytes.isNotEmpty()) return bytes to "paste_image_${i + 1}.png"
                }
            }
            val text = item.text?.toString()?.trim().orEmpty()
            if (text.startsWith("data:image/", ignoreCase = true)) {
                val bytes = QuestionImageAssetManager.decodeDataUri(text)
                if (bytes != null) return bytes to "paste_data_uri_${i + 1}.png"
            }
        }
        return null
    }

    private fun saveWithUniqueOrder(targetDir: File, sourceName: String, bytes: ByteArray): QuestionImage {
        val pattern = Regex("""^img_(\d+)\.[^.]+$""")
        val existingNums = targetDir.listFiles()?.mapNotNull { file ->
            pattern.matchEntire(file.name)?.groupValues?.get(1)?.toIntOrNull()
        }?.toSet() ?: emptySet()
        var order = (existingNums.maxOrNull() ?: 0) + 1
        while (existingNums.contains(order)) order++
        return QuestionImportAssetExtractor.saveQuestionImage(targetDir, sourceName, order, bytes)
    }

    private fun appendBlock(base: String, addition: String): String {
        if (addition.isBlank()) return base
        return if (base.isBlank()) addition.trim() else base.trimEnd() + "\n" + addition.trim()
    }
}

@Composable
internal fun EditorPasteButton(
    fieldLabel: String,
    tag: String,
    onPaste: () -> EditorPasteResult,
    onResult: (EditorPasteResult) -> Unit,
    modifier: Modifier = Modifier
) {
    TextButton(
        onClick = { onResult(onPaste()) },
        modifier = modifier
            .heightIn(min = 34.dp)
            .testTag(tag)
            .semantics { contentDescription = "粘贴图片或富文本到$fieldLabel" }
    ) {
        Text("粘贴图片/富文本到$fieldLabel", style = MaterialTheme.typography.labelMedium)
    }
}
