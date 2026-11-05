package com.cocwar.next.domain.export

import com.cocwar.next.domain.model.Role

/**
 * 月度报告成员明细行（PRD FR-8.5）。
 *
 * 数据来自 M2 的 `MemberMonthlyStats`，由 [MonthlyReportMapper] 原样搬运，
 * **不在这里重算任何统计口径**（口径唯一来源见 PRD 第 6 章 / docs/RULES.md）。
 */
data class MonthlyReportMemberRow(
    val name: String,
    val role: Role,
    val participated: Int,
    val attacked: Int,
    val missed: Int,
    val totalStars: Int,
    val avgStars: Double,
    val threeStarCount: Int,
    val threeStarRate: Double,
    val averageDestruction: Double,
    val participationRate: Double,
) {
    init {
        require(name.isNotBlank()) { "成员名不能为空" }
        require(participated >= 0 && attacked >= 0 && missed >= 0) { "场次数不能为负：$this" }
        require(attacked <= participated) { "出刀场次不能超过参战场次：$attacked > $participated" }
        require(missed == participated - attacked) { "空刀 = 参战 − 出刀：$missed != $participated - $attacked" }
        require(totalStars >= 0) { "总星数不能为负：$totalStars" }
        require(avgStars >= 0.0) { "场均星不能为负：$avgStars" }
        require(threeStarCount >= 0) { "三星次数不能为负：$threeStarCount" }
        require(threeStarRate in 0.0..1.0) { "三星率必须在 0..1：$threeStarRate" }
        require(averageDestruction in 0.0..100.0) { "场均摧毁率必须在 0..100：$averageDestruction" }
        require(participationRate in 0.0..1.0) { "参战率必须在 0..1：$participationRate" }
    }
}

/**
 * 月度报告（PRD FR-8.5：标题行 + 汇总行 + 成员明细行）。
 *
 * 只是导出用的只读快照：由 [MonthlyReportMapper] 从统计页数据包映射而来，
 * 字段值不在这里二次计算，保证报告与统计页看到的是同一个数。
 */
data class MonthlyReport(
    /** 例 "2026年11月"（由调用方按东八区自然月生成）。 */
    val monthLabel: String,
    /** "部落战" / "联赛"。 */
    val typeLabel: String,
    val eventCount: Int,
    val totalStars: Int,
    val attackRate: Double,
    val threeStarRate: Double,
    val averageDestruction: Double,
    val memberCount: Int,
    val members: List<MonthlyReportMemberRow>,
) {
    init {
        require(monthLabel.isNotBlank()) { "月份标签不能为空" }
        require(typeLabel.isNotBlank()) { "类型标签不能为空" }
        require(eventCount >= 0) { "场次不能为负：$eventCount" }
        require(totalStars >= 0) { "总星数不能为负：$totalStars" }
        require(attackRate in 0.0..1.0) { "进攻率必须在 0..1：$attackRate" }
        require(threeStarRate in 0.0..1.0) { "三星率必须在 0..1：$threeStarRate" }
        require(averageDestruction in 0.0..100.0) { "场均摧毁率必须在 0..100：$averageDestruction" }
        require(memberCount >= 0) { "成员数不能为负：$memberCount" }
    }
}
