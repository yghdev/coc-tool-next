package com.cocwar.next.domain.roster

import com.cocwar.next.domain.model.Role
import com.cocwar.next.domain.rule.roster.RoleNormalizer

/**
 * 批量更新（花名册硬替换）文本解析（PRD FR-6.8 / FR-6.9）。
 *
 * 输入是用户粘贴的游戏内成员列表：每行 `名字,职位` 或仅 `名字`。
 * **解析函数不抛异常**：无法识别的内容作为 `warnings` / `errors` 正常输出，供预览页逐条展示。
 *
 * 容错规则（PRD FR-6.9 七类脏输入）：
 * | 情况 | 处理 |
 * | ---- | ---- |
 * | 整行无逗号 | 视为只给名字，职位按 `member` |
 * | 职位无法识别（如「长老级」） | warning「职位「X」无法识别，已按成员处理」+ 落 `member` |
 * | 行首为空（第一个逗号前为空） | error「已忽略无法解析的行」，丢弃该行 |
 * | 同名两行 | 保留首次出现，后续记 warning |
 * | 表头行（`名字,职位` / `昵称` / `姓名` 等变体） | 自动跳过 |
 * | 「长者」/「长老」 | 由 [RoleNormalizer] 等价归一 |
 * | BOM / Markdown 围栏 | 自动剥离 |
 *
 * 另外兼容中文输入法转成的全角逗号「，」、多余列（记 warning 后取前两列）。
 */
object RosterBatchParser {

    private val LINE_BREAK = Regex("\\r\\n|\\r|\\n")

    /** 列分隔符：半角逗号是契约写法；全角逗号是中文输入法的常见脏输入。 */
    private val COLUMN_SEPARATOR = Regex("[,，]")

    /**
     * 按列切分，兼容 RFC 4180 引号：
     * - 引号内的半角/全角逗号、引号不参与分列（名字可含逗号）；
     * - 引号外仍兼容中文输入法的全角逗号；
     * - 引号未闭合时回退到简单分隔，保持旧脏输入行为（不抛异常）。
     */
    private fun splitCells(line: String): List<String> {
        if ('"' !in line) {
            // 无引号粘贴最容易踩的坑：名字本身含逗号，例如
            // 「小样,我就这样,长老」「A,B,首领」。最后一个逗号分隔符的后缀
            // 如果能识别为职位，就把前面全部内容当作名字，而不是按第一个逗号切坏。
            val lastHalf = line.lastIndexOf(',')
            val lastFull = line.lastIndexOf('，')
            val last = maxOf(lastHalf, lastFull)
            if (last >= 0) {
                val namePart = line.substring(0, last).trim()
                val rolePart = line.substring(last + 1).trim()
                val knownRole = rolePart.isEmpty() || RoleNormalizer.normalize(rolePart) != null
                if (namePart.isNotEmpty() && knownRole) {
                    return listOf(namePart, rolePart)
                }
            }
            return line.split(COLUMN_SEPARATOR).map { it.trim() }
        }
        val cells = ArrayList<String>()
        val current = StringBuilder()
        var inQuotes = false
        var index = 0
        while (index < line.length) {
            val ch = line[index]
            when {
                inQuotes -> {
                    if (ch == '"') {
                        if (index + 1 < line.length && line[index + 1] == '"') {
                            current.append('"')
                            index++
                        } else {
                            inQuotes = false
                        }
                    } else {
                        current.append(ch)
                    }
                }
                ch == '"' && current.isEmpty() -> inQuotes = true
                ch == '"' -> current.append(ch)
                ch == ',' || ch == '，' -> {
                    cells += current.toString()
                    current.clear()
                }
                else -> current.append(ch)
            }
            index++
        }
        if (inQuotes) return line.split(COLUMN_SEPARATOR).map { it.trim() }
        cells += current.toString()
        return cells.map { it.trim() }
    }

    /** 名字列表头变体。 */
    private val NAME_HEADERS = setOf(
        "名字", "名称", "昵称", "姓名", "成员名", "玩家名", "玩家昵称",
    )

    /** 职位列表头变体。 */
    private val ROLE_HEADERS = setOf(
        "职位", "身份", "角色", "等级", "头衔", "职务",
    )

    /** Markdown 代码围栏行前缀。 */
    private val FENCE_PREFIXES = listOf("```", "~~~")

    fun parse(rawText: String): RosterBatchParseResult {
        val entries = mutableListOf<RosterBatchEntry>()
        val warnings = mutableListOf<String>()
        val errors = mutableListOf<String>()
        val occurrenceByName = HashMap<String, Int>()

        rawText.replace("\uFEFF", "")
            .split(LINE_BREAK)
            .forEachIndexed { index, rawLine ->
                val lineNumber = index + 1
                val line = rawLine.trim()
                if (line.isEmpty() || isFence(line)) return@forEachIndexed

                val cells = splitCells(line)
                if (isHeader(cells)) return@forEachIndexed

                val name = cells.firstOrNull().orEmpty()
                if (name.isEmpty()) {
                    errors += "第 $lineNumber 行：已忽略无法解析的行（名字为空）"
                    return@forEachIndexed
                }
                if (cells.size > 2 && cells.drop(2).any { it.isNotEmpty() }) {
                    warnings += "第 $lineNumber 行：超过两列，已忽略多余内容"
                }

                val role = parseRole(cells.getOrNull(1).orEmpty(), lineNumber, warnings)
                val occurrence = occurrenceByName.getOrDefault(name, 0)
                occurrenceByName[name] = occurrence + 1
                entries += RosterBatchEntry(
                    name = name,
                    role = role,
                    occurrence = occurrence,
                    sourceIndex = entries.size,
                )
            }

        return RosterBatchParseResult(entries = entries, warnings = warnings, errors = errors)
    }

    /** 职位解析：缺省 / 空串按 `member`；无法识别记 warning 并落 `member`（PRD FR-6.9）。 */
    private fun parseRole(
        rawRole: String,
        lineNumber: Int,
        warnings: MutableList<String>,
    ): Role {
        if (rawRole.isEmpty()) return Role.MEMBER
        val role = RoleNormalizer.normalize(rawRole)
        if (role != null) return role
        warnings += "第 $lineNumber 行：职位「$rawRole」无法识别，已按成员处理"
        return Role.MEMBER
    }

    /**
     * 表头行识别（PRD FR-6.9「表头行自动跳过」）。
     *
     * 支持：`名字,职位`（及名字/职位列的其它变体）、单列的 `昵称` / `姓名` / `成员名` 等。
     */
    private fun isHeader(cells: List<String>): Boolean {
        val first = cells.firstOrNull().orEmpty()
        if (cells.size == 1) {
            return first in NAME_HEADERS || first in ROLE_HEADERS
        }
        val second = cells.getOrNull(1).orEmpty()
        if (first in NAME_HEADERS && (second.isEmpty() || second in ROLE_HEADERS)) return true
        if (first in ROLE_HEADERS && (second.isEmpty() || second in NAME_HEADERS)) return true
        return false
    }

    private fun isFence(line: String): Boolean = FENCE_PREFIXES.any { line.startsWith(it) }
}