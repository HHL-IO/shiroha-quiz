package com.yiqiu.shirohaquiz.ai.variant

import com.yiqiu.shirohaquiz.ai.PromptTask
import com.yiqiu.shirohaquiz.ai.ShirohaAiClient
import com.yiqiu.shirohaquiz.importer.model.Option
import com.yiqiu.shirohaquiz.importer.model.OptionPictures
import com.yiqiu.shirohaquiz.importer.model.Question
import com.yiqiu.shirohaquiz.importer.model.QuestionType
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.UUID

internal object VariantQuestionGenerator {
    suspend fun generateVariants(
        sourceQuestions: List<Question>,
        topicHint: String = "",
        count: Int = 3,
        apiBaseUrl: String,
        apiKey: String,
        modelName: String,
        timeoutSeconds: Int,
        promptOverrides: Map<PromptTask, String>? = null,
        requestJson: suspend (systemPrompt: String, userPayload: String) -> JSONObject = { sys, usr ->
            ShirohaAiClient.requestStructuredJson(apiBaseUrl, apiKey, modelName, sys, usr, timeoutSeconds)
        }
    ): List<Question> {
        require(sourceQuestions.isNotEmpty()) { "缺少参考原题，无法生成变式题。" }
        val targetCount = count.coerceIn(1, 5)
        val anchor = sourceQuestions.first()
        val payload = JSONObject()
            .put("count", targetCount)
            .put("topicHint", topicHint.trim())
            .put(
                "sources",
                JSONArray().apply {
                    sourceQuestions.take(3).forEach { q ->
                        put(
                            JSONObject()
                                .put("type", q.wireType)
                                .put("question", OptionPictures.plain(q.question).take(300))
                                .put(
                                    "options",
                                    JSONArray(q.options.map { "${it.key}. ${OptionPictures.plain(it.text).take(80)}" })
                                )
                                .put("answer", JSONArray(q.answer))
                                .put("analysis", q.analysis.take(200))
                                .put("knowledgePoints", JSONArray(q.knowledgePoints))
                        )
                    }
                }
            )
        val rules = """
你是 Shiroha Quiz+ 的「举一反三」变式题生成助手。
严格要求：
1. 只返回纯 JSON 对象，不要 Markdown 代码块，不要额外解释。
2. 生成恰好 $targetCount 道高质量同类变式题：围绕原题核心考点与易错点换场景/换问法/换干扰项，禁止照抄原题。
3. type 仅允许 "single"、"multiple"、"judge"。
4. single/multiple 必须提供 4 个不重复选项（key 为 A/B/C/D），answer 为选项字母数组（如 ["B"] 或 ["A","C"]）。
5. judge 提供 [{"key":"A","text":"正确"},{"key":"B","text":"错误"}]，answer 为 ["正确"] 或 ["错误"]。
6. 每题必须包含准确清晰的 analysis 解析，说明解题依据与易错点。
7. 返回 JSON 结构：
{
  "questions": [
    {
      "type": "single",
      "question": "题干",
      "options": [{"key":"A","text":"..."},{"key":"B","text":"..."},{"key":"C","text":"..."},{"key":"D","text":"..."}],
      "answer": ["B"],
      "analysis": "简明解析"
    }
  ]
}
""".trim()
        val systemPrompt = if (promptOverrides != null) {
            PromptTask.VARIANT.compose(rules, promptOverrides)
        } else {
            PromptTask.VARIANT.compose(rules)
        }
        val response = requestJson(systemPrompt, payload.toString())
        val parsed = parseVariantQuestions(response, anchor)
        require(parsed.isNotEmpty()) { "AI 返回的变式题格式校验未通过，请重试。" }
        return parsed.take(targetCount)
    }

    internal fun parseVariantQuestions(root: JSONObject, anchor: Question): List<Question> {
        val arr = root.optJSONArray("questions") ?: root.optJSONArray("items") ?: return emptyList()
        val out = mutableListOf<Question>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val stem = obj.optString("question").trim()
            if (stem.isBlank()) continue
            val type = when (obj.optString("type").trim().lowercase(Locale.ROOT)) {
                "multiple", "多选", "多选题" -> QuestionType.MULTIPLE
                "judge", "判断", "判断题", "true_false" -> QuestionType.JUDGE
                "single", "单选", "单选题" -> QuestionType.SINGLE
                else -> continue
            }
            val optionsArr = obj.optJSONArray("options")
            val rawOptions = buildList<Option> {
                if (optionsArr != null) {
                    for (j in 0 until optionsArr.length()) {
                        val optObj = optionsArr.optJSONObject(j) ?: continue
                        val key = optObj.optString("key").trim().uppercase(Locale.ROOT)
                        val text = optObj.optString("text").trim()
                        if (key.length == 1 && key[0] in 'A'..'H' && text.isNotBlank() && none { existing -> existing.key == key }) {
                            add(Option(key, text))
                        }
                    }
                }
            }
            val options = if (type == QuestionType.JUDGE && rawOptions.size < 2) {
                listOf(Option("A", "正确"), Option("B", "错误"))
            } else rawOptions
            if (options.size < 2) continue

            val ansArr = obj.optJSONArray("answer") ?: continue
            val rawAnswers = (0 until ansArr.length())
                .map { ansArr.optString(it).trim() }
                .filter { it.isNotBlank() }
                .distinct()
            if (rawAnswers.isEmpty()) continue

            val optionKeys = options.map { it.key }.toSet()
            val normalizedAnswer = when (type) {
                QuestionType.JUDGE -> {
                    val token = rawAnswers.first().lowercase(Locale.ROOT)
                    when {
                        token in setOf("正确", "对", "true", "√", "a") -> listOf("正确")
                        token in setOf("错误", "错", "false", "×", "b") -> listOf("错误")
                        else -> continue
                    }
                }
                QuestionType.SINGLE -> {
                    val key = rawAnswers.first().uppercase(Locale.ROOT)
                    if (key !in optionKeys) continue
                    listOf(key)
                }
                QuestionType.MULTIPLE -> {
                    val keys = rawAnswers.map { it.uppercase(Locale.ROOT) }.filter { it in optionKeys }.distinct()
                    if (keys.size < 2) continue
                    keys
                }
                else -> continue
            }

            out += Question(
                id = "ai_var_${UUID.randomUUID().toString().replace("-", "").take(12)}",
                number = (i + 1).toString(),
                type = type,
                question = stem,
                options = options,
                answer = normalizedAnswer,
                analysis = obj.optString("analysis").trim(),
                chapterId = anchor.chapterId,
                category = anchor.category,
                knowledgePoints = anchor.knowledgePoints,
                tags = (anchor.tags + "AI变式题").distinct(),
                source = "AI举一反三"
            )
        }
        return out
    }
}
