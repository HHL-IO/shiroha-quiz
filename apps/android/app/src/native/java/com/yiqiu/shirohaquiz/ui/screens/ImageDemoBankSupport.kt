package com.yiqiu.shirohaquiz.ui.screens

import android.content.Context
import com.yiqiu.shirohaquiz.state.QuizBank
import com.yiqiu.shirohaquiz.state.QuizRepository
import org.json.JSONObject
import java.io.IOException

internal const val IMAGE_DEMO_GROUP_NAME = "内置图文测试"
internal const val IMAGE_DEMO_FALLBACK_TITLE = "图文与表格适配测试题库"
internal const val IMAGE_DEMO_ASSET_PATH = "image-demo/plus-image-demo.json"
internal const val IMAGE_DEMO_QUESTION_COUNT = 5

/**
 * 一键加载内置图文适配测试题库（与 Web `plus-image-demo.json` 同源）。
 *
 * - 图片以 data URI 内嵌在 JSON 中，由 `importBank` 统一落盘到 `question_assets` 并保留 `[[SHIROHA_IMAGE:id]]` 原位 marker；
 * - 重复点击按「分组 + 题库名」复用已导入题库，不产生重复题库，并保留原有学习进度；
 * - [startPractice] 为 true 时立即按固定题序开启练习会话（方便直接验收原位图、解析图隔离与三态对照）。
 */
internal fun loadImageDemoBank(context: Context, startPractice: Boolean = true): QuizBank? {
    val raw = try {
        context.assets.open(IMAGE_DEMO_ASSET_PATH).bufferedReader().use { it.readText() }
    } catch (_: IOException) {
        return null
    }
    val title = runCatching {
        JSONObject(raw).optJSONObject("meta")?.optString("title").orEmpty()
    }.getOrDefault("").ifBlank { IMAGE_DEMO_FALLBACK_TITLE }

    val existing = QuizRepository.banks.firstOrNull {
        it.groupName == IMAGE_DEMO_GROUP_NAME && it.name == title
    }
    val bank = existing ?: run {
        val fixture = QuizRepository.parseImportJsonBank(raw) ?: return null
        if (fixture.questions.size != IMAGE_DEMO_QUESTION_COUNT) return null
        QuizRepository.importBank(context, title, fixture.questions, IMAGE_DEMO_GROUP_NAME)
        QuizRepository.banks.firstOrNull {
            it.groupName == IMAGE_DEMO_GROUP_NAME && it.name == title
        } ?: return null
    }

    QuizRepository.setActiveBank(context, bank.id)
    if (startPractice) {
        val started = QuizRepository.startPracticeSession(
            questionCount = bank.questions.size,
            allowedTypes = bank.questions.map { it.type }.toSet(),
            sourceQuestions = bank.questions,
            sourceLabel = bank.name,
            randomize = false
        )
        if (!started) return null
    }
    return bank
}
