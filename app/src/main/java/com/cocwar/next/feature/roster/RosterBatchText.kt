package com.cocwar.next.feature.roster

import cococr.roster.RosterLine

/**
 * 识别结果 → 批量更新文本：名字里的半角/全角逗号、引号必须按 RFC 4180 转义，
 * 否则会 \`小样,我就这样,成员\` 被批量解析器当成三列。
 */
internal object RosterBatchText {

    private const val QUOTE = "\""

    fun fromRows(rows: List<RosterLine>): String =
        rows.filter { it.name.isNotBlank() }
            .joinToString("\n") { line(it.name, it.role) }

    fun line(name: String, role: String): String = quote(name) + "," + role

    private fun quote(value: String): String =
        if (value.any { it == ',' || it == '，' || it == '"' }) {
            QUOTE + value.replace(QUOTE, QUOTE + QUOTE) + QUOTE
        } else {
            value
        }
}
