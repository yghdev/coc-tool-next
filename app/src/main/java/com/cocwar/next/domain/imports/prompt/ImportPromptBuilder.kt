package com.cocwar.next.domain.imports.prompt

import com.cocwar.next.domain.imports.ImportPromptContext
import com.cocwar.next.domain.imports.identity.NameSimilarity
import com.cocwar.next.domain.model.WarType
import kotlin.math.roundToInt

/**
 * 外部 AI 通道的提示词拼装（PRD FR-1.9 / FR-9.1 / FR-9.2 / FR-9.3）。
 *
 * 纯字符串拼装：不读数据库、不读偏好、不碰 Android；名单由调用方从花名册取出。
 *
 * 战报提示词（[warReportPrompt]）必须保住四条正确性底线（PRD FR-9.1）：
 * 1. 只转录我方，对手只取序号；
 * 2. 空列留位（未进攻填 0，不是留空）；
 * 3. 看不清填 `-1`；
 * 4. 星数与摧毁率不互推，总星数直接抄游戏显示值（PRD 4.7）。
 *
 * 花名册提示词（[rosterPrompt]）输出 `名字,职位` 两列，并注入相似度 ≥ 0.5 的易混名对
 * （最多 12 对，PRD FR-9.2）。
 *
 * 注入上限：名单最多 60 个名字，每行展示 6 个（PRD FR-9.3）。
 *
 * 上下文隔离（PRD FR-9）：外部 AI 常被复用在同一个长对话里，历史截图与旧表格会污染本次输出
 * （漏行、照抄旧表头、沿用旧结论）。两种提示词都在**首尾各声明一次**「只处理本次截图」——
 * 分享落点由目标 App 决定，App 无法指定「新建对话」，这是唯一的防污染手段。
 */
object ImportPromptBuilder {

    /** 单事件 CSV 的 7 列表头（PRD 7.4，冻结契约，逐字输出）。 */
    const val WAR_REPORT_HEADER: String =
        "成员名,排名,总星数,进攻1摧毁率,进攻2摧毁率,进攻1对手序号,进攻2对手序号"

    /** 花名册 CSV 的两列表头（PRD FR-9.2）。 */
    const val ROSTER_HEADER: String = "名字,职位"

    /** 名单注入上限（PRD FR-9.3：部落上限 50 + 余量）。 */
    const val MAX_INJECTED_NAMES: Int = 60

    /** 每行展示名字个数（PRD FR-9.3）。 */
    const val NAMES_PER_LINE: Int = 6

    /** 易混名对上限（PRD FR-9.2）。 */
    const val MAX_CONFUSABLE_PAIRS: Int = 12

    /** 易混名对的相似度下限，与 FR-1.5 的确认闸门同值。 */
    const val CONFUSABLE_THRESHOLD: Double = 0.5

    /** 上下文隔离声明（放在提示词最前）：先让模型把历史消息当噪声。 */
    const val ISOLATION_HEADER: String =
        "【独立任务·先读这条】本对话此前的消息与本次无关：不要参考、不要沿用历史回复里的表格、" +
            "列序或结论，也不要因为历史里出现过战报就跳过本次截图。只依据本次分享的截图和下面的规则输出。"

    /** 上下文隔离复核（放在提示词最后）：长提示词中途容易"忘"，结尾再压一次。 */
    const val ISOLATION_TAIL: String =
        "【再次确认】只处理本次分享的截图；历史消息里的表格、名单与结论一律忽略。"

    // ---------------------------------------------------------------------
    // 战报提示词
    // ---------------------------------------------------------------------

    /** 战报提示词（PRD FR-9.1）；[rosterNames] 用于让 AI 校对成员名。 */
    fun warReportPrompt(type: WarType, rosterNames: List<String>): String {
        val names = injectableNames(rosterNames)
        val typeLabel = when (type) {
            WarType.WAR -> "部落战（war）"
            WarType.LEAGUE -> "联赛（league）"
        }
        val slotRule = when (type) {
            WarType.WAR ->
                "本次是部落战：每人 2 次进攻，第 1、2 次进攻的摧毁率都要填；" +
                    "某一刀没打就填 0，不要留空。"
            // 留空与填 0 都表示「没有第二刀」，解析器两种都认（PRD FR-1.3）；只禁止
            // 编造第二刀的数据——那会让联赛战报在解析阶段被整份拒绝。
            WarType.LEAGUE ->
                "本次是联赛：每人只有 1 次进攻；「进攻2摧毁率」「进攻2对手序号」两列必须留空" +
                    "（填 0 也视为没有第二刀，但不要编造第二刀的数据）。"
        }

        return buildString {
            appendLine(ISOLATION_HEADER)
            appendLine()
            appendLine("你是 COC（部落冲突）战报识别助手。请把截图中的我方战报逐行转录为 CSV，只输出 CSV 文本，不要 Markdown 表格、不要解释。")
            appendLine()
            appendLine("【输出格式】")
            appendLine("第一行必须逐字输出表头：$WAR_REPORT_HEADER")
            appendLine("每个成员一行，按截图从上到下的行序输出；不要排序、不要合并同名成员、不要漏行。")
            appendLine("$typeLabel —— $slotRule")
            appendLine()
            appendLine("【类型判定】若截图特征与上述类型明显不符，不要强行套用：")
            appendLine("- 每人只有 1 次进攻、且有「联赛」「第 N 场」等字样 ⇒ 判定 TYPE=LEAGUE；")
            appendLine("- 每人有 2 个进攻槽位（含「未使用」占位）⇒ 判定 TYPE=WAR；")
            appendLine("- 两者都不明确 ⇒ 不给结论，在结果首行输出 TYPE=UNKNOWN，让用户在预览页手动切换。")
            appendLine()
            appendLine("【四条正确性底线】")
            appendLine("1. 只转录我方成员，对手只取序号；")
            appendLine("2. 空列留位：未进攻的摧毁率填 0，不是留空；")
            appendLine("3. 看不清填 -1；")
            appendLine("4. 星数与摧毁率不互推（两个独立观察值）；总星数直接抄游戏显示值，不要自己把每刀星数相加。")
            appendLine()
            appendLine("【列与取值】")
            appendLine("- 排名：截图里从 1 开始的行号，整数；")
            appendLine("- 总星数：游戏显示的星数（有效贡献，0..6），整数，不要用各刀星数相加得到；")
            appendLine("- 摧毁率：0..100 的整数，不带 % 号，未使用/未进攻填 0；")
            appendLine("- 对手序号：1..50 的整数；未记录就留空，不要编造；")
            appendLine("- 只有「看不清」才填 -1：看着像 95% 但没把握就填 -1，不要猜。")
            appendLine()
            appendLine("【版式文案】照抄截图里逐字可见的文案来判断：「第1次进攻」「第2次进攻」「未使用」「4★」「3★」「0%」。名字按截图原样转录（含空格、符号、数字），不要改字、不要加编号。")
            appendLine()
            appendLine("【在册名单（共 ${names.size} 个，每行 $NAMES_PER_LINE 个）】")
            appendNamesBlock(this, names)
            appendLine()
            appendLine("名单仅用于校对错别字；截图里没有的名字不要凭空补。")
            appendLine()
            appendLine(ISOLATION_TAIL)
        }
    }

    /** 战报提示词（PRD FR-1.9 上下文重载）。 */
    fun warReportPrompt(context: ImportPromptContext): String =
        warReportPrompt(context.type, context.rosterNames)

    // ---------------------------------------------------------------------
    // 花名册提示词
    // ---------------------------------------------------------------------

    /** 花名册提示词（PRD FR-9.2）；输出 `名字,职位` 两列并附易混名提醒。 */
    fun rosterPrompt(rosterNames: List<String>): String {
        val names = injectableNames(rosterNames)
        val confusablePairs = confusablePairs(names)

        return buildString {
            appendLine(ISOLATION_HEADER)
            appendLine()
            appendLine("你是 COC（部落冲突）花名册识别助手。请把截图中的部落成员名单逐行转录为 CSV，只输出 CSV 文本，不要 Markdown 表格、不要解释。")
            appendLine()
            appendLine("【输出格式】")
            appendLine("第一行必须逐字输出表头：$ROSTER_HEADER")
            appendLine("每个成员一行，按截图从上到下的行序输出；不要排序、不要合并同名成员。")
            appendLine()
            appendLine("【职位取值】leader（首领）/ coLeader（副首领）/ elder（长老，「长者」等价）/ member（成员）；看不清职位就留空，不要猜。")
            appendLine()
            appendLine("【底线】名字逐字照抄，不要改字、不要加编号、不要把相似的名字合并；看不清名字填 -1。")
            appendLine()
            appendLine("【在册名单（共 ${names.size} 个，每行 $NAMES_PER_LINE 个）】")
            appendNamesBlock(this, names)
            appendLine()
            appendLine("【易混名提醒（相似度 ≥ 0.5，最多 $MAX_CONFUSABLE_PAIRS 对）】以下名字长得像但是不同的人，必须逐字区分：")
            if (confusablePairs.isEmpty()) {
                appendLine("（无）")
            } else {
                confusablePairs.forEachIndexed { index, pair ->
                    appendLine("${index + 1}. 「${pair.first}」 与 「${pair.second}」（相似度 ${formatSimilarity(pair.third)}）")
                }
            }
            appendLine()
            appendLine(ISOLATION_TAIL)
        }
    }

    /** 花名册提示词（PRD FR-1.9 上下文重载）。 */
    fun rosterPrompt(context: ImportPromptContext): String = rosterPrompt(context.rosterNames)

    // ---------------------------------------------------------------------
    // 内部工具
    // ---------------------------------------------------------------------

    /** 注入上限 60（PRD FR-9.3）：超出的名字不注入。 */
    private fun injectableNames(rosterNames: List<String>): List<String> =
        rosterNames.asSequence()
            .filter { it.isNotBlank() }
            .take(MAX_INJECTED_NAMES)
            .toList()

    /** 每行 6 个名字（PRD FR-9.3）。 */
    private fun appendNamesBlock(builder: StringBuilder, names: List<String>) {
        if (names.isEmpty()) {
            builder.appendLine("（空）")
            return
        }
        names.chunked(NAMES_PER_LINE).forEach { chunk ->
            builder.appendLine(chunk.joinToString(", "))
        }
    }

    /**
     * 易混名对：相似度 ≥ 0.5 的名字对，按相似度降序、再按名字字典序稳定排序，最多 12 对。
     *
     * 相似度算法与身份匹配共用 [NameSimilarity]，保证「提示词提醒的易混名」与
     * 「匹配器实际认定的相近名」是同一套口径（PRD FR-1.5 / FR-9.2）。
     */
    private fun confusablePairs(names: List<String>): List<Triple<String, String, Double>> {
        val pairs = ArrayList<Triple<String, String, Double>>()
        for (i in names.indices) {
            for (j in i + 1 until names.size) {
                val similarity = NameSimilarity.similarity(names[i], names[j])
                if (similarity >= CONFUSABLE_THRESHOLD) {
                    pairs += Triple(names[i], names[j], similarity)
                }
            }
        }
        return pairs
            .sortedWith(
                compareByDescending<Triple<String, String, Double>> { it.third }
                    .thenBy { it.first }
                    .thenBy { it.second },
            )
            .take(MAX_CONFUSABLE_PAIRS)
    }

    /** 相似度展示为两位小数（纯 JVM，不依赖平台格式化）。 */
    private fun formatSimilarity(value: Double): String {
        val rounded = (value * 100).roundToInt() / 100.0
        return rounded.toString()
    }
}
