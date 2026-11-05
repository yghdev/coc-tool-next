package com.cocwar.next.domain.export

import com.cocwar.next.domain.model.Role
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

/** 月度报告模型 init 约束（PRD FR-8.5）：非法数值不得流入格式化。 */
class MonthlyReportModelsConstraintsTest {

    private fun row(
        name: String = "余味",
        participated: Int = 3,
        attacked: Int = 3,
        missed: Int = 0,
        totalStars: Int = 16,
        avgStars: Double = 5.33,
        threeStarCount: Int = 3,
        threeStarRate: Double = 1.0,
        averageDestruction: Double = 93.5,
        participationRate: Double = 0.75,
    ) = MonthlyReportMemberRow(
        name = name,
        role = Role.ELDER,
        participated = participated,
        attacked = attacked,
        missed = missed,
        totalStars = totalStars,
        avgStars = avgStars,
        threeStarCount = threeStarCount,
        threeStarRate = threeStarRate,
        averageDestruction = averageDestruction,
        participationRate = participationRate,
    )

    @Test
    fun `合法成员行可构造且字段保留`() {
        val member = row()

        assertEquals("余味", member.name)
        assertEquals(Role.ELDER, member.role)
        assertEquals(3, member.participated)
        assertEquals(0, member.missed)
        assertEquals(5.33, member.avgStars, 1e-12)
    }

    @Test
    fun `成员行名字不能为空`() {
        assertThrows(IllegalArgumentException::class.java) { row(name = " ") }
    }

    @Test
    fun `成员行场次数必须自洽且非负`() {
        assertThrows(IllegalArgumentException::class.java) { row(participated = -1) }
        assertThrows(IllegalArgumentException::class.java) { row(attacked = 4) }
        assertThrows(IllegalArgumentException::class.java) { row(attacked = 2, missed = 0) }
        assertThrows(IllegalArgumentException::class.java) { row(missed = 1) }
    }

    @Test
    fun `成员行星数与比率必须在合法范围`() {
        assertThrows(IllegalArgumentException::class.java) { row(totalStars = -1) }
        assertThrows(IllegalArgumentException::class.java) { row(avgStars = -0.1) }
        assertThrows(IllegalArgumentException::class.java) { row(threeStarCount = -1) }
        assertThrows(IllegalArgumentException::class.java) { row(threeStarRate = 1.1) }
        assertThrows(IllegalArgumentException::class.java) { row(averageDestruction = 100.1) }
        assertThrows(IllegalArgumentException::class.java) { row(participationRate = -0.1) }
    }

    @Test
    fun `报告标签不能为空`() {
        val valid = report()

        assertThrows(IllegalArgumentException::class.java) { valid.copy(monthLabel = " ") }
        assertThrows(IllegalArgumentException::class.java) { valid.copy(typeLabel = " ") }
    }

    @Test
    fun `报告计数与比率必须在合法范围`() {
        val valid = report()

        assertThrows(IllegalArgumentException::class.java) { valid.copy(eventCount = -1) }
        assertThrows(IllegalArgumentException::class.java) { valid.copy(totalStars = -1) }
        assertThrows(IllegalArgumentException::class.java) { valid.copy(memberCount = -1) }
        assertThrows(IllegalArgumentException::class.java) { valid.copy(attackRate = 2.0) }
        assertThrows(IllegalArgumentException::class.java) { valid.copy(threeStarRate = -0.1) }
        assertThrows(IllegalArgumentException::class.java) { valid.copy(averageDestruction = 100.1) }
    }

    @Test
    fun `合法报告可构造且成员列表保留`() {
        val members = listOf(row(name = "甲"), row(name = "乙"))

        val report = report(members = members)

        assertEquals(2, report.memberCount)
        assertEquals(2, report.members.size)
        assertEquals("2026年11月", report.monthLabel)
        assertEquals("部落战", report.typeLabel)
    }

    private fun report(
        monthLabel: String = "2026年11月",
        typeLabel: String = "部落战",
        eventCount: Int = 3,
        totalStars: Int = 120,
        attackRate: Double = 0.889,
        threeStarRate: Double = 0.333,
        averageDestruction: Double = 92.4,
        members: List<MonthlyReportMemberRow> = listOf(row()),
    ): MonthlyReport = MonthlyReport(
        monthLabel = monthLabel,
        typeLabel = typeLabel,
        eventCount = eventCount,
        totalStars = totalStars,
        attackRate = attackRate,
        threeStarRate = threeStarRate,
        averageDestruction = averageDestruction,
        memberCount = members.size,
        members = members,
    )
}
