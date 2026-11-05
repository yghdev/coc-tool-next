package com.cocwar.next.domain.export

import com.cocwar.next.domain.model.Role
import com.cocwar.next.domain.model.WarType
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * 全量 / 单场 CSV 导出格式化（PRD FR-3.6 / FR-8.4）。
 *
 * 这是**给人看 / 给 Excel 看**的 11 列宽表，不是备份格式、不承诺可导回（FR-8.4）。
 * 纯函数：不读数据库、不读设备时区与 Locale。
 *
 * 口径要点：
 * - 时间固定 `yyyy-MM-dd HH:mm`，默认 **UTC+8**（`Asia/Shanghai`），显式时区、不读设备时区（PRD 6.10）；
 * - 类型中文：war→部落战、league→联赛；职位中文：首领/副首领/长老/成员；
 * - 总星数直接用 `totalStars`（有效贡献），**绝不** 用逐刀星数相加（PRD 4.7 / 6.12）；
 * - 空进攻槽补 `destruction = 0` 与空对手序号；`-1`（看不清）原样输出（PRD FR-1.4）；
 * - 字段按 RFC4180 转义（含半角/全角逗号、引号、换行），LF 换行，表头始终输出、末尾换行。
 */
object CsvExportFormatter {

    /** PRD FR-8.4 冻结的 11 列表头（列序不得改）。 */
    const val HEADER: String =
        "事件名称,类型,时间,成员名,排名,职位,总星数,进攻1摧毁率,进攻2摧毁率,进攻1对手序号,进攻2对手序号"

    /** 固定时区：Asia/Shanghai 即 UTC+8，且无夏令时。 */
    val DEFAULT_ZONE: ZoneId = ZoneId.of("Asia/Shanghai")

    private val TIME_FORMATTER: DateTimeFormatter =
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale.ROOT)

    /**
     * 全量导出：事件按 `createdAt` 升序（相同按事件 id），场内成员按 `rank` 升序。
     *
     * @param zoneId 仅用于测试/特殊场景；默认固定 UTC+8，**不读设备时区**。
     */
    fun format(events: List<CsvExportEvent>, zoneId: ZoneId = DEFAULT_ZONE): String {
        val lines = ArrayList<String>()
        lines += HEADER
        events
            .sortedWith(compareBy<CsvExportEvent> { it.createdAt }.thenBy { it.id })
            .forEach { event ->
                event.members.sortedBy { it.rank }.forEach { member ->
                    lines += formatRow(event, member, zoneId)
                }
            }
        return lines.joinToString("\n") + "\n"
    }

    /** 单场导出：表头 + 该场成员（按 `rank` 升序），列与全量导出一致。 */
    fun formatSingle(event: CsvExportEvent, zoneId: ZoneId = DEFAULT_ZONE): String {
        val lines = ArrayList<String>()
        lines += HEADER
        event.members.sortedBy { it.rank }.forEach { member ->
            lines += formatRow(event, member, zoneId)
        }
        return lines.joinToString("\n") + "\n"
    }

    private fun formatRow(
        event: CsvExportEvent,
        member: CsvExportMember,
        zoneId: ZoneId,
    ): String {
        val firstAttack = member.attacks.getOrNull(0)
        val secondAttack = member.attacks.getOrNull(1)
        val cells = listOf(
            event.name,
            typeLabel(event.type),
            formatTime(event.createdAt, zoneId),
            member.name,
            member.rank.toString(),
            roleLabel(member.role),
            member.totalStars.toString(),
            (firstAttack?.destruction ?: 0).toString(),
            (secondAttack?.destruction ?: 0).toString(),
            firstAttack?.opponentRank?.toString().orEmpty(),
            secondAttack?.opponentRank?.toString().orEmpty(),
        )
        return cells.joinToString(",") { csvCell(it) }
    }

    /** 时间戳 → 目标时区的 `yyyy-MM-dd HH:mm`（默认东八区，PRD 6.10）。 */
    private fun formatTime(epochMillis: Long, zoneId: ZoneId): String =
        TIME_FORMATTER.format(Instant.ofEpochMilli(epochMillis).atZone(zoneId))

    private fun typeLabel(type: WarType): String = when (type) {
        WarType.WAR -> "部落战"
        WarType.LEAGUE -> "联赛"
    }

    private fun roleLabel(role: Role): String = when (role) {
        Role.LEADER -> "首领"
        Role.CO_LEADER -> "副首领"
        Role.ELDER -> "长老"
        Role.MEMBER -> "成员"
    }

    /**
     * RFC4180 单元格：含半角逗号、**全角逗号**、引号或换行时用双引号包裹，内部引号双写。
     *
     * 全角逗号虽不是 CSV 分隔符，但中文 Excel/分享场景常被当分隔符，统一转义更稳。
     */
    private fun csvCell(value: String): String {
        val needsQuote = value.any {
            it == ',' || it == '，' || it == '"' || it == '\n' || it == '\r'
        }
        if (!needsQuote) return value
        return '"' + value.replace("\"", "\"\"") + '"'
    }
}
