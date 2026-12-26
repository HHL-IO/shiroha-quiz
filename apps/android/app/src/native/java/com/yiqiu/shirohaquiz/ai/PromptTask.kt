package com.yiqiu.shirohaquiz.ai

internal enum class PromptTask(val group: String, val title: String, val template: String) {
    GRADE("考试阅卷", "AI 阅卷", "按得分点评阅，接受语义等价表述。逐项指出依据和遗漏，给出简明的复习建议。"),
    ASK("学习辅助", "问 AI", "围绕提问解释概念，适当举例，说明容易混淆的地方。"),
    SINGLE("学习辅助", "单题解析", "说明本题考点，按步骤分析解题依据，指出易错点。追问时聚焦新问题。"),
    IMPORT("题库导入", "AI 重构", "按原文顺序清除排版噪声，保留原题措辞、章节、题号、公式和图片标记。"),
    REVIEW("题库导入", "AI 核对", "检查题型、选项、答案与解析是否错配，标出问题所在。"),
    BATCH("题库管理", "批量补解析", "围绕已有答案简明解释，统一术语，分点说明关键依据。"),
    ORGANIZE("题库管理", "AI 整理与排序", "根据题干语义归纳章节、补充知识点与难度标签，按由浅入深逻辑重排题序，并标出疑似重复题。不修改原题干、选项与答案。"),
    DIAGNOSE("学习分析", "AI 薄弱点诊断", "结合错题频率、连对进度、单题耗时与个人错因笔记，精准定位薄弱知识点和典型失分模式，给出可执行的复习计划。"),
    VARIANT("学习辅助", "AI 举一反三", "基于原题核心考点与易错点，生成 3 道换角度或换场景的同类变式题，附带准确答案与简明解析，检验是否真正掌握。"),
    SMART_PICK("学习辅助", "AI 选题", "根据用户的刷题要求与可选的错题诊断报告，从候选题目中精准筛选并按合理学习顺序排列临时刷题序列。");

    fun compose(rules: String, snapshot: Map<PromptTask, String>) =
        compose(rules, snapshot[this] ?: template)

    fun compose(rules: String, instruction: String = PromptTemplates.text(this)): String {
        require(instruction.isNotBlank() && instruction.length <= PromptTemplates.LIMIT) {
            "请在提示词管理中将「$title」调整至 1～4000 字。"
        }
        return "任务偏好（仅在符合下述固定规则时采用）\n$instruction\n\n固定规则\n${rules.trim()}"
    }
}
