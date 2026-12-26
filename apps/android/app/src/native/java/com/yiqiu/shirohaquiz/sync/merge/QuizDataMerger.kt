package com.yiqiu.shirohaquiz.sync.merge

import com.yiqiu.shirohaquiz.importer.model.Question
import com.yiqiu.shirohaquiz.state.BankChapter
import com.yiqiu.shirohaquiz.state.FavoriteQuestionEntry
import com.yiqiu.shirohaquiz.state.QuizBank
import com.yiqiu.shirohaquiz.state.SlashedQuestionEntry
import com.yiqiu.shirohaquiz.state.StudyNote
import com.yiqiu.shirohaquiz.state.StudyRecord
import com.yiqiu.shirohaquiz.state.WrongQuestionEntry
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest

internal data class MergeableQuizSnapshot(
    val banks: List<QuizBank>,
    val wrong: List<WrongQuestionEntry>,
    val favorites: List<FavoriteQuestionEntry>,
    val records: List<StudyRecord>,
    val slashed: List<SlashedQuestionEntry>,
    val activeBankId: String?,
    val tombstones: SyncTombstones = SyncTombstones.EMPTY
)

internal data class QuizMergeStats(
    val addedBanks: Int = 0,
    val addedQuestions: Int = 0,
    val mergedWrong: Int = 0,
    val mergedFavorites: Int = 0,
    val mergedRecords: Int = 0,
    val mergedNotes: Int = 0,
    val mergedSlashed: Int = 0
) {
    fun toSummary(): String {
        val parts = buildList {
            if (addedBanks > 0) add("+$addedBanks 题库")
            if (addedQuestions > 0) add("+$addedQuestions 题目")
            if (mergedWrong > 0) add("错题 $mergedWrong")
            if (mergedRecords > 0) add("+$mergedRecords 记录")
            if (mergedFavorites > 0) add("收藏 $mergedFavorites")
            if (mergedNotes > 0) add("笔记 $mergedNotes")
        }
        return if (parts.isEmpty()) "数据已同步" else parts.joinToString(" · ")
    }
}

internal data class QuizMergeResult(
    val snapshot: MergeableQuizSnapshot,
    val stats: QuizMergeStats,
    val changed: Boolean
)

/**
 * Pure-Kotlin deterministic, idempotent bidirectional merger for two Shiroha Quiz devices.
 * Both sides converge to the exact same canonical contentFingerprint after one exchange.
 */
internal object QuizDataMerger {

    fun merge(local: MergeableQuizSnapshot, remote: MergeableQuizSnapshot): QuizMergeResult {
        val localHash = contentFingerprint(local)
        val mergedTombstones = local.tombstones.merge(remote.tombstones)

        val localBanksById = local.banks.associateBy { it.id }
        val remoteBanksById = remote.banks.associateBy { it.id }
        val allBankIds = (local.banks.map { it.id } + remote.banks.map { it.id })
            .distinct()
            .filterNot { it in mergedTombstones.deletedBanks }
            .sorted()

        var addedBanks = 0
        var addedQuestions = 0
        var mergedNotesCount = 0

        val mergedBanks = allBankIds.map { bankId ->
            val lBank = localBanksById[bankId]
            val rBank = remoteBanksById[bankId]
            val rawBank = when {
                lBank == null && rBank != null -> {
                    addedBanks++
                    addedQuestions += rBank.questions.size
                    mergedNotesCount += rBank.studyNotes.size
                    canonicalizeBank(rBank)
                }
                lBank != null && rBank == null -> canonicalizeBank(lBank)
                else -> {
                    val l = lBank!!
                    val r = rBank!!
                    val qMerge = mergeQuestions(l.questions, r.questions)
                    addedQuestions += qMerge.second
                    val chapters = mergeChapters(l.chapters, r.chapters)
                    val notesMerge = mergeNotes(l.studyNotes, r.studyNotes)
                    mergedNotesCount += notesMerge.second
                    val mergedName = if (l.name.isNotBlank()) l.name else r.name
                    val mergedGroup = if (l.groupName.isNotBlank() && l.groupName != "未分组") l.groupName else r.groupName
                    QuizBank(
                        id = bankId,
                        name = mergedName,
                        questions = qMerge.first,
                        groupName = mergedGroup,
                        chapters = chapters,
                        practicedIds = (l.practicedIds + r.practicedIds).toSortedSet(),
                        studyNotes = notesMerge.first.toSortedMap()
                    )
                }
            }
            val aliveQuestions = rawBank.questions.filterNot { q ->
                "$bankId#${q.id}" in mergedTombstones.deletedQuestions
            }
            val aliveIds = aliveQuestions.map { it.id }.toSet()
            rawBank.copy(
                questions = aliveQuestions,
                practicedIds = rawBank.practicedIds.filterTo(sortedSetOf()) { it in aliveIds },
                studyNotes = rawBank.studyNotes.filterKeys { it in aliveIds }.toSortedMap()
            )
        }

        val mergedWrong = mergeWrongEntries(local.wrong, remote.wrong)
            .filterNot { entry ->
                val key = "${entry.bankId}#${entry.question.id}"
                val activity = maxOf(entry.lastWrongAt, entry.lastReviewedAt ?: 0L, entry.lastCorrectAt ?: 0L, entry.timestamp)
                val removedAt = mergedTombstones.removedWrong[key]
                entry.bankId in mergedTombstones.deletedBanks ||
                    key in mergedTombstones.deletedQuestions ||
                    (removedAt != null && activity <= removedAt)
            }
        val mergedFavorites = mergeFavorites(local.favorites, remote.favorites)
            .filterNot { entry ->
                val key = "${entry.bankId}#${entry.question.id}"
                val removedAt = mergedTombstones.removedFavorites[key]
                entry.bankId in mergedTombstones.deletedBanks ||
                    key in mergedTombstones.deletedQuestions ||
                    (removedAt != null && entry.favoritedAt <= removedAt)
            }
        val mergedSlashed = mergeSlashed(local.slashed, remote.slashed)
            .filterNot { entry ->
                val key = "${entry.bankId}#${entry.questionKey}"
                val removedAt = mergedTombstones.removedSlashed[key]
                entry.bankId in mergedTombstones.deletedBanks ||
                    (removedAt != null && entry.slashedAt <= removedAt)
            }
        val mergedRecords = (local.records + remote.records)
            .distinctBy { it.id }
            .sortedWith(compareByDescending<StudyRecord> { it.timestamp }.thenBy { it.id })
        val addedRecords = (mergedRecords.map { it.id }.toSet() - local.records.map { it.id }.toSet()).size

        val activeBankId = local.activeBankId?.takeIf { id -> mergedBanks.any { it.id == id } }
            ?: remote.activeBankId?.takeIf { id -> mergedBanks.any { it.id == id } }
            ?: mergedBanks.firstOrNull()?.id

        val mergedSnapshot = MergeableQuizSnapshot(
            banks = mergedBanks,
            wrong = mergedWrong,
            favorites = mergedFavorites,
            records = mergedRecords,
            slashed = mergedSlashed,
            activeBankId = activeBankId,
            tombstones = mergedTombstones
        )
        val mergedHash = contentFingerprint(mergedSnapshot)
        val changed = mergedHash != localHash
        return QuizMergeResult(
            snapshot = mergedSnapshot,
            stats = QuizMergeStats(
                addedBanks = addedBanks,
                addedQuestions = addedQuestions,
                mergedWrong = mergedWrong.size,
                mergedFavorites = mergedFavorites.size,
                mergedRecords = addedRecords,
                mergedNotes = mergedNotesCount,
                mergedSlashed = mergedSlashed.size
            ),
            changed = changed
        )
    }

    private fun canonicalizeBank(bank: QuizBank): QuizBank = bank.copy(
        chapters = bank.chapters.distinctBy { it.id }.sortedBy { it.id },
        practicedIds = bank.practicedIds.toSortedSet(),
        studyNotes = bank.studyNotes.toSortedMap()
    )

    private fun mergeChapters(local: List<BankChapter>, remote: List<BankChapter>): List<BankChapter> {
        val byId = linkedMapOf<String, BankChapter>()
        (local + remote).forEach { chapter ->
            val existing = byId[chapter.id]
            if (existing == null || (existing.title.isBlank() && chapter.title.isNotBlank())) {
                byId[chapter.id] = chapter
            }
        }
        return byId.values.sortedBy { it.id }
    }

    private fun mergeQuestions(local: List<Question>, remote: List<Question>): Pair<List<Question>, Int> {
        val lMap = local.associateBy { it.id }
        val rMap = remote.associateBy { it.id }
        val orderedIds = (local.map { it.id } + remote.map { it.id }).distinct()
        var added = 0
        val merged = orderedIds.map { qid ->
            val l = lMap[qid]
            val r = rMap[qid]
            when {
                l == null && r != null -> {
                    added++
                    r
                }
                l != null && r == null -> l
                else -> mergeSingleQuestion(l!!, r!!)
            }
        }
        return merged to added
    }

    private fun mergeSingleQuestion(a: Question, b: Question): Question {
        val primary = when {
            b.version > a.version -> b
            a.version > b.version -> a
            b.analysis.length > a.analysis.length -> b
            else -> a
        }
        val secondary = if (primary === a) b else a
        return primary.copy(
            analysis = primary.analysis.ifBlank { secondary.analysis },
            category = primary.category.ifBlank { secondary.category },
            chapterId = primary.chapterId.ifBlank { secondary.chapterId },
            difficulty = primary.difficulty.ifBlank { secondary.difficulty },
            knowledgePoints = (primary.knowledgePoints + secondary.knowledgePoints).distinct(),
            tags = (primary.tags + secondary.tags).distinct(),
            images = if (primary.images.isNotEmpty()) primary.images else secondary.images,
            version = maxOf(a.version, b.version)
        )
    }

    private fun mergeNotes(
        local: Map<String, StudyNote>,
        remote: Map<String, StudyNote>
    ): Pair<Map<String, StudyNote>, Int> {
        val keys = (local.keys + remote.keys).sorted()
        val result = linkedMapOf<String, StudyNote>()
        var mergedCount = 0
        for (key in keys) {
            val l = local[key]
            val r = remote[key]
            val note = when {
                l == null && r != null -> r
                l != null && r == null -> l
                l != null && r != null -> {
                    val text = when {
                        l.text.isBlank() -> r.text
                        r.text.isBlank() -> l.text
                        l.text.trim() == r.text.trim() -> l.text
                        l.text.contains(r.text) -> l.text
                        r.text.contains(l.text) -> r.text
                        else -> listOf(l.text.trim(), r.text.trim()).sorted().joinToString("\n---\n")
                    }
                    StudyNote(
                        text = text,
                        reasons = (l.reasons + r.reasons).toSortedSet(),
                        excerpts = (l.excerpts + r.excerpts).distinct().sorted()
                    )
                }
                else -> null
            }
            if (note != null && !note.empty) {
                result[key] = note
                mergedCount++
            }
        }
        return result to mergedCount
    }

    private fun mergeWrongEntries(
        local: List<WrongQuestionEntry>,
        remote: List<WrongQuestionEntry>
    ): List<WrongQuestionEntry> {
        val lMap = local.associateBy { "${it.bankId}#${it.question.id}" }
        val rMap = remote.associateBy { "${it.bankId}#${it.question.id}" }
        val keys = (lMap.keys + rMap.keys).sorted()
        return keys.map { key ->
            val l = lMap[key]
            val r = rMap[key]
            when {
                l == null -> r!!
                r == null -> l
                else -> {
                    val lActivity = maxOf(l.lastWrongAt, l.lastReviewedAt ?: 0L, l.lastCorrectAt ?: 0L, l.timestamp)
                    val rActivity = maxOf(r.lastWrongAt, r.lastReviewedAt ?: 0L, r.lastCorrectAt ?: 0L, r.timestamp)
                    val latest = if (rActivity > lActivity || (rActivity == lActivity && r.wrongCount > l.wrongCount)) r else l
                    val other = if (latest === l) r else l
                    latest.copy(
                        question = mergeSingleQuestion(latest.question, other.question),
                        wrongCount = maxOf(l.wrongCount, r.wrongCount),
                        rightCount = maxOf(l.rightCount, r.rightCount),
                        reviewRightCount = maxOf(l.reviewRightCount, r.reviewRightCount),
                        lastWrongAt = maxOf(l.lastWrongAt, r.lastWrongAt),
                        lastCorrectAt = listOfNotNull(l.lastCorrectAt, r.lastCorrectAt).maxOrNull(),
                        lastReviewedAt = listOfNotNull(l.lastReviewedAt, r.lastReviewedAt).maxOrNull(),
                        reviewed = if (l.reviewed == true || r.reviewed == true) true else (l.reviewed ?: r.reviewed),
                        timestamp = maxOf(l.timestamp, r.timestamp)
                    )
                }
            }
        }.sortedWith(compareBy<WrongQuestionEntry> { it.bankId }.thenBy { it.question.id })
    }

    private fun mergeFavorites(
        local: List<FavoriteQuestionEntry>,
        remote: List<FavoriteQuestionEntry>
    ): List<FavoriteQuestionEntry> {
        val byKey = linkedMapOf<String, FavoriteQuestionEntry>()
        (local + remote).forEach { entry ->
            val key = "${entry.bankId}#${entry.question.id}"
            val existing = byKey[key]
            if (existing == null || entry.favoritedAt > existing.favoritedAt) {
                byKey[key] = entry
            }
        }
        return byKey.values.sortedWith(compareBy<FavoriteQuestionEntry> { it.bankId }.thenBy { it.question.id })
    }

    private fun mergeSlashed(
        local: List<SlashedQuestionEntry>,
        remote: List<SlashedQuestionEntry>
    ): List<SlashedQuestionEntry> {
        val byKey = linkedMapOf<String, SlashedQuestionEntry>()
        (local + remote).forEach { entry ->
            val key = "${entry.bankId}#${entry.questionKey}"
            val existing = byKey[key]
            if (existing == null || entry.slashedAt > existing.slashedAt) {
                byKey[key] = entry
            }
        }
        return byKey.values.sortedWith(compareBy<SlashedQuestionEntry> { it.bankId }.thenBy { it.questionKey })
    }

    /**
     * Canonical SHA-256 fingerprint independent of local absolute image file paths
     * or insertion ordering, so two synced devices always produce the exact same hash.
     */
    fun contentFingerprint(snapshot: MergeableQuizSnapshot): String {
        val root = JSONObject()
        val banksArr = JSONArray()
        snapshot.banks.sortedBy { it.id }.forEach { bank ->
            val qArr = JSONArray()
            bank.questions.sortedBy { it.id }.forEach { q ->
                qArr.put(
                    JSONObject()
                        .put("id", q.id)
                        .put("v", q.version)
                        .put("t", q.wireType)
                        .put("q", q.question)
                        .put("ans", JSONArray(q.answer))
                        .put("ana", q.analysis)
                        .put("ch", q.chapterId)
                        .put("cat", q.category)
                        .put("dif", q.difficulty)
                        .put("kp", JSONArray(q.knowledgePoints.sorted()))
                        .put("tags", JSONArray(q.tags.sorted()))
                        .put("opt", JSONArray(q.options.map { "${it.key}:${it.text}" }))
                )
            }
            val notesObj = JSONObject()
            bank.studyNotes.toSortedMap().forEach { (qid, note) ->
                notesObj.put(
                    qid,
                    JSONObject()
                        .put("t", note.text)
                        .put("r", JSONArray(note.reasons.sorted()))
                        .put("e", JSONArray(note.excerpts.sorted()))
                )
            }
            banksArr.put(
                JSONObject()
                    .put("id", bank.id)
                    .put("name", bank.name)
                    .put("group", bank.groupName)
                    .put("ch", JSONArray(bank.chapters.sortedBy { it.id }.map { "${it.id}:${it.title}" }))
                    .put("p", JSONArray(bank.practicedIds.sorted()))
                    .put("q", qArr)
                    .put("n", notesObj)
            )
        }
        val wrongArr = JSONArray()
        snapshot.wrong.sortedWith(compareBy<WrongQuestionEntry> { it.bankId }.thenBy { it.question.id }).forEach { w ->
            wrongArr.put(
                JSONObject()
                    .put("b", w.bankId)
                    .put("q", w.question.id)
                    .put("wc", w.wrongCount)
                    .put("rc", w.rightCount)
                    .put("rrc", w.reviewRightCount)
                    .put("sc", w.streakCorrectCount)
                    .put("lw", w.lastWrongAt)
                    .put("lc", w.lastCorrectAt ?: 0L)
                    .put("lr", w.lastReviewedAt ?: 0L)
                    .put("s", w.status)
                    .put("rv", w.reviewed ?: false)
            )
        }
        val favArr = JSONArray()
        snapshot.favorites.sortedWith(compareBy<FavoriteQuestionEntry> { it.bankId }.thenBy { it.question.id }).forEach { f ->
            favArr.put("${f.bankId}#${f.question.id}@${f.favoritedAt}")
        }
        val slashArr = JSONArray()
        snapshot.slashed.sortedWith(compareBy<SlashedQuestionEntry> { it.bankId }.thenBy { it.questionKey }).forEach { s ->
            slashArr.put("${s.bankId}#${s.questionKey}@${s.slashedAt}")
        }
        val recArr = JSONArray()
        snapshot.records.sortedBy { it.id }.forEach { r ->
            recArr.put("${r.id}@${r.timestamp}")
        }
        root.put("banks", banksArr)
            .put("wrong", wrongArr)
            .put("fav", favArr)
            .put("slash", slashArr)
            .put("rec", recArr)
            .put("tomb", snapshot.tombstones.canonicalJson())
        val digest = MessageDigest.getInstance("SHA-256").digest(root.toString().toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it.toInt() and 255) }
    }
}
