package com.cocwar.next.domain.rule.stats

import com.cocwar.next.domain.rule.stats.fixtures.StatsFixture20
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 预警视图（PRD FR-4.4 / 6.5）：范围内「参与但一次都没出刀」的在册成员。
 *
 * fixture 手算：21..25 号成员每月参加全部部落战、两刀皆空，空刀场次 = 该月部落战场次数。
 */
class AlertStatsCalculatorTest {

    @Test
    fun `fixture 九月预警列出21到25号且空刀3场`() {
        val alerts = AlertStatsCalculator.calculate(
            StatsFixture20.warDetails(9),
            StatsFixture20.members,
            StatsFixture20.roster,
        )

        assertEquals(5, alerts.size)
        assertEquals((21L..25L).toList(), alerts.map { it.memberId })
        assertEquals(listOf(3, 3, 3, 3, 3), alerts.map { it.missedCount })
        assertEquals(listOf(3, 3, 3, 3, 3), alerts.map { it.participatedCount })
        // 最近一场部落战（9 月 19 日）里 21..25 号的 rank 就是 memberId。
        assertEquals(listOf(21, 22, 23, 24, 25), alerts.map { it.latestRank })
        assertEquals(
            (21..25).map { "成员" + it.toString().padStart(2, '0') },
            alerts.map { it.displayName },
        )
    }

    @Test
    fun `fixture 十月与十一月预警空刀场次等于当月部落战场次`() {
        val october = AlertStatsCalculator.calculate(
            StatsFixture20.warDetails(10),
            StatsFixture20.members,
            StatsFixture20.roster,
        )
        assertEquals(5, october.size)
        assertEquals(listOf(4, 4, 4, 4, 4), october.map { it.missedCount })
        assertEquals(listOf(4, 4, 4, 4, 4), october.map { it.participatedCount })

        val november = AlertStatsCalculator.calculate(
            StatsFixture20.warDetails(11),
            StatsFixture20.members,
            StatsFixture20.roster,
        )
        assertEquals(5, november.size)
        assertEquals(listOf(5, 5, 5, 5, 5), november.map { it.missedCount })
    }

    @Test
    fun `fixture 联赛范围没有预警 因为空刀的36到40号不在册`() {
        val alerts = AlertStatsCalculator.calculate(
            StatsFixture20.leagueDetails(9),
            StatsFixture20.members,
            StatsFixture20.roster,
        )

        assertTrue(alerts.isEmpty())
    }

    @Test
    fun `花名册为空时不做预警判定`() {
        val alerts = AlertStatsCalculator.calculate(
            StatsFixture20.warDetails(11),
            StatsFixture20.members,
            emptyList(),
        )

        assertTrue(alerts.isEmpty())
    }

    @Test
    fun `空详情返回空预警`() {
        val alerts = AlertStatsCalculator.calculate(
            emptyList(),
            StatsFixture20.members,
            StatsFixture20.roster,
        )

        assertTrue(alerts.isEmpty())
    }

    @Test
    fun `部分出刀的成员不进入预警`() {
        val first = statsDetail(
            id = "e1",
            createdAt = STATS_TEST_TIME,
            participants = listOf(
                ParticipantSpec(
                    memberId = 1,
                    rank = 1,
                    totalStars = 0,
                    attacks = listOf(AttackSpec(1, 0), AttackSpec(2, 0)),
                ),
            ),
        )
        val second = statsDetail(
            id = "e2",
            createdAt = STATS_TEST_TIME + 1000,
            participants = listOf(
                ParticipantSpec(
                    memberId = 1,
                    rank = 1,
                    totalStars = 1,
                    attacks = listOf(AttackSpec(1, 50)),
                ),
            ),
        )
        val roster = listOf(statsRosterMember(1))

        val alerts = AlertStatsCalculator.calculate(listOf(first, second), roster.map { it.member }, roster)

        assertTrue(alerts.isEmpty())
    }

    @Test
    fun `预警排序为空刀场次降序再按最近rank升序`() {
        val first = statsDetail(
            id = "e1",
            createdAt = STATS_TEST_TIME,
            participants = listOf(
                ParticipantSpec(memberId = 1, rank = 5, totalStars = 0),
                ParticipantSpec(memberId = 2, rank = 2, totalStars = 0),
                ParticipantSpec(memberId = 3, rank = 1, totalStars = 0),
            ),
        )
        val second = statsDetail(
            id = "e2",
            createdAt = STATS_TEST_TIME + 1000,
            participants = listOf(
                // 1 号再空一刀 ⇒ 空刀 2 场，排最前。
                ParticipantSpec(memberId = 1, rank = 5, totalStars = 0),
            ),
        )
        val roster = listOf(statsRosterMember(1), statsRosterMember(2), statsRosterMember(3))

        val alerts = AlertStatsCalculator.calculate(
            listOf(second, first),
            roster.map { it.member },
            roster,
        )

        assertEquals(listOf(1L, 3L, 2L), alerts.map { it.memberId })
        assertEquals(listOf(2, 1, 1), alerts.map { it.missedCount })
        assertEquals(listOf(5, 1, 2), alerts.map { it.latestRank })
    }

    @Test
    fun `已离队成员即使参与未出刀也不出现`() {
        val detail = statsDetail(
            id = "e1",
            participants = listOf(
                ParticipantSpec(memberId = 1, rank = 1, totalStars = 0),
                ParticipantSpec(memberId = 9, rank = 2, totalStars = 0),
            ),
        )
        val roster = listOf(statsRosterMember(1, name = "张三"))

        val alerts = AlertStatsCalculator.calculate(
            listOf(detail),
            listOf(statsMember(1, "张三"), statsMember(9, "已离队")),
            roster,
        )

        assertEquals(1, alerts.size)
        assertEquals(1L, alerts.single().memberId)
        assertEquals("张三", alerts.single().displayName)
        assertEquals(1, alerts.single().missedCount)
        assertEquals(1, alerts.single().participatedCount)
        assertEquals(1, alerts.single().latestRank)
    }
}
