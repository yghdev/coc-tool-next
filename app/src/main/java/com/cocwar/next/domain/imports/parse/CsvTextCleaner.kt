package com.cocwar.next.domain.imports.parse

/**
 * 单事件 CSV 的文本清障（PRD FR-1.2）：剥除 BOM、Markdown 代码围栏、行首序号、
 * 表格分隔行与空行，把**引号外**的全角逗号「，」归一化为半角逗号，并按最小 RFC 4180
 * 规则切分单元格。
 *
 * 全角逗号是中文环境的典型脏输入：vivo 等中文输入法会把半角 `,` 自动转成 `，`
 * （U+FF0C），整行就没有 ASCII 逗号了。PRD FR-1.2「解析前清障」必须覆盖它，
 * 否则真实用户粘贴一行会被误判成「未找到有效数据行」。
 * 引号内的全角逗号**保留**（成员名可能真的含「，」，不能拆列）。
 *
 * 内部工具，不属于对外契约（UI 只通过 `CsvImportParser.parse` 使用）。
 */
internal object CsvTextCleaner {

    /** 原始文本中的一行；[number] 是 1-based 输入行号，用于提示定位。 */
    data class SourceLine(val number: Int, val text: String)

    /** 行首序号：`1. ` / `2、` / `3)` / `4．`（PRD FR-1.2「剥除行首序号」）。 */
    private val LEADING_ORDINAL = Regex("^\\s*\\d{1,3}\\s*[.、)．]\\s*")

    private const val FULL_WIDTH_COMMA = '，'

    /**
     * 清障并保留行号。
     *
     * - 整段先去掉 BOM（含每行残留）；
     * - **引号外的全角逗号 `，` 归一化为半角 `,`**（中文输入法脏输入，PRD FR-1.2）；
     * - 去掉以三个反引号 / 波浪线开头的围栏行；
     * - 去掉 Markdown 表格分隔行（`|---|---|`）；
     * - 去掉行首序号；
     * - 空行与纯空白行丢弃。
     */
    fun clean(csvText: String): List<SourceLine> {
        val withoutBom = csvText.replace("\uFEFF", "")
        return withoutBom.split(Regex("\\r\\n|\\r|\\n"))
            .mapIndexedNotNull { index, raw ->
                var text = normalizeFullWidthCommas(raw).trim()
                if (text.isEmpty() || isFenceOrSeparator(text)) return@mapIndexedNotNull null
                text = text.replaceFirst(LEADING_ORDINAL, "").trim()
                if (text.isEmpty()) null else SourceLine(index + 1, text)
            }
    }

    /**
     * 把**引号外**的全角逗号归一化为半角；引号内的原样保留（PRD FR-1.2 清障）。
     *
     * 按行独立重置引号状态：解析器本身是逐行解析的，这样前导解释行里孤立引号
     * 不会污染后续数据行的归一化。
     */
    private fun normalizeFullWidthCommas(line: String): String {
        if (FULL_WIDTH_COMMA !in line) return line
        val builder = StringBuilder(line.length)
        var inQuotes = false
        var index = 0
        while (index < line.length) {
            val ch = line[index]
            when {
                ch == '"' -> {
                    if (inQuotes && index + 1 < line.length && line[index + 1] == '"') {
                        // RFC 4180 的 `""` 转义：两个引号原样保留，仍处于引号内。
                        builder.append('"').append('"')
                        index += 2
                    } else {
                        inQuotes = !inQuotes
                        builder.append(ch)
                        index++
                    }
                }
                ch == FULL_WIDTH_COMMA -> {
                    builder.append(if (inQuotes) ch else ',')
                    index++
                }
                else -> {
                    builder.append(ch)
                    index++
                }
            }
        }
        return builder.toString()
    }

    private fun isFenceOrSeparator(text: String): Boolean {
        if (text.startsWith("```") || text.startsWith("~~~")) return true
        return text.length >= 3 &&
            text.contains('-') &&
            text.all { it == '-' || it == '|' || it == ':' || it == ' ' }
    }

    /**
     * 最小 RFC 4180 切分：支持双引号包裹与 `""` 转义。
     *
     * 返回 null 表示引号未闭合（坏行 ⇒ 上层报 ERROR，不猜）。
     */
    fun splitCsvLine(line: String): List<String>? {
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
                ch == ',' -> {
                    cells += current.toString()
                    current.clear()
                }
                else -> current.append(ch)
            }
            index++
        }
        if (inQuotes) return null
        cells += current.toString()
        return cells
    }
}
