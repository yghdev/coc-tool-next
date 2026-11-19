package com.cocwar.next.feature.roster

import com.cocwar.next.domain.model.Attack
import com.cocwar.next.domain.model.Role
import com.cocwar.next.domain.model.WarType
import com.cocwar.next.domain.rule.scope.YearMonth
import com.cocwar.next.domain.rule.stats.MemberEventBreakdown
import com.cocwar.next.domain.rule.stats.MemberMonthlyStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 成员详情的月度视图（PRD FR-6.5 / UI-DESIGN-SPEC §7.5）。
 *
 * 只测纯函数 [memberMonthView] 与月份算术：
 * 数字必须原样来自 domain 计算器（本函数不重算口径），逐场记录按时间倒序合并；
 * 行存在口径（在册补零行 / 离队无行 / 花名册空按战绩列出）由
 * `MemberStatsCalculatorTest`（domain 层）单独覆盖，此处只传入已收好的行。
 */
class MemberDetailStateTest {

    @Test
    fun `两个类型各自一行且逐场记录按时间倒序合并`() {
        val war = MemberMonthRow(
            type = WarType.WAR,
            stats = memberStats(
                memberId = 1L,
                breakdown = listOf(
                    breakdown("event-old", createdAt = 1_760_000_000_000L),
                    breakdown("event-new", createdAt = 1_760_100_000_000L),
                ),
            ),
            totalEvents = 2,
        )
        val league = MemberMonthRow(
            type = WarType.LEAGUE,
            stats = memberStats(
                memberId = 1L,
                breakdown = listOf(breakdown("league-1", createdAt = 1_760_050_000_000L)),
            ),
            totalEvents = 1,
        )

        val view = memberMonthView(war = war, league = league)

        assertTrue(view.hasEvents)
        assertEquals(listOf(WarType.WAR, WarType.LEAGUE), view.rows.map { it.type })
        assertEquals(listOf(2, 1), view.rows.map { it.totalEvents })
        assertEquals(
            listOf("event-new", "league-1", "event-old"),
            view.breakdown.map { it.breakdown.eventId },
        )
        assertEquals(
            listOf(WarType.WAR, WarType.LEAGUE, WarType.WAR),
            view.breakdown.map { it.type },
        )
    }

    @Test
    fun `某类型该成员无行时只保留另一类型`() {
        val view = memberMonthView(
            war = MemberMonthRow(type = WarType.WAR, stats = memberStats(memberId = 1L), totalEvents = 3),
            league = null,
        )

        assertEquals(1, view.rows.size)
        assertEquals(WarType.WAR, view.rows.single().type)
        assertEquals(3, view.rows.single().totalEvents)
    }

    @Test
    fun `两个类型都没有该成员时为空视图`() {
        val view = memberMonthView(war = null, league = null)

        assertFalse(view.hasEvents)
        assertTrue(view.rows.isEmpty())
        assertTrue(view.breakdown.isEmpty())
    }

    @Test
    fun `月份前后翻页跨年正确`() {
        assertEquals(YearMonth(2025, 12), YearMonth(2026, 1).previousMonth())
        assertEquals(YearMonth(2025, 10), YearMonth(2025, 11).previousMonth())
        assertEquals(YearMonth(2026, 1), YearMonth(2025, 12).nextMonth())
        assertEquals(YearMonth(2025, 11), YearMonth(2025, 10).nextMonth())
    }

    @Test
    fun `月份先后比较用于下个月按钮`() {
        assertTrue(YearMonth(2026, 1).isAfter(YearMonth(2025, 12)))
        assertTrue(YearMonth(2026, 2).isAfter(YearMonth(2026, 1)))
        assertFalse(YearMonth(2026, 1).isAfter(YearMonth(2026, 1)))
        assertFalse(YearMonth(2025, 12).isAfter(YearMonth(2026, 1)))
    }

    // ---- fixtures ---------------------------------------------------------

    private fun attack(order: Int): Attack = Attack(
        warMemberId = 1L,
        order = order,
        destruction = 80,
        opponentRank = 2,
        rawStars = 2,
    )

    private fun breakdown(
        eventId: String,
        createdAt: Long,
    ): MemberEventBreakdown = MemberEventBreakdown(
        eventId = eventId,
        eventName = "202611-01",
        createdAt = createdAt,
        rank = 1,
        totalStars = 3,
        attacks = listOf(attack(1)),
    )

    private fun memberStats(
        memberId: Long,
        breakdown: List<MemberEventBreakdown> = emptyList(),
    ): MemberMonthlyStats = MemberMonthlyStats(
        memberId = memberId,
        displayName = "阿蛮",
        role = Role.MEMBER,
        inRoster = true,
        participated = breakdown.size,
        attacked = breakdown.size,
        missedCount = 0,
        totalStars = breakdown.size * 3,
        avgStars = if (breakdown.isEmpty()) 0.0 else 3.0,
        usedAttackCount = breakdown.size,
        threeStarCount = breakdown.size,
        threeStarRate = if (breakdown.isEmpty()) 0.0 else 1.0,
        averageDestruction = 80.0,
        starRate = 0.5,
        participationRate = 0.5,
        effectiveRate = 0.8,
        hasParticipation = breakdown.isNotEmpty(),
        eventBreakdown = breakdown,
    )
}
