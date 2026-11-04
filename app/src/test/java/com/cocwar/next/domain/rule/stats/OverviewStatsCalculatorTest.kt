package com.cocwar.next.domain.rule.stats

import com.cocwar.next.domain.model.WarType
import com.cocwar.next.domain.rule.stats.fixtures.StatsFixture20
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 总览视图（PRD FR-4.2 / 6.3 / 6.5 / 6.8）。
 *
 * fixture 期望值全部手算：单场部落战 = 35 次使用进攻 / 60 槽位 / 10 三星 / 55 星 / 场均 70.0；
 * 单场联赛 = 20 / 25 / 10 / 40 / 70.0。fixture 详见 [StatsFixture20]。
 */
class OverviewStatsCalculatorTest {

    private val eps = 1e-9

    // ---------- fixture：三个月 × 两种类型 ----------

    @Test
    fun `fixture 九月部落战总览与手算一致`() {
        val overview = OverviewStatsCalculator.calculate(
            WarType.WAR,
            StatsFixture20.warDetails(9),
            year = 2026,
            month = 9,
        )

        assertEquals(WarType.WAR, overview.type)
        assertEquals(2026, overview.year)
        assertEquals(9, overview.month)
        assertEquals(3, overview.eventCount)
        assertEquals(165, overview.totalStars)
        assertEquals(105, overview.usedAttackCount)
        assertEquals(180, overview.theoreticalSlotCount)
        assertEquals(30, overview.threeStarCount)
        assertEquals(2.0 / 7.0, overview.threeStarRate, eps)
        assertEquals(7.0 / 12.0, overview.attackRate, eps)
        assertEquals(70.0, overview.averageDestruction, eps)
        assertEquals(listOf("0260901", "0260902", "0260903"), overview.events.map { it.eventName })
    }

    @Test
    fun `fixture 十月十一月部落战总览与手算一致`() {
        val october = OverviewStatsCalculator.calculate(WarType.WAR, StatsFixture20.warDetails(10), 2026, 10)
        assertEquals(4, october.eventCount)
        assertEquals(220, october.totalStars)
        assertEquals(140, october.usedAttackCount)
        assertEquals(240, october.theoreticalSlotCount)
        assertEquals(40, october.threeStarCount)

        val november = OverviewStatsCalculator.calculate(WarType.WAR, StatsFixture20.warDetails(11), 2026, 11)
        assertEquals(5, november.eventCount)
        assertEquals(275, november.totalStars)
        assertEquals(175, november.usedAttackCount)
        assertEquals(300, november.theoreticalSlotCount)
        assertEquals(50, november.threeStarCount)
        assertEquals(7.0 / 12.0, november.attackRate, eps)
    }

    @Test
    fun `fixture 单场部落战卡片字段与手算一致`() {
        val overview = OverviewStatsCalculator.calculate(WarType.WAR, StatsFixture20.warDetails(9), 2026, 9)
        val first = overview.events.first()

        assertEquals("war-2026-09-01", first.eventId)
        assertEquals(30, first.memberCount)
        assertEquals(35, first.usedAttackCount)
        assertEquals(60, first.theoreticalSlotCount)
        assertEquals(10, first.threeStarCount)
        assertEquals(10.0 / 35.0, first.threeStarRate, eps)
        assertEquals(35.0 / 60.0, first.attackRate, eps)
        assertEquals(70.0, first.averageDestruction, eps)
        assertEquals(55, first.totalStars)
    }

    @Test
    fun `fixture 九月十月联赛总览与手算一致`() {
        val september = OverviewStatsCalculator.calculate(
            WarType.LEAGUE,
            StatsFixture20.leagueDetails(9),
            2026,
            9,
        )
        assertEquals(2, september.eventCount)
        assertEquals(80, september.totalStars)
        assertEquals(40, september.usedAttackCount)
        assertEquals(50, september.theoreticalSlotCount)
        assertEquals(20, september.threeStarCount)
        assertEquals(0.5, september.threeStarRate, eps)
        assertEquals(0.8, september.attackRate, eps)
        assertEquals(70.0, september.averageDestruction, eps)

        val october = OverviewStatsCalculator.calculate(WarType.LEAGUE, StatsFixture20.leagueDetails(10), 2026, 10)
        assertEquals(3, october.eventCount)
        assertEquals(120, october.totalStars)
        assertEquals(60, october.usedAttackCount)
        // 10 月第 3 场 24 人（缺 1 人）⇒ 槽位 25 + 24 + 25 = 74。
        assertEquals(74, october.theoreticalSlotCount)
        assertEquals(30, october.threeStarCount)
        assertEquals(60.0 / 74.0, october.attackRate, eps)
    }

    @Test
    fun `fixture 十一月联赛总览含满场与手算一致`() {
        val november = OverviewStatsCalculator.calculate(
            WarType.LEAGUE,
            StatsFixture20.leagueDetails(11),
            2026,
            11,
        )

        assertEquals(3, november.eventCount)
        assertEquals(155, november.totalStars)
        assertEquals(65, november.usedAttackCount)
        assertEquals(75, november.theoreticalSlotCount)
        assertEquals(45, november.threeStarCount)
        assertEquals(45.0 / 65.0, november.threeStarRate, eps)
        assertEquals(65.0 / 75.0, november.attackRate, eps)
        // (70×20 + 70×20 + 100×25) / 65 = 5300 / 65。
        assertEquals(5300.0 / 65.0, november.averageDestruction, eps)

        val fullRound = november.events.first { it.eventId == "league-2026-11-07" }
        assertEquals(25, fullRound.memberCount)
        assertEquals(25, fullRound.usedAttackCount)
        assertEquals(25, fullRound.theoreticalSlotCount)
        assertEquals(25, fullRound.threeStarCount)
        assertEquals(1.0, fullRound.threeStarRate, eps)
        assertEquals(1.0, fullRound.attackRate, eps)
        assertEquals(100.0, fullRound.averageDestruction, eps)
        assertEquals(75, fullRound.totalStars)
    }

    // ---------- 事件顺序（PRD 6.5） ----------

    @Test
    fun `事件按createdAt升序 createdAt相同按名字稳定`() {
        val b = statsDetail(
            id = "b",
            eventName = "事件B",
            createdAt = STATS_TEST_TIME,
            participants = listOf(ParticipantSpec(1, 1, 0)),
        )
        val a = statsDetail(
            id = "a",
            eventName = "事件A",
            createdAt = STATS_TEST_TIME,
            participants = listOf(ParticipantSpec(2, 1, 0)),
        )
        val later = statsDetail(
            id = "c",
            eventName = "事件C",
            createdAt = STATS_TEST_TIME + 1000,
            participants = listOf(ParticipantSpec(3, 1, 0)),
        )

        val overview = OverviewStatsCalculator.calculate(WarType.WAR, listOf(later, b, a), 2026, 9)

        // 编号 01 = 最早一场；createdAt 相同用事件名兜底。
        assertEquals(listOf("事件A", "事件B", "事件C"), overview.events.map { it.eventName })
    }

    // ---------- 零分母、clamp、空态（PRD 6.8） ----------

    @Test
    fun `空月份带年月重载返回合法零值总览`() {
        val overview = OverviewStatsCalculator.calculate(WarType.WAR, emptyList(), 2026, 12)

        assertEquals(2026, overview.year)
        assertEquals(12, overview.month)
        assertEquals(0, overview.eventCount)
        assertEquals(0, overview.totalStars)
        assertEquals(0, overview.usedAttackCount)
        assertEquals(0, overview.theoreticalSlotCount)
        assertEquals(0, overview.threeStarCount)
        assertEquals(0.0, overview.attackRate, eps)
        assertEquals(0.0, overview.threeStarRate, eps)
        assertEquals(0.0, overview.averageDestruction, eps)
        assertTrue(overview.events.isEmpty())
    }

    @Test
    fun `空月份的两参重载无法推导年月并抛异常`() {
        assertThrows(IllegalArgumentException::class.java) {
            OverviewStatsCalculator.calculate(WarType.WAR, emptyList())
        }
    }

    @Test
    fun `两参重载从最早事件推导年月`() {
        val overview = OverviewStatsCalculator.calculate(WarType.WAR, StatsFixture20.warDetails(9))

        assertEquals(2026, overview.year)
        assertEquals(9, overview.month)
        assertEquals(3, overview.eventCount)
    }

    @Test
    fun `全部空刀时比率与均值为0不出现NaN`() {
        val detail = statsDetail(
            id = "empty",
            participants = listOf(
                ParticipantSpec(
                    memberId = 1,
                    rank = 1,
                    totalStars = 0,
                    attacks = listOf(AttackSpec(1, 0), AttackSpec(2, 0)),
                ),
            ),
        )

        val overview = OverviewStatsCalculator.calculate(WarType.WAR, listOf(detail), 2026, 9)

        assertEquals(0, overview.usedAttackCount)
        assertEquals(2, overview.theoreticalSlotCount)
        assertEquals(0.0, overview.attackRate, eps)
        assertEquals(0.0, overview.threeStarRate, eps)
        assertEquals(0.0, overview.averageDestruction, eps)
    }

    @Test
    fun `进攻率在超过理论槽位时clamp到1`() {
        // 联赛每场只允许 1 个进攻槽位；模型层允许一条记录存 2 刀，统计必须 clamp（PRD 6.8）。
        val detail = statsDetail(
            id = "overflow",
            type = WarType.LEAGUE,
            round = 1,
            participants = listOf(
                ParticipantSpec(
                    memberId = 1,
                    rank = 1,
                    totalStars = 3,
                    attacks = listOf(AttackSpec(1, 100), AttackSpec(2, 100)),
                ),
            ),
        )

        val overview = OverviewStatsCalculator.calculate(WarType.LEAGUE, listOf(detail), 2026, 9)

        assertEquals(1, overview.theoreticalSlotCount)
        assertEquals(2, overview.usedAttackCount)
        assertEquals(1.0, overview.attackRate, eps)
        assertEquals(1.0, overview.threeStarRate, eps)
    }

    @Test
    fun `聚合场均摧毁率按使用进攻次数加权`() {
        val first = statsDetail(
            id = "l1",
            type = WarType.LEAGUE,
            round = 1,
            participants = listOf(
                ParticipantSpec(
                    memberId = 1,
                    rank = 1,
                    totalStars = 3,
                    attacks = listOf(AttackSpec(1, 100)),
                ),
            ),
        )
        val second = statsDetail(
            id = "l2",
            type = WarType.LEAGUE,
            round = 2,
            participants = listOf(
                ParticipantSpec(
                    memberId = 2,
                    rank = 1,
                    totalStars = 1,
                    attacks = listOf(AttackSpec(1, 50)),
                ),
            ),
        )

        val overview = OverviewStatsCalculator.calculate(WarType.LEAGUE, listOf(first, second), 2026, 9)

        assertEquals(2, overview.usedAttackCount)
        assertEquals(75.0, overview.averageDestruction, eps)
        assertEquals(0.5, overview.threeStarRate, eps)
    }

    @Test
    fun `类型不匹配时拒绝计算`() {
        assertThrows(IllegalArgumentException::class.java) {
            OverviewStatsCalculator.calculate(WarType.WAR, StatsFixture20.leagueDetails(9), 2026, 9)
        }
    }

    @Test
    fun `月份非法时拒绝计算`() {
        assertThrows(IllegalArgumentException::class.java) {
            OverviewStatsCalculator.calculate(WarType.WAR, emptyList(), 2026, 13)
        }
    }
}
