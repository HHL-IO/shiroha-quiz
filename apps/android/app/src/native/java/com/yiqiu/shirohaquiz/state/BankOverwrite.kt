package com.yiqiu.shirohaquiz.state

import com.yiqiu.shirohaquiz.importer.model.Question
import com.yiqiu.shirohaquiz.ui.text.QuestionImageProtocol
import java.text.Normalizer
import java.util.Locale

/**
 * Summary of an in-place bank overwrite that keeps learning data (wrong book, favorites, notes).
 */
data class BankOverwriteSummary(
    val totalNew: Int,
    val alignedCount: Int,
    val addedCount: Int,
    val unmatchedOldCount: Int,
    val keptWrongCount: Int,
    val removedUnmatchedWrongCount: Int,
    val keptFavoriteCount: Int,
    val removedUnmatchedFavoriteCount: Int
)

internal data class BankOverwritePreview(
    val matchedCount: Int,
    val addedCount: Int,
    val unmatchedOldCount: Int
)

/**
 * Pure question-alignment helpers used when re-importing a corrected question file to replace an
 * existing bank while preserving wrong-book entries, favorites and study notes.
 */
internal object BankOverwriteMatcher {
    private val whitespaceRegex = Regex("\\s+")
    private val inlineDataUriRegex = Regex(
        """data:image/[^;,\s)]+;base64,[A-Za-z0-9+/=\r\n]+""",
        RegexOption.IGNORE_CASE
    )

    private fun stripImageTokens(text: String): String = text
        .replace(QuestionImageProtocol.markdownImageRegex, "")
        .replace(QuestionImageProtocol.markerRegex, "")
        .replace(QuestionImageProtocol.docxImageMarkerRegex, "")
        .replace(inlineDataUriRegex, "")

    private fun normalizeStem(text: String): String =
        Normalizer.normalize(stripImageTokens(text), Normalizer.Form.NFKC)
            .lowercase(Locale.ROOT)
            .replace(whitespaceRegex, "")

    private fun bigrams(normalized: String): Set<String> = when {
        normalized.isEmpty() -> emptySet()
        normalized.length == 1 -> setOf(normalized)
        else -> (0 until normalized.length - 1).map { normalized.substring(it, it + 2) }.toSet()
    }

    private class Candidate(
        val normalized: String,
        val bigrams: Set<String>,
        val optionsNormalized: String,
        val optionsBigrams: Set<String>,
        val hasImages: Boolean
    ) {
        val requiresOptionsForStemMatch: Boolean
            get() = normalized.length < 4 || (hasImages && normalized.length < 10)

        constructor(question: Question) : this(
            normalized = normalizeStem(question.question),
            bigrams = bigrams(normalizeStem(question.question)),
            optionsNormalized = question.options.joinToString("|") { opt ->
                "${opt.key.uppercase(Locale.ROOT)}:${normalizeStem(opt.text)}"
            },
            optionsBigrams = bigrams(
                question.options.joinToString("|") { opt ->
                    "${opt.key.uppercase(Locale.ROOT)}:${normalizeStem(opt.text)}"
                }
            ),
            hasImages = question.images.isNotEmpty() || QuestionImageProtocol.hasAnyImageToken(question.question)
        )
    }

    private fun similarity(aText: String, aBigrams: Set<String>, bText: String, bBigrams: Set<String>): Float {
        if (aText.isEmpty() || bText.isEmpty()) return 0f
        val ratio = aText.length.toFloat() / bText.length.toFloat()
        if (ratio < 0.45f || ratio > 2.2f) return 0f
        val intersection = if (aBigrams.size <= bBigrams.size) {
            aBigrams.count { it in bBigrams }
        } else {
            bBigrams.count { it in aBigrams }
        }
        return (2f * intersection) / (aBigrams.size + bBigrams.size)
    }

    private fun stemSimilarity(a: Candidate, b: Candidate): Float =
        similarity(a.normalized, a.bigrams, b.normalized, b.bigrams)

    private fun optionsSimilarity(a: Candidate, b: Candidate): Float =
        similarity(a.optionsNormalized, a.optionsBigrams, b.optionsNormalized, b.optionsBigrams)

    /**
     * Returns, for each index in [newQuestions], the index of the matched old question (or null).
     * Each old question can be matched at most once.
     *
     * Pass order:
     * 1. Exact normalized stem (length >= 4, image markers stripped) -> handles reordered items or number shifts.
     *    For short stems (< 4), require identical non-trivial optionsNormalized (length >= 4) to avoid cross-matching.
     * 2. High stem similarity (>= 0.80, same type, stem >= 4) -> minor wording edits even when numbers shifted.
     *    For short stems (< 4), require optionsNormalized >= 4 and options similarity >= 0.85.
     * 3. Same question number + similarity >= 0.45 (same type, unique number) -> larger typo fixes,
     *    or both image-only with empty pure text and matching unique question number.
     */
    fun align(oldQuestions: List<Question>, newQuestions: List<Question>): List<Int?> {
        val result = MutableList<Int?>(newQuestions.size) { null }
        if (oldQuestions.isEmpty() || newQuestions.isEmpty()) return result

        val usedOld = BooleanArray(oldQuestions.size)
        val matchedNew = BooleanArray(newQuestions.size)
        val oldCandidates = oldQuestions.map { Candidate(it) }
        val newCandidates = newQuestions.map { Candidate(it) }

        // Pass 1: exact normalized stem (choose a queue entry of matching question type first)
        val oldByStem = HashMap<String, MutableList<Int>>()
        val oldByShortStemAndOptions = HashMap<Pair<String, String>, MutableList<Int>>()
        oldQuestions.forEachIndexed { idx, _ ->
            val candidate = oldCandidates[idx]
            if (!candidate.requiresOptionsForStemMatch) {
                oldByStem.getOrPut(candidate.normalized) { mutableListOf() }.add(idx)
            } else if (candidate.optionsNormalized.length >= 4) {
                oldByShortStemAndOptions.getOrPut(candidate.normalized to candidate.optionsNormalized) { mutableListOf() }.add(idx)
            }
        }
        val stemCursor = HashMap<String, Int>()
        newQuestions.forEachIndexed { nIdx, nq ->
            if (matchedNew[nIdx]) return@forEachIndexed
            val nc = newCandidates[nIdx]
            if (!nc.requiresOptionsForStemMatch) {
                val candidates = oldByStem[nc.normalized] ?: return@forEachIndexed
                var start = stemCursor[nc.normalized] ?: 0
                while (start < candidates.size && usedOld[candidates[start]]) start++
                if (start >= candidates.size) return@forEachIndexed
                val pool = candidates.subList(start, candidates.size)
                val chosenIdxInPool = pool.indexOfFirst { !usedOld[it] && oldQuestions[it].type == nq.type }
                    .let { if (it >= 0) it else 0 }
                val chosen = pool[chosenIdxInPool]
                if (!usedOld[chosen]) {
                    usedOld[chosen] = true
                    matchedNew[nIdx] = true
                    result[nIdx] = chosen
                }
            } else if (nc.optionsNormalized.length >= 4) {
                val candidates = oldByShortStemAndOptions[nc.normalized to nc.optionsNormalized] ?: return@forEachIndexed
                val chosen = candidates.firstOrNull { !usedOld[it] && oldQuestions[it].type == nq.type }
                    ?: candidates.firstOrNull { !usedOld[it] }
                    ?: return@forEachIndexed
                usedOld[chosen] = true
                matchedNew[nIdx] = true
                result[nIdx] = chosen
            }
        }

        // Pass 2: high stem similarity (order-independent, handles missing/extra items shifting numbers)
        val fuzzyPairs = ArrayList<Triple<Float, Int, Int>>()
        newQuestions.forEachIndexed outer@{ nIdx, nq ->
            if (matchedNew[nIdx]) return@outer
            val nc = newCandidates[nIdx]
            oldQuestions.forEachIndexed inner@{ oIdx, oq ->
                if (usedOld[oIdx] || oq.type != nq.type) return@inner
                val oc = oldCandidates[oIdx]
                if (!nc.requiresOptionsForStemMatch && !oc.requiresOptionsForStemMatch) {
                    val sim = stemSimilarity(nc, oc)
                    if (sim >= 0.80f) fuzzyPairs.add(Triple(sim, nIdx, oIdx))
                } else if (nc.optionsNormalized.length >= 4 && oc.optionsNormalized.length >= 4 &&
                    nc.normalized == oc.normalized
                ) {
                    val optSim = optionsSimilarity(nc, oc)
                    if (optSim >= 0.85f) fuzzyPairs.add(Triple(optSim, nIdx, oIdx))
                }
            }
        }
        fuzzyPairs.sortByDescending { it.first }
        for ((_, nIdx, oIdx) in fuzzyPairs) {
            if (!matchedNew[nIdx] && !usedOld[oIdx]) {
                matchedNew[nIdx] = true
                usedOld[oIdx] = true
                result[nIdx] = oIdx
            }
        }

        // Pass 3: same question number + moderate stem similarity (unique number on both sides)
        val oldNumberCounts = HashMap<String, Int>()
        oldQuestions.forEach { q ->
            val num = q.number.trim()
            if (num.isNotEmpty()) oldNumberCounts[num] = (oldNumberCounts[num] ?: 0) + 1
        }
        val newNumberCounts = HashMap<String, Int>()
        newQuestions.forEach { q ->
            val num = q.number.trim()
            if (num.isNotEmpty()) newNumberCounts[num] = (newNumberCounts[num] ?: 0) + 1
        }
        val oldByNumber = HashMap<String, Int>()
        oldQuestions.forEachIndexed { idx, q ->
            val num = q.number.trim()
            if (num.isNotEmpty() && oldNumberCounts[num] == 1) oldByNumber[num] = idx
        }
        newQuestions.forEachIndexed { nIdx, nq ->
            if (matchedNew[nIdx]) return@forEachIndexed
            val num = nq.number.trim()
            if (num.isEmpty() || newNumberCounts[num] != 1) return@forEachIndexed
            val oIdx = oldByNumber[num] ?: return@forEachIndexed
            if (usedOld[oIdx]) return@forEachIndexed
            val oq = oldQuestions[oIdx]
            if (oq.type != nq.type) return@forEachIndexed
            val nc = newCandidates[nIdx]
            val oc = oldCandidates[oIdx]
            val sameShort = nc.normalized.isNotEmpty() && nc.normalized == oc.normalized
            val bothImageOnly = nc.normalized.isEmpty() && oc.normalized.isEmpty() && nc.hasImages && oc.hasImages
            if (sameShort || bothImageOnly || stemSimilarity(nc, oc) >= 0.45f) {
                matchedNew[nIdx] = true
                usedOld[oIdx] = true
                result[nIdx] = oIdx
            }
        }

        return result
    }

    fun preview(oldQuestions: List<Question>, newQuestions: List<Question>): BankOverwritePreview {
        val aligned = align(oldQuestions, newQuestions)
        val matched = aligned.count { it != null }
        val matchedOldIndices = aligned.filterNotNull().toSet()
        return BankOverwritePreview(
            matchedCount = matched,
            addedCount = newQuestions.size - matched,
            unmatchedOldCount = oldQuestions.size - matchedOldIndices.size
        )
    }
}
