package com.cocwar.next.domain.export

import com.cocwar.next.domain.model.Role
import com.cocwar.next.domain.model.WarType
import com.cocwar.next.domain.rule.stats.MonthlyStatsData
import java.util.Locale

/**
 * 月度报告 CSV 格式化（PRD FR-8.5）。
 *
 * 输出结构（可被 Excel / 微信打开，供系统分享面板发出）：
 * ```
 * 2026年11月 部落战月度报告
 * 场次,3
 * 总星数,120
 * 进攻率,88.9%
 * 三星率,33.3%
 * 场均摧毁率,92.4%
 * 成员数,41
 *
 * 成员名,职位,参战,出刀,空刀,总星数,场均星数,三星次数,三星率,场均摧毁率,参战率
 * 余味,长老,3,3,0,16,5.33,3,100.0%,93.5%,75.0%
 * ```
 *
 * 数字格式：百分比 1 位小数 + `%`；场均星 2 位小数；场均摧毁率也是 1 位小数 + `%`。
 * 与 [CsvExportFormatter] 一样使用 `Locale.ROOT`、LF 换行、RFC4180 转义（含全角逗号）。
 */
object MonthlyReportFormatter {

    /** 成员明细表头（列序为 PRD FR-8.5 的报告结构，不得换序）。 */
    const val MEMBER_HEADER: String =
        "成员名,职位,参战,出刀,空刀,总星数,场均星数,三星次数,三星率,场均摧毁率,参战率"

    fun format(report: MonthlyReport): String {
        val lines = ArrayList<String>()
        lines += "${report.monthLabel} ${report.typeLabel}月度报告"
        lines += "场次,${report.eventCount}"
        lines += "总星数,${report.totalStars}"
        lines += "进攻率,${percent1(report.attackRate)}"
        lines += "三星率,${percent1(report.threeStarRate)}"
        lines += "场均摧毁率,${percent1Of(report.averageDestruction)}"
        lines += "成员数,${report.memberCount}"
        lines += ""
        lines += MEMBER_HEADER
        report.members.forEach { member ->
            lines += memberRow(member)
        }
        return lines.joinToString("\n") + "\n"
    }

    private fun memberRow(member: MonthlyReportMemberRow): String = listOf(
        csvCell(member.name),
        roleLabel(member.role),
        member.participated.toString(),
        member.attacked.toString(),
        member.missed.toString(),
        member.totalStars.toString(),
        decimal2(member.avgStars),
        member.threeStarCount.toString(),
        percent1(member.threeStarRate),
        percent1Of(member.averageDestruction),
        percent1(member.participationRate),
    ).joinToString(",")

    /** 0..1 的比率 → 1 位小数百分比，例如 0.8888 → "88.9%"。 */
    private fun percent1(ratio: Double): String =
        String.format(Locale.ROOT, "%.1f%%", ratio * 100.0)

    /** 已经是百分数的值（0..100）→ 1 位小数百分比，例如 92.4 → "92.4%"。 */
    private fun percent1Of(value: Double): String =
        String.format(Locale.ROOT, "%.1f%%", value)

    /** 场均星等 → 2 位小数。 */
    private fun decimal2(value: Double): String =
        String.format(Locale.ROOT, "%.2f", value)

    private fun roleLabel(role: Role): String = when (role) {
        Role.LEADER -> "首领"
        Role.CO_LEADER -> "副首领"
        Role.ELDER -> "长老"
        Role.MEMBER -> "成员"
    }

    /** RFC4180：含半角/全角逗号、引号或换行时用双引号包裹并双写内部引号。 */
    private fun csvCell(value: String): String {
        val needsQuote = value.any {
            it == ',' || it == '，' || it == '"' || it == '\n' || it == '\r'
        }
        if (!needsQuote) return value
        return '"' + value.replace("\"", "\"\"") + '"'
    }
}

/**
 * 统计页数据包 → 月度报告（PRD FR-8.5）。
 *
 * **只搬运、不重算**：全部字段取自 [MonthlyStatsData.overview] 与
 * [MonthlyStatsData.memberData]，保证月度报告与统计页数字一致（口径见 PRD 第 6 章）。
 */
object MonthlyReportMapper {

    fun from(stats: MonthlyStatsData, monthLabel: String): MonthlyReport {
        val overview = stats.overview
        val memberData = stats.memberData
        return MonthlyReport(
            monthLabel = monthLabel,
            typeLabel = when (stats.type) {
                WarType.WAR -> "部落战"
                WarType.LEAGUE -> "联赛"
            },
            eventCount = overview.eventCount,
            totalStars = overview.totalStars,
            attackRate = overview.attackRate,
            threeStarRate = overview.threeStarRate,
            averageDestruction = overview.averageDestruction,
            memberCount = memberData.members.size,
            members = memberData.members.map { member ->
                MonthlyReportMemberRow(
                    name = member.displayName,
                    // 花名册为空回退战绩口径时 role 可能为 null；报告里按「成员」展示。
                    role = member.role ?: Role.MEMBER,
                    participated = member.participated,
                    attacked = member.attacked,
                    missed = member.missedCount,
                    totalStars = member.totalStars,
                    avgStars = member.avgStars,
                    threeStarCount = member.threeStarCount,
                    threeStarRate = member.threeStarRate,
                    averageDestruction = member.averageDestruction,
                    participationRate = member.participationRate,
                )
            },
        )
    }
}
