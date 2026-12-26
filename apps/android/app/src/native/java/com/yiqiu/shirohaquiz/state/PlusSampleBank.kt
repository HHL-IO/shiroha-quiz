package com.yiqiu.shirohaquiz.state

import android.content.Context
import com.yiqiu.shirohaquiz.importer.model.Option
import com.yiqiu.shirohaquiz.importer.model.Question
import com.yiqiu.shirohaquiz.importer.model.QuestionType

/**
 * Seeds a compact 18-question bank on the very first launch of a debug build so users can
 * immediately test all Shiroha Quiz+ features:
 * - Shuffled wrong-book practice (8 pre-seeded wrong entries)
 * - 8.8" portrait 2-column short-option grid & sticky bottom bar
 * - AI bank organization, auto-chaptering, tagging, reordering & duplicate detection (2 near-dup pairs)
 * - AI weakness diagnosis (per-question elapsedMs, repeat misses, personal notes)
 * - LAN pair-once auto-sync
 */
internal fun QuizRepository.seedPlusSampleBankIfFirstLaunch(context: Context) {
    val seedPrefs = context.applicationContext.getSharedPreferences("shiroha_plus_seed", Context.MODE_PRIVATE)
    if (seedPrefs.getBoolean("plus_sample_seeded_v1", false)) return
    if (banks.isNotEmpty()) {
        seedPrefs.edit().putBoolean("plus_sample_seeded_v1", true).apply()
        return
    }

    val bankId = "plus-sample-bank-v1"
    val bankName = "Shiroha+ 综合测试题库"

    val q1 = Question(
        id = "$bankId-q01", number = "1", type = QuestionType.SINGLE,
        question = "HTTP 状态码 404 表示什么含义？",
        options = listOf(Option("A", "资源未找到"), Option("B", "服务器内部错误"), Option("C", "请求成功"), Option("D", "永久重定向")),
        answer = listOf("A"),
        analysis = "404 Not Found 表示服务器无法找到请求的资源。"
    )
    val q2 = Question(
        id = "$bankId-q02", number = "2", type = QuestionType.SINGLE,
        question = "TCP 建立连接的三次握手中，客户端首次发送的标志位是？",
        options = listOf(Option("A", "SYN"), Option("B", "ACK"), Option("C", "FIN"), Option("D", "RST")),
        answer = listOf("A"),
        analysis = "第一次握手由客户端发送 SYN=1 报文段请求建立连接。"
    )
    val q3 = Question(
        id = "$bankId-q03", number = "3", type = QuestionType.SINGLE,
        question = "以下哪种数据结构遵循「先进先出（FIFO）」原则？",
        options = listOf(Option("A", "栈"), Option("B", "队列"), Option("C", "堆"), Option("D", "哈希表")),
        answer = listOf("B"),
        analysis = "队列（Queue）遵循先进先出（FIFO），栈（Stack）遵循后进先出（LIFO）。"
    )
    val q4 = Question(
        id = "$bankId-q04", number = "4", type = QuestionType.SINGLE,
        question = "关系型数据库 ACID 特性中的「I」代表什么？",
        options = listOf(Option("A", "原子性"), Option("B", "一致性"), Option("C", "隔离性"), Option("D", "持久性")),
        answer = listOf("C"),
        analysis = "ACID 分别为 Atomicity(原子性)、Consistency(一致性)、Isolation(隔离性)、Durability(持久性)。"
    )
    val q5 = Question(
        id = "$bankId-q05", number = "5", type = QuestionType.SINGLE,
        question = "操作系统中，不会导致死锁产生的必要条件是？",
        options = listOf(
            Option("A", "互斥条件：资源同一时间只能被一个进程占有"),
            Option("B", "请求并保持：已持有资源同时等待新资源"),
            Option("C", "可抢占条件：系统可强制剥夺进程已获得的资源"),
            Option("D", "循环等待条件：进程间形成等待环路")
        ),
        answer = listOf("C"),
        analysis = "死锁四大必要条件是互斥、请求并保持、不可抢占、循环等待。"
    )
    val q6 = Question(
        id = "$bankId-q06", number = "6", type = QuestionType.SINGLE,
        question = "HTTP 404 状态码通常说明什么问题？",
        options = listOf(Option("A", "未找到资源"), Option("B", "无权限访问"), Option("C", "网关超时"), Option("D", "请求体过大")),
        answer = listOf("A"),
        analysis = "与第 1 题考查点高度相似（刻意保留供 AI 查重功能测试）。"
    )
    val q7 = Question(
        id = "$bankId-q07", number = "7", type = QuestionType.SINGLE,
        question = "二分查找在有序数组中的时间复杂度是？",
        options = listOf(Option("A", "O(1)"), Option("B", "O(log n)"), Option("C", "O(n)"), Option("D", "O(n log n)")),
        answer = listOf("B"),
        analysis = "每次比较都将搜索区间缩小一半，时间复杂度为 O(log n)。"
    )
    val q8 = Question(
        id = "$bankId-q08", number = "8", type = QuestionType.SINGLE,
        question = "SQL 中用于消除查询结果重复行的关键字是？",
        options = listOf(Option("A", "UNIQUE"), Option("B", "DISTINCT"), Option("C", "GROUP"), Option("D", "FILTER")),
        answer = listOf("B"),
        analysis = "SELECT DISTINCT 可去除结果集中的重复记录。"
    )
    val q9 = Question(
        id = "$bankId-q09", number = "9", type = QuestionType.SINGLE,
        question = "OSI 七层模型中，IP 协议工作在哪一层？",
        options = listOf(Option("A", "物理层"), Option("B", "数据链路层"), Option("C", "网络层"), Option("D", "传输层")),
        answer = listOf("C"),
        analysis = "IP 负责跨网络寻址与路由转发，工作在网络层。"
    )
    val q10 = Question(
        id = "$bankId-q10", number = "10", type = QuestionType.SINGLE,
        question = "在 Linux 进程状态中，已终止但父进程尚未调用 wait 回收的是？",
        options = listOf(Option("A", "就绪进程"), Option("B", "运行进程"), Option("C", "僵尸进程"), Option("D", "守护进程")),
        answer = listOf("C"),
        analysis = "僵尸进程（Zombie）退出后仍保留进程表项等待父进程读取退出状态。"
    )
    val q11 = Question(
        id = "$bankId-q11", number = "11", type = QuestionType.SINGLE,
        question = "有序数组使用二分查找的时间复杂度为多少？",
        options = listOf(Option("A", "O(1)"), Option("B", "O(log n)"), Option("C", "O(n)"), Option("D", "O(n²)")),
        answer = listOf("B"),
        analysis = "与第 7 题考查点高度相似（刻意保留供 AI 查重功能测试）。"
    )
    val q12 = Question(
        id = "$bankId-q12", number = "12", type = QuestionType.MULTIPLE,
        question = "以下属于常见 HTTP 请求方法的有？",
        options = listOf(Option("A", "GET"), Option("B", "POST"), Option("C", "PUT"), Option("D", "PING")),
        answer = listOf("A", "B", "C"),
        analysis = "GET、POST、PUT 均为标准 HTTP 方法；PING 属于 ICMP 协议。"
    )
    val q13 = Question(
        id = "$bankId-q13", number = "13", type = QuestionType.MULTIPLE,
        question = "关于数据库索引的说法，正确的有哪些？",
        options = listOf(
            Option("A", "索引可以显著加快查询检索速度"),
            Option("B", "索引过多会增加写入与更新的维护开销"),
            Option("C", "B+ 树是 MySQL InnoDB 最常用的索引结构"),
            Option("D", "给所有字段都建索引一定能提升整体性能")
        ),
        answer = listOf("A", "B", "C"),
        analysis = "索引并非越多越好，过多索引会拖慢 INSERT/UPDATE 并占用磁盘空间。"
    )
    val q14 = Question(
        id = "$bankId-q14", number = "14", type = QuestionType.JUDGE,
        question = "HTTPS 是在 HTTP 与 TCP 之间增加了 TLS/SSL 安全层。",
        options = listOf(Option("A", "正确"), Option("B", "错误")),
        answer = listOf("正确"),
        analysis = "HTTPS 通过 TLS/SSL 提供加密传输、完整性校验与身份认证。"
    )
    val q15 = Question(
        id = "$bankId-q15", number = "15", type = QuestionType.JUDGE,
        question = "UDP 协议提供可靠的、面向连接的字节流传输服务。",
        options = listOf(Option("A", "正确"), Option("B", "错误")),
        answer = listOf("错误"),
        analysis = "UDP 是无连接、不可靠的数据报协议；可靠传输由 TCP 提供。"
    )
    val q16 = Question(
        id = "$bankId-q16", number = "16", type = QuestionType.SINGLE,
        question = "在二叉搜索树中，哪种遍历方式可以得到递增有序序列？",
        options = listOf(Option("A", "前序遍历"), Option("B", "中序遍历"), Option("C", "后序遍历"), Option("D", "层序遍历")),
        answer = listOf("B"),
        analysis = "二叉搜索树满足左 < 根 < 右，中序遍历结果严格升序。"
    )
    val q17 = Question(
        id = "$bankId-q17", number = "17", type = QuestionType.SINGLE,
        question = "虚拟内存页面置换算法中，倾向淘汰最长时间未被访问页面的是？",
        options = listOf(Option("A", "FIFO"), Option("B", "LRU"), Option("C", "随机置换"), Option("D", "最优置换")),
        answer = listOf("B"),
        analysis = "LRU（Least Recently Used）淘汰最近最久未使用的页面。"
    )
    val q18 = Question(
        id = "$bankId-q18", number = "18", type = QuestionType.BLANK,
        question = "DNS 域名解析服务默认使用的端口号是 ______。",
        answer = listOf("53"),
        analysis = "DNS 默认使用 UDP/TCP 53 端口。"
    )

    val questions = listOf(q1, q2, q3, q4, q5, q6, q7, q8, q9, q10, q11, q12, q13, q14, q15, q16, q17, q18)
    val notes = mapOf(
        q2.id to StudyNote(
            text = "总是把三次握手的 SYN 和四次挥手的 FIN 弄混。",
            reasons = setOf("概念混淆")
        ),
        q5.id to StudyNote(
            text = "审题漏看了「不会导致」，选成了互斥条件。",
            reasons = setOf("审题遗漏")
        ),
        q13.id to StudyNote(
            text = "多选题容易漏选 B 项，需要记住索引写开销。",
            reasons = setOf("知识点薄弱", "多选漏选")
        )
    )
    val practiced = listOf(q1, q2, q3, q4, q5, q8, q9, q10, q12, q13, q15, q16, q17).map { it.id }.toSet()

    banks.add(
        QuizBank(
            id = bankId,
            name = bankName,
            questions = questions,
            groupName = "测试题库",
            practicedIds = practiced,
            studyNotes = notes
        )
    )
    selectBanks(listOf(bankId))

    val now = System.currentTimeMillis()
    val seedWrong = listOf(
        Triple(q2, 4, WrongStatus.NOT_MASTERED.label) to "B",
        Triple(q5, 3, WrongStatus.NOT_MASTERED.label) to "A",
        Triple(q13, 3, WrongStatus.NOT_MASTERED.label) to "A",
        Triple(q10, 2, WrongStatus.NOT_MASTERED.label) to "D",
        Triple(q15, 2, WrongStatus.REVIEWING.label) to "正确",
        Triple(q4, 1, WrongStatus.NOT_MASTERED.label) to "A",
        Triple(q9, 1, WrongStatus.REVIEWING.label) to "D",
        Triple(q17, 1, WrongStatus.NOT_MASTERED.label) to "A"
    )
    seedWrong.forEachIndexed { idx, (meta, wrongAns) ->
        val (q, count, status) = meta
        wrongBook.add(
            WrongQuestionEntry(
                bankId = bankId,
                bankName = bankName,
                question = q,
                lastAnswer = listOf(wrongAns),
                source = if (idx % 2 == 0) "练习" else "考试",
                timestamp = now - (idx + 1) * 3_600_000L,
                wrongCount = count,
                rightCount = if (status == WrongStatus.REVIEWING.label) 1 else 0,
                streakCorrectCount = if (status == WrongStatus.REVIEWING.label) 1 else 0,
                lastWrongAt = now - (idx + 1) * 1_800_000L,
                status = status,
                reviewed = idx % 2 == 1,
                nextReviewAt = now - 60_000L
            )
        )
    }

    favoriteQuestions.add(FavoriteQuestionEntry(bankId, bankName, q2, now - 7_200_000L))
    favoriteQuestions.add(FavoriteQuestionEntry(bankId, bankName, q13, now - 3_600_000L))

    val rec1Time = now - 86_400_000L
    val rec1Results = listOf(
        StudyQuestionResult(q1, listOf("A"), correct = true, answerText = "A", sourceBankId = bankId, sourceBankName = bankName, elapsedMs = 6_000L),
        StudyQuestionResult(q2, listOf("B"), correct = false, answerText = "A", sourceBankId = bankId, sourceBankName = bankName, elapsedMs = 28_000L),
        StudyQuestionResult(q3, listOf("B"), correct = true, answerText = "B", sourceBankId = bankId, sourceBankName = bankName, elapsedMs = 8_000L),
        StudyQuestionResult(q4, listOf("A"), correct = false, answerText = "C", sourceBankId = bankId, sourceBankName = bankName, elapsedMs = 22_000L),
        StudyQuestionResult(q5, listOf("A"), correct = false, answerText = "C", sourceBankId = bankId, sourceBankName = bankName, elapsedMs = 35_000L),
        StudyQuestionResult(q8, listOf("B"), correct = true, answerText = "B", sourceBankId = bankId, sourceBankName = bankName, elapsedMs = 9_000L)
    )
    studyRecords.add(
        StudyRecord(
            id = "plus-seed-rec-1",
            bankId = bankId,
            bankName = bankName,
            source = "练习",
            title = "综合摸底练习",
            total = rec1Results.size,
            correct = rec1Results.count { it.correct },
            timestamp = rec1Time,
            durationSeconds = (rec1Results.sumOf { it.elapsedMs ?: 0L } / 1000L).toInt(),
            questionResults = rec1Results
        )
    )

    val rec2Time = now - 10_800_000L
    val rec2Results = listOf(
        StudyQuestionResult(q2, listOf("C"), correct = false, answerText = "A", sourceBankId = bankId, sourceBankName = bankName, elapsedMs = 24_000L, earnedScore = 0.0, maxScore = 1.0),
        StudyQuestionResult(q9, listOf("D"), correct = false, answerText = "C", sourceBankId = bankId, sourceBankName = bankName, elapsedMs = 17_000L, earnedScore = 0.0, maxScore = 1.0),
        StudyQuestionResult(q10, listOf("D"), correct = false, answerText = "C", sourceBankId = bankId, sourceBankName = bankName, elapsedMs = 31_000L, earnedScore = 0.0, maxScore = 1.0),
        StudyQuestionResult(q12, listOf("A", "B", "C"), correct = true, answerText = "A / B / C", sourceBankId = bankId, sourceBankName = bankName, elapsedMs = 14_000L, earnedScore = 1.0, maxScore = 1.0),
        StudyQuestionResult(q13, listOf("A"), correct = false, answerText = "A / B / C", sourceBankId = bankId, sourceBankName = bankName, elapsedMs = 42_000L, earnedScore = 0.0, maxScore = 1.0),
        StudyQuestionResult(q15, listOf("正确"), correct = false, answerText = "错误", sourceBankId = bankId, sourceBankName = bankName, elapsedMs = 12_000L, earnedScore = 0.0, maxScore = 1.0),
        StudyQuestionResult(q16, listOf("B"), correct = true, answerText = "B", sourceBankId = bankId, sourceBankName = bankName, elapsedMs = 10_000L, earnedScore = 1.0, maxScore = 1.0),
        StudyQuestionResult(q17, listOf("A"), correct = false, answerText = "B", sourceBankId = bankId, sourceBankName = bankName, elapsedMs = 26_000L, earnedScore = 0.0, maxScore = 1.0)
    )
    studyRecords.add(
        StudyRecord(
            id = "plus-seed-rec-2",
            bankId = bankId,
            bankName = bankName,
            source = "考试",
            title = "模拟自测考试",
            total = rec2Results.size,
            correct = rec2Results.count { it.correct },
            timestamp = rec2Time,
            durationSeconds = (rec2Results.sumOf { it.elapsedMs ?: 0L } / 1000L).toInt(),
            earnedScore = rec2Results.count { it.correct }.toDouble(),
            totalScore = rec2Results.size.toDouble(),
            questionResults = rec2Results
        )
    )

    persistNow()
    seedPrefs.edit().putBoolean("plus_sample_seeded_v1", true).apply()
}
