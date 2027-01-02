package com.yiqiu.shirohaquiz.ai

import kotlinx.coroutines.launch
import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import okio.buffer
import okio.source
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class ShirohaAiClientLocalTest {
    @Test fun bankAnalysisUsesStableIdsAndRejectsDuplicateOrUnknownItems() {
        val expected = setOf("q1", "q2", "q3")
        val ordered = ShirohaAiClient.parseAnalysisSuggestions(
            """{"items":[{"questionId":"q2","analysis":"second"},{"questionId":"q1","analysis":"first"}]}""",
            expected
        ).associate { it.questionId to it.analysis }
        assertEquals(mapOf("q1" to "first", "q2" to "second"), ordered)
        for (id in listOf("q1", "outside", "")) {
            val response = """{"items":[{"questionId":"q1","analysis":"first"},{"questionId":"$id","analysis":"invalid"}]}"""
            assertThrows(IllegalStateException::class.java) {
                ShirohaAiClient.parseAnalysisSuggestions(response, expected)
            }
        }
    }

    @Test fun realChatCompletionWithoutKeyUsesLocalEndpoint() {
        localRequest { url -> ShirohaAiClient.testConnection(url, "", "fake-local") }
    }

    @Test fun modelListParsingSupportsOpenAiAndOllamaShapes() {
        assertEquals(
            listOf("deepseek-chat", "qwen3:8b"),
            ShirohaAiClient.parseModelIds("""{"object":"list","data":[{"id":"qwen3:8b"},{"id":"deepseek-chat"},{"id":"qwen3:8b"}]}""")
        )
        assertEquals(listOf("llama3:8b"), ShirohaAiClient.parseModelIds("""{"models":[{"name":"llama3:8b"}]}"""))
        assertEquals(listOf("a", "b"), ShirohaAiClient.parseModelIds("""["b",{"model":"a"},"b"]"""))
        assertEquals(emptyList<String>(), ShirohaAiClient.parseModelIds("{}"))
    }

    @Test fun cancelledProviderCannotPublishModels() = kotlinx.coroutines.runBlocking {
        ServerSocket(0, 1, InetAddress.getByName("127.0.0.1")).use { server ->
            server.soTimeout = 5000
            var visible = listOf<String>()
            val old = launch(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) {
                visible = ShirohaAiClient.fetchModels("http://127.0.0.1:" + server.localPort, "", 15)
            }
            server.accept().use { socket ->
                socket.soTimeout = 5000
                val input = socket.getInputStream().bufferedReader()
                while (!input.readLine().isNullOrEmpty()) { /* read headers */ }
                old.cancel()
                visible = listOf("new")
                old.join()
                assertEquals(-1, input.read())
                assertEquals(listOf("new"), visible)
            }
        }
    }

    @Test fun realModelListRequestUsesGetAndBearerKey() {
        val executor = Executors.newSingleThreadExecutor()
        try {
            ServerSocket(0, 1, InetAddress.getByName("127.0.0.1")).use { server ->
                server.soTimeout = 5000
                val received = executor.submit<List<String>> {
                    server.accept().use { socket ->
                        socket.soTimeout = 5000
                        val reader = socket.getInputStream().source().buffer()
                        val headers = mutableListOf<String>()
                        while (true) {
                            val line = reader.readUtf8LineStrict()
                            if (line.isEmpty()) break
                            headers += line
                        }
                        val response = """{"object":"list","data":[{"id":"qwen3:8b"},{"id":"deepseek-chat"}]}""".toByteArray()
                        socket.getOutputStream().apply {
                            write("HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nContent-Length: ${response.size}\r\nConnection: close\r\n\r\n".toByteArray())
                            write(response)
                            flush()
                        }
                        headers
                    }
                }
                val models = ShirohaAiClient.listModels("http://127.0.0.1:${server.localPort}", "test-key", 15,
                    headers = mapOf("X-Api-Key" to "{{api_key}}", "x-opencode-session" to "{{session_id}}"))
                assertEquals(listOf("deepseek-chat", "qwen3:8b"), models)
                val headers = received.get(5, TimeUnit.SECONDS)
                assertEquals("GET /v1/models HTTP/1.1", headers.first())
                assertTrue(headers.any { it.equals("X-Api-Key: test-key", ignoreCase = true) })
                assertTrue(headers.any { it.startsWith("x-opencode-session: ", true) && !it.contains("{{") })
                assertTrue(headers.any { it.equals("Authorization: Bearer test-key", ignoreCase = true) })
            }
        } finally { executor.shutdownNow() }
    }

    @Test fun conceptRequestKeepsAnswerPrivateUntilSubmission() {
        val question = com.yiqiu.shirohaquiz.importer.model.Question(
            type = com.yiqiu.shirohaquiz.importer.model.QuestionType.SINGLE,
            question = "材料", answer = listOf("B"), analysis = "标准解析")
        for (submitted in listOf(false, true)) {
            val body = localRequest { url ->
                ShirohaAiClient.askConcept(url, "", "fake-local", 15, question, submitted, "", "说明",
                    "通俗", "用实例解释")
            }
            val messages = body.getJSONArray("messages")
            val system = messages.getJSONObject(0).getString("content")
            val payload = JSONObject(messages.getJSONObject(1).getString("content"))
            assertTrue(system.contains("生活中的例子"))
            assertEquals(!submitted, system.contains("不透露答案"))
            assertEquals("用实例解释", payload.getString("表达偏好"))
            assertEquals(submitted, payload.has("答案"))
            assertEquals(submitted, payload.has("解析"))
        }
    }

    @Test fun visionImportSendsMultimodalContentAndParsesJsonOrPlainTextFallback() {
        val img = VisionImportImage(
            mimeType = "image/jpeg",
            base64Data = "QUJD",
            markerId = "img_0001",
            fileName = "exam.jpg"
        )
        val body = localRequestWithReply("""{"choices":[{"message":{"content":"{\"text\":\"1. 如图 [[SHIROHA_IMAGE:img_0001]]\\nA. 甲\\nB. 乙\",\"hasDiagram\":true,\"notes\":[\"请核对答案\"]}"}}]}""") { url ->
            val res = ShirohaAiClient.recognizeQuestionsFromImages(url, "", "gpt-4o-mini", listOf(img), 15)
            assertTrue(res.text.contains("[[SHIROHA_IMAGE:img_0001]]"))
            assertTrue(res.hasDiagram)
            assertEquals(listOf("请核对答案"), res.notes)
            "ok"
        }
        val contentArray = body.getJSONArray("messages").getJSONObject(1).getJSONArray("content")
        assertEquals(2, contentArray.length())
        assertEquals("text", contentArray.getJSONObject(0).getString("type"))
        assertTrue(contentArray.getJSONObject(0).getString("text").contains("[[SHIROHA_IMAGE:img_0001]]"))
        val imagePart = contentArray.getJSONObject(1)
        assertEquals("image_url", imagePart.getString("type"))
        assertEquals("data:image/jpeg;base64,QUJD", imagePart.getJSONObject("image_url").getString("url"))

        val fallback = ShirohaAiClient.parseVisionImportResult("```\n1. 兜底题干\nA. 一\nB. 二\n```")
        assertTrue(fallback.text.contains("1. 兜底题干"))
        assertTrue(fallback.notes.isNotEmpty())
    }

    @Test fun visionImportValidatesImageCountBounds() {
        assertThrows(IllegalStateException::class.java) {
            ShirohaAiClient.recognizeQuestionsFromImages("http://127.0.0.1:9999", "", "vision", emptyList(), 15)
        }
        val seven = (1..7).map { VisionImportImage("image/jpeg", "QUJD", "img_000$it") }
        assertThrows(IllegalStateException::class.java) {
            ShirohaAiClient.recognizeQuestionsFromImages("http://127.0.0.1:9999", "", "vision", seven, 15)
        }
    }

    private fun localRequest(call: (String) -> String): JSONObject =
        localRequestWithReply("""{"choices":[{"message":{"content":"connected"}}]}""", call)

    private fun localRequestWithReply(replyJson: String, call: (String) -> String): JSONObject {
        val executor = Executors.newSingleThreadExecutor()
        try {
            ServerSocket(0, 1, InetAddress.getByName("127.0.0.1")).use { server ->
                server.soTimeout = 5000
                val received = executor.submit<Pair<List<String>, String>> {
                    server.accept().use { socket ->
                        socket.soTimeout = 5000
                        val reader = socket.getInputStream().source().buffer()
                        val headers = mutableListOf<String>()
                        while (true) {
                            val line = reader.readUtf8LineStrict()
                            if (line.isEmpty()) break
                            headers += line
                        }
                        val length = headers.first { it.startsWith("Content-Length:", true) }.substringAfter(':').trim().toInt()
                        val body = reader.readUtf8(length.toLong())
                        val response = replyJson.toByteArray()
                        socket.getOutputStream().apply {
                            write("HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nContent-Length: ${response.size}\r\nConnection: close\r\n\r\n".toByteArray())
                            write(response)
                            flush()
                        }
                        headers to body
                    }
                }
                val result = call("http://127.0.0.1:${server.localPort}")
                assertTrue(result.isNotBlank())
                val (headers, body) = received.get(5, TimeUnit.SECONDS)
                assertEquals("POST /v1/chat/completions HTTP/1.1", headers.first())
                assertFalse(headers.any { it.startsWith("Authorization:", true) })
                assertTrue(JSONObject(body).getString("model").isNotBlank())
                return JSONObject(body)
            }
        } finally { executor.shutdownNow() }
    }
}
