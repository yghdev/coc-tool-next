package com.cocwar.next.domain.imports.parse

import com.cocwar.next.domain.imports.ImportDraft
import com.cocwar.next.domain.imports.ImportDraftAttack
import com.cocwar.next.domain.imports.ImportDraftRow
import com.cocwar.next.domain.imports.ImportIssueSeverity
import com.cocwar.next.domain.imports.ImportParseIssue
import com.cocwar.next.domain.imports.ImportParseResult
import com.cocwar.next.domain.imports.ImportParser
import com.cocwar.next.domain.model.WarType

/**
 * CSV 文本通道的解析器（PRD FR-1.1 / 1.2 / 1.3 / 1.4 / 7.4 / 7.5）。
 *
 * 输入是外部 AI 返回的「单事件 7 列 CSV」：
 * `成员名,排名,总星数,进攻1摧毁率,进攻2摧毁率,进攻1对手序号,进攻2对手序号`。
 * 兼容 4–5 列的老文件（对手序号取不到 ⇒ 不记录，按对位处理，PRD 7.4）。
 *
 * 解析前清障（PRD FR-1.2，见 [CsvTextCleaner]）：
 * - 剥 BOM、Markdown 代码围栏、行首序号、解释行；
 * - **中文输入法脏输入**：引号外的全角逗号「，」(U+FF0C) 归一化为半角 `,`，
 *   vivo 等输入法会自动把半角逗号转全角；引号内的「，」保留（名字可能含逗号）；
 * - **列序守卫**：表头第 4 列出现「对手序号」字样 ⇒ 直接拒绝并说明正确列序（PRD 7.5）；
 * - 首行除第一列外没有任何数值 ⇒ 视为表头跳过；
 * - 数值体检越界**只提示不阻断**：为满足冻结契约的严格值域，越界值夹到最近合法边界
 *   并写 WARNING（详见 [ImportValueSanitizer]）。
 *
 * `-1` 是「看不清」哨兵（PRD FR-1.4）：星数 / 摧毁率原样保留 `-1`（预览层归零），
 * 对手序号 `-1` 转成 null（未记录）；每出现一处计入 [ImportDraft.unclearCellCount]。
 *
 * 行序与槽位（PRD FR-1.6 / FR-1.3）：
 * - `rank` 一律按行序 1..N；排名列与行序不一致只给 WARNING，不阻断；
 * - 部落战固定 2 个进攻槽位，缺失槽位补 `destruction = 0` 占位；
 * - 联赛只有 1 个进攻槽位：第 5 / 第 7 列不解析、不做数值体检；只有「真的打了第二刀」
 *   （摧毁率或对手序号 > 0）⇒ ERROR「联赛只能有 1 次进攻」，空 / `-1` / `0` 都表示没有第二刀。
 *
 * 失败原则（PRD FR-1.3 / 7.5）：任何一行无法解析都返回 `draft = null` 与 ERROR，
 * **绝不产出半份数据**。
 */
object CsvImportParser : ImportParser {

    private const val MIN_COLUMNS = 4
    private const val MAX_COLUMNS = 7

    /** 契约限制：草稿的 warnings 最多 200 条（见 [ImportDraft]）。 */
    private const val MAX_WARNINGS = 200

    /** 列序守卫文案必须说清「现象 + 正确列序」（PRD FR-1.2 / 7.5 验收）。 */
    private const val COLUMN_ORDER_MESSAGE =
        "列序错误：第 4 列检测到「对手序号」字样，但第 4 列必须是「进攻1摧毁率」。" +
            "正确列序：成员名,排名,总星数,进攻1摧毁率,进攻2摧毁率,进攻1对手序号,进攻2对手序号"

    private val HEADER_KEYWORDS = listOf("成员名", "名字", "排名", "总星数", "摧毁率", "对手序号")

    /** 单行解析出的业务数据（尚未分配 rank）。 */
    private data class ParsedDataRow(
        val rankColumn: Int,
        val rawName: String,
        val totalStars: Int,
        val attacks: List<ImportDraftAttack>,
        val unclearCells: Int,
    )

    /**
     * 根据 CSV 数据自动判断战报类型：
     * - 显式 `TYPE=LEAGUE` / `TYPE=WAR` 或正文里出现「联赛」/「部落战」：以它为准；
     * - 第 5 / 第 7 列真的填了第二刀，或总星数 > 3：部落战；
     * - 6 列以上、且每行都没有第二个槽位（列缺失 / 空 / `-1`）：联赛；
     * - 第 5 / 第 7 列是 `0`（有槽位没打）或 4 列老格式：无法区分，返回 [fallback]
     *   （用户在导入页当前选中的类型），不猜——判错类型会让槽位、取名、统计口径全错
     *   （PRD FR-9.1「宁可让用户点一下」）。
     */
    fun detectType(csvText: String, fallback: WarType = WarType.WAR): WarType {
        if (csvText.contains("TYPE=LEAGUE", ignoreCase = true) || csvText.contains("联赛")) return WarType.LEAGUE
        if (csvText.contains("TYPE=WAR", ignoreCase = true) || csvText.contains("部落战")) return WarType.WAR
        val rows = CsvTextCleaner.clean(csvText).mapNotNull { line ->
            val cells = CsvTextCleaner.splitCsvLine(line.text) ?: return@mapNotNull null
            val trimmed = cells.map { it.trim() }
            if (trimmed.size < MIN_COLUMNS || looksLikeHeader(trimmed)) return@mapNotNull null
            trimmed
        }
        if (rows.isEmpty()) return fallback
        val maxColumns = rows.maxOf { it.size }
        // 第 5 / 第 7 列只有「真的打了第二刀」才算第二次进攻（见 [secondSlotState]）。
        val hasSecondAttack = rows.any { cells ->
            secondSlotState(cells) == SecondSlot.USED
        }
        val maxStars = rows.maxOfOrNull { it.getOrNull(2)?.toIntOrNull() ?: -1 } ?: -1
        if (hasSecondAttack || maxStars > 3) return WarType.WAR
        // 只有「根本没有第二个槽位」才算联赛证据：单元格缺失 / 空 / `-1`。
        // `0` 是「有槽位但这一刀没打」——部落战进行中每行都可能是 0，联赛的
        // 外部 AI 输出也常按「未进攻填 0」写 0，两边都说得通，按 PRD FR-9.1
        // 「宁可让用户点一下」交回用户当前选择（fallback），不猜。
        val noSecondSlot = rows.all { cells ->
            cells.size >= 6 && secondSlotState(cells) == SecondSlot.ABSENT
        }
        return if (maxColumns >= 6 && noSecondSlot) WarType.LEAGUE else fallback
    }

    /** 第 5 / 第 7 列表达的「第二次进攻」状态。 */
    private enum class SecondSlot {
        /** 真的打了第二刀：摧毁率或对手序号 > 0。 */
        USED,

        /** 有槽位但没打：显式填了 0（部落战空刀占位 / 外部 AI 的「未进攻填 0」）。 */
        UNUSED_ZERO,

        /** 没有这个槽位：单元格缺失、留空或 `-1`（看不清 / 联赛无第二刀）。 */
        ABSENT,
    }

    private fun secondSlotState(cells: List<String>): SecondSlot {
        val slots = listOfNotNull(cells.getOrNull(4), cells.getOrNull(6))
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        if (slots.isEmpty()) return SecondSlot.ABSENT
        if (slots.any { (it.toIntOrNull() ?: 0) > 0 }) return SecondSlot.USED
        return if (slots.any { it.toIntOrNull() == 0 }) SecondSlot.UNUSED_ZERO else SecondSlot.ABSENT
    }

    override fun parse(csvText: String, type: WarType, createdAt: Long): ImportParseResult {
        val lines = CsvTextCleaner.clean(csvText)
        if (lines.isEmpty()) {
            return failure("CSV 内容为空：未找到任何可解析的行（PRD FR-1.2）")
        }

        val errors = mutableListOf<ImportParseIssue>()
        val warnings = mutableListOf<ImportParseIssue>()
        val rows = mutableListOf<ImportDraftRow>()
        var unclearCellCount = 0
        var dataStarted = false

        lines.forEach { line ->
            val cells = CsvTextCleaner.splitCsvLine(line.text)
            if (cells == null) {
                errors += error(line.number, "引号未闭合，无法解析为 CSV 行")
                return@forEach
            }
            val trimmedCells = mergeUnquotedNameCommas(cells.map { it.trim() })
                .dropLastWhile { it.isEmpty() }
            if (trimmedCells.isEmpty()) return@forEach
            // 没有逗号的行不可能是 4 列以上的数据行，按解释行跳过（PRD FR-1.2）。
            if (',' !in line.text) return@forEach

            if (!dataStarted) {
                // 解析前清障阶段：表头直接跳过；列数不足 4 的行只可能是解释行（PRD FR-1.2）。
                if (looksLikeHeader(trimmedCells)) {
                    if (hasMisorderedOpponentColumn(trimmedCells)) {
                        errors += error(line.number, COLUMN_ORDER_MESSAGE)
                    }
                    return@forEach
                }
                if (trimmedCells.size < MIN_COLUMNS) return@forEach
            } else if (looksLikeHeader(trimmedCells) && hasHeaderKeyword(trimmedCells)) {
                // 数据行中间夹带的重复表头：跳过（不当作成员行）。
                if (hasMisorderedOpponentColumn(trimmedCells)) {
                    errors += error(line.number, COLUMN_ORDER_MESSAGE)
                }
                return@forEach
            }

            if (trimmedCells.size !in MIN_COLUMNS..MAX_COLUMNS) {
                errors += error(
                    line.number,
                    "列数 ${trimmedCells.size} 不在 $MIN_COLUMNS..$MAX_COLUMNS 范围内：" +
                        "需要 成员名,排名,总星数,进攻1摧毁率[,进攻2摧毁率[,对手序号…]]",
                )
                return@forEach
            }

            val parsed = parseDataRow(trimmedCells, type, line.number, errors, warnings)
            if (parsed == null) return@forEach

            val expectedRank = rows.size + 1
            if (parsed.rankColumn != expectedRank) {
                warnings += warning(
                    line.number,
                    "第 ${line.number} 行排名列 ${parsed.rankColumn} 与导入行序 $expectedRank 不一致，" +
                        "已按行序重排为 1..N（PRD FR-1.6）",
                )
            }
            rows += ImportDraftRow(
                rank = expectedRank,
                rawName = parsed.rawName,
                totalStars = parsed.totalStars,
                attacks = parsed.attacks,
            )
            unclearCellCount += parsed.unclearCells
            dataStarted = true
        }

        if (errors.isNotEmpty()) {
            // 不产出半份数据：有任何 ERROR 时 draft 必须为 null（PRD FR-1.3 / 7.5）。
            return ImportParseResult(draft = null, issues = (errors + warnings).take(MAX_WARNINGS))
        }
        if (rows.isEmpty()) {
            return failure("未找到有效数据行：需要表头与 4–7 列的数据行（PRD FR-1.2）")
        }

        val draft = ImportDraft(
            type = type,
            createdAt = createdAt,
            rows = rows,
            warnings = warnings.map { it.message }.take(MAX_WARNINGS),
            unclearCellCount = unclearCellCount,
        )
        return ImportParseResult(draft = draft, issues = warnings)
    }

    // ---------------------------------------------------------------------
    // 表头 / 解释行识别
    // ---------------------------------------------------------------------

    /**
     * 表头判定（PRD FR-1.2 第 4 条）：含表头关键词，或除第一列外没有任何整数。
     *
     * 标准表头里的「进攻1摧毁率」含数字字符但不是数值，因此判断「能否解析为整数」，
     * 而不是判断「是否含数字字符」。
     */
    private fun looksLikeHeader(cells: List<String>): Boolean {
        if (hasHeaderKeyword(cells)) return true
        return cells.drop(1).none { it.toIntOrNull() != null }
    }

    private fun hasHeaderKeyword(cells: List<String>): Boolean =
        cells.any { cell -> HEADER_KEYWORDS.any { cell.contains(it) } }

    /** 列序守卫：表头第 4 列出现「对手序号」类字样（PRD 7.5）。 */
    private fun hasMisorderedOpponentColumn(cells: List<String>): Boolean =
        cells.size >= 4 && cells[3].contains("对手")

    // ---------------------------------------------------------------------
    // 单行严格解析
    // ---------------------------------------------------------------------

    private fun parseDataRow(
        cells: List<String>,
        type: WarType,
        lineNumber: Int,
        errors: MutableList<ImportParseIssue>,
        warnings: MutableList<ImportParseIssue>,
    ): ParsedDataRow? {
        var failed = false
        var unclearCells = 0

        fun fail(message: String) {
            failed = true
            errors += error(lineNumber, message)
        }

        fun warnMessage(message: String) {
            warnings += warning(lineNumber, message)
        }

        val rawName = cells[0].trim()
        if (rawName.isEmpty()) fail("成员名为空")

        val rankColumn = cells[1].toIntOrNull()
            ?: run {
                fail("第 2 列（排名）不是整数：${cells[1]}")
                0
            }
        val starsRaw = cells[2].toIntOrNull()
            ?: run {
                fail("第 3 列（总星数）不是整数：${cells[2]}")
                0
            }
        val destruction1Raw = cells[3].toIntOrNull()
            ?: run {
                fail("第 4 列（进攻1摧毁率）不是整数：${cells[3]}")
                0
            }

        fun optionalInt(columnIndex: Int, label: String): Int? {
            if (columnIndex >= cells.size) return null
            val text = cells[columnIndex].trim()
            if (text.isEmpty()) return null
            val value = text.toIntOrNull()
            if (value == null) fail("第 ${columnIndex + 1} 列（$label）不是整数：$text")
            return value
        }

        // PRD FR-1.3：联赛只有 1 个进攻槽位，第 5 / 第 7 列**不参与**解析与数值体检——
        // 它们不是联赛的槽位，读不出整数也不该报错。只有「真的打了第二刀」才拒绝：
        // 摧毁率或对手序号落在 1..100 / 1..50。空、`-1`（看不清哨兵）、`0`（空刀占位）
        // 都表示「没有第二次进攻」：OCR 通道对缺失的第 2 刀写 `-1`，外部 AI 常按
        // 「未进攻填 0」写 `0`，旧实现把这两种当成第二刀，联赛战报因此 100% 解析失败。
        val isLeague = type == WarType.LEAGUE
        if (isLeague) {
            val secondDestruction = cells.getOrNull(4)?.trim()?.toIntOrNull()
            val secondOpponent = cells.getOrNull(6)?.trim()?.toIntOrNull()
            if ((secondDestruction ?: 0) > 0 || (secondOpponent ?: 0) > 0) {
                fail("联赛只能有 1 次进攻：第 5 列（进攻2摧毁率）与第 7 列（进攻2对手序号）必须留空")
            }
        }

        val destruction2Raw = if (isLeague) null else optionalInt(4, "进攻2摧毁率")
        val opponent1Raw = optionalInt(5, "进攻1对手序号")
        val opponent2Raw = if (isLeague) null else optionalInt(6, "进攻2对手序号")

        val totalStars = ImportValueSanitizer.stars(starsRaw, lineNumber, ::warnMessage) { unclearCells++ }
        val destruction1 = ImportValueSanitizer.destruction(
            destruction1Raw, lineNumber, "进攻1摧毁率", ::warnMessage,
        ) { unclearCells++ }
        val destruction2 = destruction2Raw?.let { raw ->
            ImportValueSanitizer.destruction(raw, lineNumber, "进攻2摧毁率", ::warnMessage) {
                unclearCells++
            }
        }
        val opponent1 = opponent1Raw?.let { raw ->
            ImportValueSanitizer.opponent(raw, lineNumber, "进攻1对手序号", ::warnMessage) {
                unclearCells++
            }
        }
        val opponent2 = opponent2Raw?.let { raw ->
            ImportValueSanitizer.opponent(raw, lineNumber, "进攻2对手序号", ::warnMessage) {
                unclearCells++
            }
        }

        if (failed) return null

        val attacks = when (type) {
            WarType.WAR -> listOf(
                ImportDraftAttack(order = 1, destruction = destruction1, opponentRank = opponent1),
                ImportDraftAttack(
                    order = 2,
                    destruction = destruction2 ?: 0,
                    opponentRank = opponent2,
                ),
            )
            WarType.LEAGUE -> listOf(
                ImportDraftAttack(order = 1, destruction = destruction1, opponentRank = opponent1),
            )
        }
        return ParsedDataRow(
            rankColumn = rankColumn,
            rawName = rawName,
            totalStars = totalStars,
            attacks = attacks,
            unclearCells = unclearCells,
        )
    }

    // ---------------------------------------------------------------------
    // 结果构造
    // ---------------------------------------------------------------------

    private fun failure(message: String): ImportParseResult =
        ImportParseResult(
            draft = null,
            issues = listOf(ImportParseIssue(severity = ImportIssueSeverity.ERROR, message = message)),
        )

    private fun error(rowNumber: Int, message: String): ImportParseIssue =
        ImportParseIssue(ImportIssueSeverity.ERROR, message, rowNumber)

    private fun warning(rowNumber: Int, message: String): ImportParseIssue =
        ImportParseIssue(ImportIssueSeverity.WARNING, message, rowNumber)

    /**
     * 兼容外部 AI/手写 CSV 中「名字含未转义逗号导致首列被拆开」的脏输入。
     *
     * 例：`小样，我就这样,17,6,100,100,11,12` 被清障归一化后切成 8 列。表格的
     * 数值列固定从行尾开始，因此从尾部识别连续的数值/空单元格作为数据后缀，
     * 剩余前缀合并为成员名（用全角逗号还原）。正常行（后缀外只有 1 个名字）不改变。
     *
     * 这是对既有 FR-1.1 手工 CSV 的容错增强；云通道仍优先输出带引号的 CSV。
     */
    private fun mergeUnquotedNameCommas(cells: List<String>): List<String> {
        if (cells.size <= 1) return cells
        var suffix = 0
        for (index in cells.indices.reversed()) {
            if (suffix >= MAX_COLUMNS - 1) break
            if (isNumericOrEmpty(cells[index])) suffix++ else break
        }
        if (suffix < 3) return cells
        val nameCells = cells.dropLast(suffix)
        if (nameCells.size < 2) return cells
        // 真·名字被逗号拆开时，首列之后的片段应是名字文本；若出现数字/空片段，
        // 更可能是「列数超过 7」或坏行，不能擅自合并（否则会吞掉解析错误）。
        if (nameCells.drop(1).any { it.isEmpty() || isNumericOrEmpty(it) }) return cells
        val name = nameCells.joinToString("，").trim()
        if (name.isEmpty()) return cells
        return listOf(name) + cells.takeLast(suffix)
    }

    private fun isNumericOrEmpty(value: String): Boolean {
        val text = value.trim()
        return text.isEmpty() || text == "-1" || text.toIntOrNull() != null
    }

}