package com.yiqiu.shirohaquiz.state

import android.content.Context
import com.yiqiu.shirohaquiz.importer.model.Option
import com.yiqiu.shirohaquiz.importer.model.Question
import com.yiqiu.shirohaquiz.importer.model.QuestionType
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BankOverwriteTest {
    private lateinit var context: Context

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        context.getSharedPreferences("shiroha_quiz_native", Context.MODE_PRIVATE).edit().clear().commit()
        QuizRepository.resetForTesting()
        QuizRepository.init(context)
        context.filesDir.listFiles()?.filter { it.name.startsWith("bank_overwrite_snapshot") }?.forEach { it.delete() }
    }

    @After
    fun tearDown() {
        QuizRepository.resetForTesting()
    }

    private fun q(id: String, number: String, stem: String, answer: String = "A", options: List<String> = listOf("甲", "乙")): Question =
        Question(
            id = id,
            number = number,
            type = QuestionType.SINGLE,
            question = stem,
            options = listOf(Option("A", options[0]), Option("B", options[1])),
            answer = listOf(answer)
        )

    @Test
    fun align_handlesExactStemReorderingAndTypoFixWithoutMismatchingNewQuestions() {
        val old = listOf(
            q("old-1", "1", "计算机网络中用于解析域名的协议是 DNS 协议"),
            q("old-2", "2", "传输层提供可靠传输的协议是 TCP 协议"),
            q("old-3", "3", "应用层负责文件传输的协议是 FTP 协议")
        )
        val new = listOf(
            q("new-a", "1", "传输层提供可靠传输的协议是 TCP 协议"), // exact stem moved from 2 to 1
            q("new-b", "2", "计算机网络中用来解析域名的协议就是 DNS 协议"), // modified stem (typo/wording fix)
            q("new-c", "3", "这是一道完全不同新增的内容关于机器学习梯度下降算法的题目") // brand new
        )
        val aligned = BankOverwriteMatcher.align(old, new)
        assertEquals(1, aligned[0]) // TCP stem matches old index 1 (TCP)
        assertEquals(0, aligned[1]) // modified DNS stem matches old index 0 (DNS) by content similarity
        assertNull(aligned[2]) // brand new stays unmatched
    }

    @Test
    fun align_pass2MatchesByContentBeforePass3PreventsNumberShiftMismatch() {
        val old = listOf(
            q("old-a", "1", "客户端使用超文本传输协议访问网页服务器资源"),
            q("old-b", "2", "网络层负责跨网段路由选择与分组转发工作"),
            q("old-c", "3", "链路层负责相邻节点之间的帧封装与差错检测控制")
        )
        // Missing old item 1 in new file: numbers shift up, pass 1 & 2 should match by content not number
        val new = listOf(
            q("new-1", "1", "网络层负责跨网段路由选择与分组转发工作"),
            q("new-2", "2", "链路层负责相邻节点之间的帧封装与差错检测控制")
        )
        val aligned = BankOverwriteMatcher.align(old, new)
        assertEquals(1, aligned[0])
        assertEquals(2, aligned[1])
    }

    @Test
    fun overwrite_keepsWrongBookFavoriteNoteAndPracticedMarkWithNewContent() {
        val old1 = q("old-1", "1", "TCP 协议提供可靠的字节流服务，支持三次握手建立连接", "A")
        val old2 = q("old-2", "2", "UDP 协议提供无连接的数据报服务不保证可靠到达", "B")
        val old3 = q("old-3", "3", "IP 协议工作在网络层负责寻址与路由选择功能", "A")
        QuizRepository.banks.add(
            QuizBank(
                id = "bank1",
                name = "网络题库",
                questions = listOf(old1, old2, old3),
                chapters = listOf(BankChapter("ch-old", "旧章节")),
                studyNotes = mapOf("old-1" to StudyNote("重点笔记", emptySet(), emptyList())),
                practicedIds = setOf("old-1", "old-2")
            )
        )
        QuizRepository.wrongBook.add(
            WrongQuestionEntry("bank1", "网络题库", old1, listOf("B"), "练习", 1000L,
                wrongCount = 3, status = "复习中", streakCorrectCount = 1)
        )
        QuizRepository.favoriteQuestions.add(FavoriteQuestionEntry("bank1", "网络题库", old2, 2000L))

        // Re-imported file has brand-new random IDs and updated stems/answers
        val new1 = q("uuid-new-1", "1", "TCP 协议提供可靠的字节流服务，通过三次握手建立可靠连接", "A", listOf("可靠", "不可靠"))
        val new2 = q("uuid-new-2", "2", "UDP 协议提供无连接的数据报服务不保证可靠到达", "B", listOf("面向连接", "无连接"))
        val new3 = q("uuid-new-3", "3", "IP 协议工作在网络层负责寻址与路由选择功能", "A")
        val extra = q("uuid-new-4", "4", "新增的 IPv6 协议地址长度为一百二十八位", "A")

        val summary = QuizRepository.overwriteBankWithImportedQuestions(
            context = context,
            bankId = "bank1",
            newQuestions = listOf(new1, new2, new3, extra),
            chapters = listOf(BankChapter("ch-new", "新章节")),
            keepUnmatchedEntries = true
        )

        assertTrue(summary != null)
        assertEquals(4, summary!!.totalNew)
        assertEquals(3, summary.alignedCount)
        assertEquals(1, summary.addedCount)
        assertEquals(1, summary.keptWrongCount)

        val bank = QuizRepository.banks.single()
        assertEquals(4, bank.questions.size)
        assertEquals(listOf("新章节"), bank.chapters.map { it.title })
        assertTrue("old-1" in bank.practicedIds && "old-2" in bank.practicedIds)

        // IDs inherited so old associations still point to valid questions in the bank
        val bankIds = bank.questions.map { it.id }.toSet()
        assertTrue("old-1" in bankIds && "old-2" in bankIds)
        assertEquals(1, QuizRepository.wrongBook.size)
        val wrong = QuizRepository.wrongBook.single()
        assertEquals("old-1", wrong.question.id)
        assertEquals("TCP 协议提供可靠的字节流服务，通过三次握手建立可靠连接", wrong.question.question)
        assertEquals("可靠", wrong.question.options[0].text)
        // Wrong-learning state preserved
        assertEquals(3, wrong.wrongCount)
        assertEquals("复习中", wrong.status)
        assertEquals(listOf("B"), wrong.lastAnswer)
        assertEquals(1, wrong.streakCorrectCount)

        assertEquals(1, QuizRepository.favoriteQuestions.size)
        assertEquals("old-2", QuizRepository.favoriteQuestions.single().question.id)
        assertEquals("无连接", QuizRepository.favoriteQuestions.single().question.options[1].text)
        assertEquals("重点笔记", bank.studyNotes["old-1"]?.text)
    }

    @Test
    fun overwrite_keepUnmatchedEntriesFlagControlsUnmatchedWrongRemoval() {
        val old1 = q("old-1", "1", "第一道保留在错题本中的题目内容")
        val old2 = q("old-2", "2", "第二道旧文件里有但新文件中已删除的题目")
        QuizRepository.banks.add(QuizBank("bank1", "测试库", listOf(old1, old2)))
        QuizRepository.wrongBook.add(WrongQuestionEntry("bank1", "测试库", old1, listOf("B"), "练习", 1L))
        QuizRepository.wrongBook.add(WrongQuestionEntry("bank1", "测试库", old2, listOf("B"), "练习", 2L))

        // First overwrite with keepUnmatched = true
        val s1 = QuizRepository.overwriteBankWithImportedQuestions(
            context, "bank1", listOf(q("new-1", "1", "第一道保留在错题本中的题目内容")), emptyList(), keepUnmatchedEntries = true
        )
        assertEquals(2, s1!!.keptWrongCount)
        assertEquals(2, QuizRepository.wrongBook.size)

        // Second overwrite with keepUnmatched = false (old2 is still absent from new file)
        val s2 = QuizRepository.overwriteBankWithImportedQuestions(
            context, "bank1", listOf(q("new-1b", "1", "第一道保留在错题本中的题目内容")), emptyList(), keepUnmatchedEntries = false
        )
        assertEquals(1, s2!!.keptWrongCount)
        assertEquals(1, s2.removedUnmatchedWrongCount)
        assertEquals(1, QuizRepository.wrongBook.size)
    }

    @Test
    fun overwrite_undoRestoresOriginalBankWrongAndFavorites() {
        val old1 = q("old-1", "1", "原始题库第一道题目内容")
        QuizRepository.banks.add(QuizBank("bank1", "测试库", listOf(old1)))
        QuizRepository.wrongBook.add(WrongQuestionEntry("bank1", "测试库", old1, listOf("B"), "练习", 1L))

        val summary = QuizRepository.overwriteBankWithImportedQuestions(
            context, "bank1", listOf(q("new-1", "1", "覆盖后的全新题目内容")), emptyList(), keepUnmatchedEntries = true
        )
        assertTrue(summary != null)
        assertTrue(QuizRepository.hasBankOverwriteSnapshot)
        assertEquals("覆盖后的全新题目内容", QuizRepository.banks.single().questions.single().question)

        val undone = QuizRepository.undoLastBankOverwrite(context)
        assertTrue(undone)
        assertFalse(QuizRepository.hasBankOverwriteSnapshot)
        assertEquals(1, QuizRepository.banks.single().questions.size)
        assertEquals("原始题库第一道题目内容", QuizRepository.banks.single().questions.single().question)
        assertEquals("old-1", QuizRepository.banks.single().questions.single().id)
        assertEquals("原始题库第一道题目内容", QuizRepository.wrongBook.single().question.question)
    }

    @Test
    fun overwrite_refusesEmptyImportWithoutTouchingExistingBank() {
        QuizRepository.banks.add(QuizBank("bank1", "测试库", listOf(q("old-1", "1", "保持不变的题目"))))
        val summary = QuizRepository.overwriteBankWithImportedQuestions(context, "bank1", emptyList())
        assertNull(summary)
        assertEquals("保持不变的题目", QuizRepository.banks.single().questions.single().question)
        assertFalse(QuizRepository.hasBankOverwriteSnapshot)
    }

    @Test
    fun align_ignoresImageMarkersAndPreservesRenumberedImageQuestionMatch() {
        val old = listOf(
            q("old-1", "1", "如图 [[SHIROHA_IMAGE:img_0001]] 所示", "A", listOf("三角形", "矩形")),
            q("old-2", "2", "如图 [[SHIROHA_IMAGE:img_0002]] 所示", "B", listOf("串联电路", "并联电路"))
        )
        // New import has renumbered markers and swapped order; must align by stripped stem + options, not marker text
        val new = listOf(
            q("new-a", "1", "如图 [[SHIROHA_IMAGE:img_0099]] 所示", "B", listOf("串联电路", "并联电路")),
            q("new-b", "2", "如图 [[SHIROHA_IMAGE:img_0008]] 所示", "A", listOf("三角形", "矩形")),
            q("new-c", "3", "如图 [[SHIROHA_IMAGE:img_0001]] 所示", "A", listOf("二叉树", "有向图"))
        )
        val aligned = BankOverwriteMatcher.align(old, new)
        assertEquals("Renumbered circuit question should align to old-2", 1, aligned[0])
        assertEquals("Renumbered geometry question should align to old-1", 0, aligned[1])
        assertNull("New graph question sharing marker text img_0001 must NOT cross-match", aligned[2])

        QuizRepository.banks.add(QuizBank("bank-img", "图文库", old))
        QuizRepository.wrongBook.add(
            WrongQuestionEntry("bank-img", "图文库", old[0], listOf("B"), "练习", 10L, wrongCount = 2)
        )
        val summary = QuizRepository.overwriteBankWithImportedQuestions(
            context, "bank-img", new, emptyList(), keepUnmatchedEntries = true
        )
        assertEquals(2, summary!!.alignedCount)
        assertEquals(1, summary.addedCount)
        assertEquals("old-1", QuizRepository.wrongBook.single().question.id)
        assertTrue(QuizRepository.wrongBook.single().question.question.contains("img_0008"))
    }
}
