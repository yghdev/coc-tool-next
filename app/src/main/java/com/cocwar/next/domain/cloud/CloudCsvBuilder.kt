package com.cocwar.next.domain.cloud

import com.cocwar.next.domain.model.Role
import com.cocwar.next.domain.model.WarType

/**
 * 云端结构化行 → 现有 CSV 通道契约（PRD FR-7.2 / 7.4 / FR-1.1）。
 *
 * 云通道不另造预览/保存链路：解析出的行先生成 CSV，再交给现有
 * `CsvImportParser`（战报）与 `RosterBatchParser`（花名册），
 * 复用既有的清障、列序守卫、`-1` 哨兵、身份匹配与单事务保存。
 *
 * 输出契约（与 PRD 7.4 一致）：
 * - 部落战 7 列：`成员名,排名,总星数,进攻1摧毁率,进攻2摧毁率,进攻1对手序号,进攻2对手序号`
 * - 联赛 4 列：`成员名,排名,总星数,进攻1摧毁率`
 * - 花名册 2 列：`名字,职位`（职位输出中文，供 `RosterBatchParser` 归一）
 *
 * 注意：CSV 列集不含「原始攻击星数」，且联赛 4 列不含对手序号——这是既有 CSV 契约的
 * 限制，云通道的 `rawStars` / 联赛对手序号只用于云端预览，不进入 CSV。
 */
object CloudCsvBuilder {

    const val WAR_HEADER: String =
        "成员名,排名,总星数,进攻1摧毁率,进攻2摧毁率,进攻1对手序号,进攻2对手序号"
    const val LEAGUE_HEADER: String = "成员名,排名,总星数,进攻1摧毁率"
    const val ROSTER_HEADER: String = "名字,职位"

    /**
     * 生成战报 CSV。
     *
     * - 按 [CloudWarRow.rank] 升序输出（行序 = 解析器重排后的 rank，避免「排名与行序不一致」warning）；
     * - 缺失的进攻槽位填 `destruction = 0` 与空对手序号（PRD FR-1.3 空刀占位）；
     * - `-1`（看不清）原样输出，交给既有解析器的 `-1` 哨兵处理（PRD FR-1.4）；
     * - 不使用逐刀星数推算总星数（PRD 4.7）。
     */
    fun warCsv(rows: List<CloudWarRow>, type: WarType): String {
        val header = when (type) {
            WarType.WAR -> WAR_HEADER
            WarType.LEAGUE -> LEAGUE_HEADER
        }
        val lines = rows.sortedBy { it.rank }.map { row ->
            val firstAttack = row.attacks.getOrNull(0)
            val secondAttack = row.attacks.getOrNull(1)
            when (type) {
                WarType.WAR -> listOf(
                    csvCell(row.name),
                    row.rank.toString(),
                    row.totalStars.toString(),
                    (firstAttack?.destruction ?: 0).toString(),
                    (secondAttack?.destruction ?: 0).toString(),
                    firstAttack?.opponentRank?.toString().orEmpty(),
                    secondAttack?.opponentRank?.toString().orEmpty(),
                )
                WarType.LEAGUE -> listOf(
                    csvCell(row.name),
                    row.rank.toString(),
                    row.totalStars.toString(),
                    (firstAttack?.destruction ?: 0).toString(),
                )
            }.joinToString(",")
        }
        return (listOf(header) + lines).joinToString("\n") + "\n"
    }

    /** 生成花名册 CSV（`名字,职位`，职位用中文，RosterBatchParser 会归一化）。 */
    fun rosterCsv(rows: List<CloudRosterRow>): String {
        val lines = rows.map { row -> "${csvCell(row.name)},${roleLabel(row.role)}" }
        return (listOf(ROSTER_HEADER) + lines).joinToString("\n") + "\n"
    }

    /** 职位中文标签（FR-6.9 / 6.7 的可识别写法）。 */
    private fun roleLabel(role: Role): String = when (role) {
        Role.LEADER -> "首领"
        Role.CO_LEADER -> "副首领"
        Role.ELDER -> "长老"
        Role.MEMBER -> "成员"
    }

    /**
     * RFC 4180 单元格转义：含逗号 / 全角逗号 / 引号 / 换行时用双引号包裹并双写内部引号。
     *
     * 必须把全角逗号「，」也算作需转义：现有 `CsvTextCleaner` 会把引号外的全角逗号
     * 归一化为半角分隔符，若不加引号，名字「小样，我就这样」会被拆成两列（真机已复现）。
     */
    private fun csvCell(value: String): String {
        val needsQuote = value.any {
            it == ',' || it == '，' || it == '"' || it == '\n' || it == '\r'
        }
        if (!needsQuote) return value
        return '"' + value.replace("\"", "\"\"") + '"'
    }
}
