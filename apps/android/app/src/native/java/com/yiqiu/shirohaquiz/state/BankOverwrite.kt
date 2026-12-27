package com.yiqiu.shirohaquiz.state

import com.yiqiu.shirohaquiz.importer.model.Question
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

    private fun normalizeStem(text: String): String =
        Normalizer.normalize(text, Normalizer.Form.NFKC)
            .lowercase(Locale.ROOT)
            .replace(whitespaceRegex, "")

    private fun bigrams(normalized: String): Set<String> = when {
        normalized.isEmpty() -> emptySet()
        normalized.length == 1 -> setOf(normalized)
        else -> (0 until normalized.length - 1).map { normalized.substring(it, it + 2) }.toSet()
    }

    private class Candidate(val normalized: String, val bigrams: Set<String>) {
        constructor(raw: String) : this(normalizeStem(raw), bigrams(normalizeStem(raw)))
    }

    private fun similarity(a: Candidate, b: Candidate): Float {
        if (a.normalized.isEmpty() || b.normalized.isEmpty()) return 0f
        val ratio = a.normalized.length.toFloat() / b.normalized.length.toFloat()
        if (ratio < 0.45f || ratio > 2.2f) return 0f
        val intersection = if (a.bigrams.size <= b.bigrams.size) {
            a.bigrams.count { it in b.bigrams }
        } else {
            b.bigrams.count { it in a.bigrams }
        }
        return (2f * intersection) / (a.bigrams.size + b.bigrams.size)
    }

    /**
     * Returns, for each index in [newQuestions], the index of the matched old question (or null).
     * Each old question can be matched at most once.
     *
     * Pass order:
     * 1. Exact normalized stem (length >= 4) -> handles reordered items or number shifts.
     * 2. High stem similarity (>= 0.80, same type) -> minor wording edits even when numbers shifted.
     * 3. Same question number + similarity >= 0.45 (same type, unique number) -> larger typo fixes.
     */
    fun align(oldQuestions: List<Question>, newQuestions: List<Question>): List<Int?> {
        val result = MutableList<Int?>(newQuestions.size) { null }
        if (oldQuestions.isEmpty() || newQuestions.isEmpty()) return result

        val usedOld = BooleanArray(oldQuestions.size)
        val matchedNew = BooleanArray(newQuestions.size)
        val oldCandidates = oldQuestions.map { Candidate(it.question) }
        val newCandidates = newQuestions.map { Candidate(it.question) }

        // Pass 1: exact normalized stem (choose a queue entry of matching question type first)
        val oldByStem = HashMap<String, MutableList<Int>>()
        oldQuestions.forEachIndexed { idx, _ ->
            val stem = oldCandidates[idx].normalized
            if (stem.length >= 4) oldByStem.getOrPut(stem) { mutableListOf() }.add(idx)
        }
        val stemCursor = HashMap<String, Int>()
        newQuestions.forEachIndexed { nIdx, nq ->
            if (matchedNew[nIdx]) return@forEachIndexed
            val stem = newCandidates[nIdx].normalized
            if (stem.length < 4) return@forEachIndexed
            val candidates = oldByStem[stem] ?: return@forEachIndexed
            var start = stemCursor[stem] ?: 0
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
        }

        // Pass 2: high stem similarity (order-independent, handles missing/extra items shifting numbers)
        val fuzzyPairs = ArrayList<Triple<Float, Int, Int>>()
        newQuestions.forEachIndexed { nIdx, nq ->
            if (matchedNew[nIdx]) return@forEachIndexed
            oldQuestions.forEachIndexed { oIdx, oq ->
                if (usedOld[oIdx] || oq.type != nq.type) return@forEachIndexed
                val sim = similarity(newCandidates[nIdx], oldCandidates[oIdx])
                if (sim >= 0.80f) fuzzyPairs.add(Triple(sim, nIdx, oIdx))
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
            val sameShort = newCandidates[nIdx].normalized.isNotEmpty() &&
                newCandidates[nIdx].normalized == oldCandidates[oIdx].normalized
            if (sameShort || similarity(newCandidates[nIdx], oldCandidates[oIdx]) >= 0.45f) {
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
