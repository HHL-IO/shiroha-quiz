package com.yiqiu.shirohaquiz.ai

import com.yiqiu.shirohaquiz.importer.assets.QuestionImageMarker
import com.yiqiu.shirohaquiz.importer.model.Question
import java.util.Locale

internal object AiImageMarkerGuard {
    private val questionStartRegex = Regex(
        """^(?:第\s*)?(\d{1,6})\s*(?:题)?[.．、:：）)]|^[【\[](\d{1,6})[】\]]"""
    )

    internal data class RefactorMarkerRestoreResult(
        val questions: List<Question>,
        val restoredNotes: List<String>,
        val unresolvedMarkerIds: List<String>
    )

    private data class ExpectedMarker(
        val id: String,
        val marker: String,
        val questionNumber: String,
        val intoAnalysis: Boolean
    )

    fun extractMarkers(text: String): List<Pair<String, String>> {
        if (text.isBlank()) return emptyList()
        return QuestionImageMarker.rangesIn(text).mapNotNull { range ->
            val raw = text.substring(range)
            val id = QuestionImageMarker.markerId(raw)?.trim().orEmpty()
            if (id.isEmpty()) null else id to raw
        }
    }

    fun preserveFieldMarkers(originalText: String, rewrittenText: String): String {
        val originalMarkers = extractMarkers(originalText)
        if (originalMarkers.isEmpty()) return rewrittenText
        val existingIds = extractMarkers(rewrittenText)
            .map { it.first.lowercase(Locale.ROOT) }
            .toMutableSet()
        val missing = mutableListOf<String>()
        originalMarkers.forEach { (id, marker) ->
            val key = id.lowercase(Locale.ROOT)
            if (existingIds.add(key)) {
                missing += marker
            }
        }
        return appendMarkers(rewrittenText, missing)
    }

    fun preserveQuestionMarkers(original: Question, updated: Question): Question {
        val globalIds = buildSet {
            addAll(extractMarkers(updated.question).map { it.first.lowercase(Locale.ROOT) })
            addAll(extractMarkers(updated.analysis).map { it.first.lowercase(Locale.ROOT) })
            updated.options.forEach { option ->
                addAll(extractMarkers(option.text).map { it.first.lowercase(Locale.ROOT) })
            }
        }.toMutableSet()

        var nextQuestion = updated.question
        var nextAnalysis = updated.analysis
        val nextOptions = updated.options.toMutableList()

        val missingStem = mutableListOf<String>()
        extractMarkers(original.question).forEach { (id, marker) ->
            if (globalIds.add(id.lowercase(Locale.ROOT))) {
                missingStem += marker
            }
        }
        if (missingStem.isNotEmpty()) {
            nextQuestion = appendMarkers(nextQuestion, missingStem)
        }

        val missingAnalysis = mutableListOf<String>()
        extractMarkers(original.analysis).forEach { (id, marker) ->
            if (globalIds.add(id.lowercase(Locale.ROOT))) {
                missingAnalysis += marker
            }
        }
        if (missingAnalysis.isNotEmpty()) {
            nextAnalysis = appendMarkers(nextAnalysis, missingAnalysis)
        }

        val fallbackStemFromOptions = mutableListOf<String>()
        original.options.forEach { originalOption ->
            val missingForOption = mutableListOf<String>()
            extractMarkers(originalOption.text).forEach { (id, marker) ->
                if (globalIds.add(id.lowercase(Locale.ROOT))) {
                    missingForOption += marker
                }
            }
            if (missingForOption.isNotEmpty()) {
                val targetIdx = nextOptions.indexOfFirst { it.key.equals(originalOption.key, ignoreCase = true) }
                if (targetIdx >= 0) {
                    val existing = nextOptions[targetIdx]
                    nextOptions[targetIdx] = existing.copy(
                        text = appendMarkers(existing.text, missingForOption)
                    )
                } else {
                    fallbackStemFromOptions += missingForOption
                }
            }
        }
        if (fallbackStemFromOptions.isNotEmpty()) {
            nextQuestion = appendMarkers(nextQuestion, fallbackStemFromOptions)
        }

        return updated.copy(
            question = nextQuestion,
            options = nextOptions,
            analysis = nextAnalysis,
            images = updated.images.ifEmpty { original.images }
        )
    }

    fun restoreMissingRefactorMarkers(
        sourceText: String,
        answerText: String,
        outputQuestions: List<Question>
    ): RefactorMarkerRestoreResult {
        val expected = mutableListOf<ExpectedMarker>()
        val seenExpectedIds = mutableSetOf<String>()

        fun scan(text: String, intoAnalysis: Boolean) {
            if (text.isBlank()) return
            var currentNumber = ""
            text.lineSequence().forEach { line ->
                val match = questionStartRegex.find(line.trimStart())
                if (match != null) {
                    currentNumber = match.groupValues.drop(1).firstOrNull { it.isNotEmpty() }.orEmpty()
                }
                extractMarkers(line).forEach { (id, marker) ->
                    val key = id.lowercase(Locale.ROOT)
                    if (seenExpectedIds.add(key)) {
                        expected += ExpectedMarker(
                            id = id,
                            marker = marker,
                            questionNumber = currentNumber,
                            intoAnalysis = intoAnalysis
                        )
                    }
                }
            }
        }

        scan(sourceText, intoAnalysis = false)
        scan(answerText, intoAnalysis = true)

        if (expected.isEmpty()) {
            return RefactorMarkerRestoreResult(outputQuestions, emptyList(), emptyList())
        }

        val presentIds = outputQuestions.flatMap { q ->
            extractMarkers(q.question).map { it.first.lowercase(Locale.ROOT) } +
                extractMarkers(q.analysis).map { it.first.lowercase(Locale.ROOT) } +
                q.options.flatMap { opt -> extractMarkers(opt.text).map { it.first.lowercase(Locale.ROOT) } }
        }.toMutableSet()

        val nextQuestions = outputQuestions.toMutableList()
        val restoredNotes = mutableListOf<String>()
        val unresolved = mutableListOf<String>()

        expected.forEach { item ->
            val key = item.id.lowercase(Locale.ROOT)
            if (key in presentIds) return@forEach

            val targetIndex = findUniqueQuestionIndex(nextQuestions, item.questionNumber)
            if (targetIndex != null) {
                val target = nextQuestions[targetIndex]
                nextQuestions[targetIndex] = if (item.intoAnalysis) {
                    target.copy(analysis = appendMarkers(target.analysis, listOf(item.marker)))
                } else {
                    target.copy(question = appendMarkers(target.question, listOf(item.marker)))
                }
                presentIds += key
                restoredNotes += "已自动补回 AI 重构遗漏的图片标记 ${item.marker}（第 ${item.questionNumber} 题），请人工核对位置。"
            } else {
                unresolved += item.id
            }
        }

        return RefactorMarkerRestoreResult(
            questions = nextQuestions,
            restoredNotes = restoredNotes,
            unresolvedMarkerIds = unresolved
        )
    }

    private fun findUniqueQuestionIndex(questions: List<Question>, rawNumber: String): Int? {
        val number = rawNumber.trim()
        if (number.isEmpty()) return null
        val exact = questions.indices.filter { questions[it].number.trim() == number }
        if (exact.size == 1) return exact.single()
        if (exact.size > 1) return null
        val normalized = normalizeNumber(number)
        val normalizedMatches = questions.indices.filter {
            normalizeNumber(questions[it].number.trim()) == normalized
        }
        return normalizedMatches.singleOrNull()
    }

    private fun normalizeNumber(value: String): String {
        val trimmed = value.trim()
        return trimmed.trimStart('0').ifEmpty { trimmed }
    }

    private fun appendMarkers(base: String, markers: List<String>): String {
        if (markers.isEmpty()) return base
        val suffix = markers.joinToString("\n")
        return if (base.isBlank()) suffix else base.trimEnd() + "\n" + suffix
    }
}
