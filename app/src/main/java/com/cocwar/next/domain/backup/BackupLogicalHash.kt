package com.cocwar.next.domain.backup

import java.security.MessageDigest

/**
 * 备份内容指纹 logicalHash（PRD 7.7）。
 *
 * 规范化规则：
 * - 每行字段用 `\u001F` 连接、行间 `\n`、表之间 `\u001E`（events / members / roster 顺序固定）；
 * - 排序键：事件 = `创建时间` + `事件ID`；成员 = `事件ID` + `排名` + `成员名`；
 *   花名册 = `排序` + `昵称`；
 * - 参与哈希的是三张表的**全部列**（含 `成员ID`、`原始名字`、`原始星数`、`排序`）；
 * - 不含表头 / BOM / 行尾差异 / meta.json / exportedAt / counts。
 *
 * 两条硬约束（PRD 7.7）：
 * 1. 排序变化必须导致指纹变化（`排名` / `排序` 都在参与哈希的列里）；
 * 2. 不含内部自增主键（`成员ID` 是稳定键 `Member.key`，不是自增主键）。
 *
 * 结果是 SHA-256 的**小写十六进制**字符串。本指纹只用于「是否相同」的判断，
 * 不参与还原决策，也不是安全校验。
 */
object BackupLogicalHash {

    private const val FIELD_SEPARATOR = "\u001F"
    private const val ROW_SEPARATOR = "\n"
    private const val TABLE_SEPARATOR = "\u001E"
    private const val HEX_DIGITS = "0123456789abcdef"

    private val EVENT_ORDER: Comparator<EventsCsvRow> =
        compareBy<EventsCsvRow> { it.createdAt }.thenBy { it.eventKey }

    private val MEMBER_ORDER: Comparator<MembersCsvRow> =
        compareBy<MembersCsvRow> { it.eventKey }.thenBy { it.rank }.thenBy { it.playerName }

    private val ROSTER_ORDER: Comparator<RosterCsvRow> =
        compareBy<RosterCsvRow> { it.sortOrder ?: Int.MAX_VALUE }.thenBy { it.nickname }

    /** 按 PRD 7.7 计算三表内容指纹（入口别名，便于 data 层直接传 content）。 */
    fun compute(content: BackupContent): String =
        compute(content.events, content.members, content.roster)

    fun compute(
        events: List<EventsCsvRow>,
        members: List<MembersCsvRow>,
        roster: List<RosterCsvRow>,
    ): String {
        val eventsPart = canonicalPart(events, EVENT_ORDER, BackupCsvCodec::eventFields)
        val membersPart = canonicalPart(members, MEMBER_ORDER, BackupCsvCodec::memberFields)
        val rosterPart = canonicalPart(roster, ROSTER_ORDER, BackupCsvCodec::rosterFields)
        val canonical = listOf(eventsPart, membersPart, rosterPart).joinToString(TABLE_SEPARATOR)
        return sha256Hex(canonical)
    }

    /**
     * 某张表的规范化文本：先按 PRD 排序键稳定排序，字段用 `\u001F` 连接。
     *
     * 排序键之外再以整行规范化文本兜底，保证「排序键相同但内容不同」的脏数据也能得到
     * 与文件行序无关的确定性指纹。
     */
    private fun <T> canonicalPart(
        rows: List<T>,
        order: Comparator<T>,
        fieldsOf: (T) -> List<String>,
    ): String {
        val prepared = rows.map { row -> row to fieldsOf(row).joinToString(FIELD_SEPARATOR) }
        val sorted = prepared.sortedWith { left, right ->
            val primary = order.compare(left.first, right.first)
            if (primary != 0) primary else left.second.compareTo(right.second)
        }
        return sorted.joinToString(ROW_SEPARATOR) { it.second }
    }

    private fun sha256Hex(value: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
        val builder = StringBuilder(digest.size * 2)
        digest.forEach { byte ->
            val unsigned = byte.toInt() and 0xFF
            builder.append(HEX_DIGITS[unsigned ushr 4])
            builder.append(HEX_DIGITS[unsigned and 0x0F])
        }
        return builder.toString()
    }
}
