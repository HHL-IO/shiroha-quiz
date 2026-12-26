package com.yiqiu.shirohaquiz.ai

import android.content.Context
import com.yiqiu.shirohaquiz.ai.variant.VariantQuestionGenerator
import com.yiqiu.shirohaquiz.importer.model.Option
import com.yiqiu.shirohaquiz.importer.model.Question
import com.yiqiu.shirohaquiz.importer.model.QuestionType
import com.yiqiu.shirohaquiz.state.QuizBank
import com.yiqiu.shirohaquiz.state.QuizRepository
import kotlinx.coroutines.test.runTest
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class VariantQuestionGeneratorTest {
    @Test
    fun generateVariants_validatesOptionsAnswersAndInheritsMetadata() = runTest {
        val anchor = Question(
            id = "src_1",
            number = "1",
            type = QuestionType.SINGLE,
            question = "TCP 首次握手标志位是？",
            options = listOf(Option("A", "SYN"), Option("B", "FIN")),
            answer = listOf("A"),
            chapterId = "ch_net",
            category = "传输层",
            knowledgePoints = listOf("TCP三次握手")
        )
        val fakeJson = JSONObject().put(
            "questions",
            JSONArray()
                // Valid single choice
                .put(
                    JSONObject()
                        .put("type", "single")
                        .put("question", "TCP 四次挥手中发起断开方发送的标志位是？")
                        .put(
                            "options",
                            JSONArray()
                                .put(JSONObject().put("key", "A").put("text", "SYN"))
                                .put(JSONObject().put("key", "B").put("text", "FIN"))
                                .put(JSONObject().put("key", "C").put("text", "RST"))
                                .put(JSONObject().put("key", "D").put("text", "PSH"))
                        )
                        .put("answer", JSONArray(listOf("B")))
                        .put("analysis", "FIN 表示请求关闭连接。")
                )
                // Invalid (answer key Z does not exist) — must be filtered out
                .put(
                    JSONObject()
                        .put("type", "single")
                        .put("question", "坏题")
                        .put("options", JSONArray().put(JSONObject().put("key", "A").put("text", "a")).put(JSONObject().put("key", "B").put("text", "b")))
                        .put("answer", JSONArray(listOf("Z")))
                )
                // Valid judge question
                .put(
                    JSONObject()
                        .put("type", "judge")
                        .put("question", "TCP 断开连接需要四次挥手。")
                        .put("answer", JSONArray(listOf("正确")))
                        .put("analysis", "全双工需要双方分别关闭。")
                )
        )

        val variants = VariantQuestionGenerator.generateVariants(
            sourceQuestions = listOf(anchor),
            topicHint = "TCP协议",
            count = 3,
            apiBaseUrl = "https://example.com",
            apiKey = "sk-test",
            modelName = "m",
            timeoutSeconds = 30,
            promptOverrides = emptyMap(),
            requestJson = { _, _ -> fakeJson }
        )
        assertEquals(2, variants.size)
        assertEquals("ch_net", variants.first().chapterId)
        assertTrue("AI变式题" in variants.first().tags)
        assertEquals(listOf("正确"), variants.last().answer)

        val context: Context = RuntimeEnvironment.getApplication()
        context.getSharedPreferences("shiroha_quiz_native", Context.MODE_PRIVATE).edit().clear().commit()
        QuizRepository.init(context)
        QuizRepository.banks.clear()
        QuizRepository.banks.add(QuizBank("b1", "网络", listOf(anchor)))
        val added = QuizRepository.appendQuestionsToBank(context, "b1", variants)
        assertEquals(2, added)
        assertEquals(3, QuizRepository.banks.single().questions.size)
    }
}
