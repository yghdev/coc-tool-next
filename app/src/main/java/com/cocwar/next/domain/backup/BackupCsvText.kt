package com.cocwar.next.domain.backup

/**
 * 备份 CSV 的底层文本工具（PRD 7.2 通用规则）：RFC 4180 编码/解析、BOM 处理、单元格取值。
 *
 * 内部实现细节，不属于对外契约；对外只暴露 [BackupCsvCodec]。
 */
internal class CsvRowException(message: String) : Exception(message)

internal object BackupCsvText {

    const val BOM: Char = '\uFEFF'
    const val LINE_SEPARATOR: String = "\n"
    const val COLUMN_SEPARATOR: String = ","

    /** 生成「BOM + 表头 + 数据行」的整段文本，行尾统一 `\n`（PRD 7.2）。 */
    fun encodeTable(header: List<String>, rows: List<List<String>>): String = buildString {
        append(BOM)
        append(header.joinToString(COLUMN_SEPARATOR))
        append(LINE_SEPARATOR)
        rows.forEach { fields ->
            append(fields.joinToString(COLUMN_SEPARATOR) { escape(it) })
            append(LINE_SEPARATOR)
        }
    }

    /** RFC 4180：含逗号 / 引号 / 换行时加引号，内部 `"` 双写。 */
    fun escape(value: String): String {
        val needsQuotes = value.any { it == ',' || it == '"' || it == '\n' || it == '\r' }
        if (!needsQuotes) return value
        return "\"" + value.replace("\"", "\"\"") + "\""
    }

    /**
     * 极简 RFC 4180 记录解析：支持引号字段内的逗号/换行与 `""` 转义。
     *
     * - 开头 BOM 自动剥除；`\r\n` / `\r` / `\n` 都视为记录分隔；
     * - 未闭合引号 ⇒ 抛 [CsvRowException]（上层转 INVALID_CSV）。
     */
    fun parseRecords(text: String): List<List<String>> {
        val records = ArrayList<List<String>>()
        val cells = ArrayList<String>()
        val current = StringBuilder()
        var inQuotes = false
        var rowHasContent = false
        var index = if (text.startsWith(BOM)) 1 else 0

        while (index < text.length) {
            val ch = text[index]
            if (inQuotes) {
                when {
                    ch == '"' && index + 1 < text.length && text[index + 1] == '"' -> {
                        current.append('"')
                        index += 2
                    }
                    ch == '"' -> {
                        inQuotes = false
                        index++
                    }
                    else -> {
                        current.append(ch)
                        index++
                    }
                }
                continue
            }
            when (ch) {
                '"' -> {
                    if (current.isEmpty()) inQuotes = true else current.append(ch)
                    rowHasContent = true
                    index++
                }
                ',' -> {
                    cells.add(current.toString())
                    current.setLength(0)
                    rowHasContent = true
                    index++
                }
                '\r', '\n' -> {
                    if (ch == '\r' && index + 1 < text.length && text[index + 1] == '\n') index++
                    cells.add(current.toString())
                    current.setLength(0)
                    records.add(cells.toList())
                    cells.clear()
                    rowHasContent = false
                    index++
                }
                else -> {
                    current.append(ch)
                    rowHasContent = true
                    index++
                }
            }
        }
        if (inQuotes) throw CsvRowException("CSV 引号未闭合，无法解析")
        if (rowHasContent || current.isNotEmpty() || cells.isNotEmpty()) {
            cells.add(current.toString())
            records.add(cells.toList())
        }
        return records
    }

    // ---------------------------------------------------------------------
    // 单元格读取
    // ---------------------------------------------------------------------

    /** 名字/ID 类字段不 trim：编码时原样写出，解码也应原样还原。 */
    fun rawText(cells: List<String>, index: Int): String = cells.getOrNull(index) ?: ""

    fun requiredText(cells: List<String>, index: Int, label: String, rowNumber: Int): String {
        val value = rawText(cells, index)
        if (value.isBlank()) throw CsvRowException("第 $rowNumber 行「$label」不能为空")
        return value
    }

    fun optionalText(cells: List<String>, index: Int): String? =
        rawText(cells, index).trim().takeIf { it.isNotEmpty() }

    fun requiredInt(cells: List<String>, index: Int, label: String, rowNumber: Int): Int =
        optionalInt(cells, index, label, rowNumber)
            ?: throw CsvRowException("第 $rowNumber 行「$label」不是整数或为空")

    fun optionalInt(cells: List<String>, index: Int, label: String, rowNumber: Int): Int? {
        val text = optionalText(cells, index) ?: return null
        return text.toIntOrNull()
            ?: throw CsvRowException("第 $rowNumber 行「$label」不是整数：$text")
    }

    fun requiredLong(cells: List<String>, index: Int, label: String, rowNumber: Int): Long =
        optionalLong(cells, index, label, rowNumber)
            ?: throw CsvRowException("第 $rowNumber 行「$label」不是整数或为空")

    fun optionalLong(cells: List<String>, index: Int, label: String, rowNumber: Int): Long? {
        val text = optionalText(cells, index) ?: return null
        return text.toLongOrNull()
            ?: throw CsvRowException("第 $rowNumber 行「$label」不是整数：$text")
    }

    fun requiredBoolean(cells: List<String>, index: Int, label: String, rowNumber: Int): Boolean {
        val text = optionalText(cells, index)
            ?: throw CsvRowException("第 $rowNumber 行「$label」不能为空")
        return when (text) {
            "1" -> true
            "0" -> false
            else -> throw CsvRowException("第 $rowNumber 行「$label」必须是 1 或 0：$text")
        }
    }
}
