package com.cocwar.next.domain.rule.stats

import com.cocwar.next.domain.model.WarType
import com.cocwar.next.domain.rule.stats.fixtures.StatsFixture20
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 成员数据视图的公式、clamp、空态与排序稳定性（PRD FR-4.3 / 6.4 / 6.8）。
 * fixture 场景见 [MemberStatsCalculatorTest]。
 */
class MemberStatsCalculatorFormulaTest {

    private val eps = 1e-9

    private fun paddedName(memberId: Int): String = "成员" + memberId.toString().padStart(2, '0')


    @Test
    fun `无使用进攻时比率全为0且不出现NaN`() {
        val detail = statsDetail(
            id = "e1",
            participants = listOf(
                ParticipantSpec(
                    memberId = 1,
                    rank = 1,
                    totalStars = 0,
                    attacks = listOf(AttackSpec(1, 0), AttackSpec(2, 0)),
                ),
            ),
        )

        val data = MemberStatsCalculator.calculate(
            WarType.WAR,
            listOf(detail),
            listOf(statsMember(1)),
            listOf(statsRosterMember(1)),
        )

        val row = data.members.single()
        assertEquals(1, row.participated)
        assertEquals(0, row.attacked)
        assertEquals(0, row.usedAttackCount)
        assertEquals(0.0, row.threeStarRate, eps)
        assertEquals(0.0, row.starRate, eps)
        assertEquals(0.0, row.averageDestruction, eps)
        assertEquals(0.0, row.avgStars, eps)
        assertEquals(1.0, row.participationRate, eps)
        assertEquals(0.0, row.effectiveRate, eps)
        assertEquals(2, row.eventBreakdown.single().attacks.size)
    }

    @Test
    fun `星率按有效贡献除使用进攻乘三并clamp`() {
        // 成员星数 10 但只有 1 次使用进攻：原始比值 >1，必须 clamp 到 1（PRD 6.2/6.8）。
        val detail = statsDetail(
            id = "e1",
            participants = listOf(
                ParticipantSpec(
                    memberId = 1,
                    rank = 1,
                    totalStars = 10,
                    attacks = listOf(AttackSpec(1, 100)),
                ),
            ),
        )

        val data = MemberStatsCalculator.calculate(
            WarType.WAR,
            listOf(detail),
            listOf(statsMember(1)),
            listOf(statsRosterMember(1)),
        )

        val row = data.members.single()
        assertEquals(10, row.totalStars)
        assertEquals(1.0, row.starRate, eps)
        assertEquals(1.0, row.threeStarRate, eps)
    }

    @Test
    fun `场均摧毁率按已使用进攻合并计算`() {
        val first = statsDetail(
            id = "e1",
            createdAt = STATS_TEST_TIME,
            participants = listOf(
                ParticipantSpec(
                    memberId = 1,
                    rank = 1,
                    totalStars = 3,
                    attacks = listOf(AttackSpec(1, 100), AttackSpec(2, 0)),
                ),
            ),
        )
        val second = statsDetail(
            id = "e2",
            createdAt = STATS_TEST_TIME + 1000,
            participants = listOf(
                ParticipantSpec(
                    memberId = 1,
                    rank = 2,
                    totalStars = 1,
                    attacks = listOf(AttackSpec(1, 50)),
                ),
            ),
        )

        val data = MemberStatsCalculator.calculate(
            WarType.WAR,
            listOf(second, first),
            listOf(statsMember(1)),
            listOf(statsRosterMember(1)),
        )

        val row = data.members.single()
        assertEquals(2, row.participated)
        assertEquals(2, row.attacked)
        assertEquals(4, row.totalStars)
        assertEquals(2, row.usedAttackCount)
        assertEquals(75.0, row.averageDestruction, eps)
        assertEquals(0.5, row.threeStarRate, eps)
        assertEquals(2.0 / 3.0, row.starRate, eps)
        assertEquals(2.0, row.avgStars, eps)
        assertEquals(listOf("事件-e1", "事件-e2"), row.eventBreakdown.map { it.eventName })
    }

    @Test
    fun `同分成员按名字与在册排序稳定`() {
        val detail = statsDetail(
            id = "e1",
            participants = listOf(
                ParticipantSpec(memberId = 1, rank = 1, totalStars = 3, attacks = listOf(AttackSpec(1, 100))),
                ParticipantSpec(memberId = 2, rank = 2, totalStars = 3, attacks = listOf(AttackSpec(1, 100))),
            ),
        )
        val roster = listOf(
            statsRosterMember(memberId = 1, name = "B成员"),
            statsRosterMember(memberId = 2, name = "A成员"),
        )

        val data = MemberStatsCalculator.calculate(WarType.WAR, listOf(detail), roster.map { it.member }, roster)

        assertEquals(listOf("A成员", "B成员"), data.members.map { it.displayName })
    }

    @Test
    fun `汇总计数满足模型约束`() {
        val detail = statsDetail(
            id = "e1",
            participants = listOf(ParticipantSpec(memberId = 2, rank = 1, totalStars = 0)),
        )
        val roster = listOf(statsRosterMember(1), statsRosterMember(2), statsRosterMember(3))

        val data = MemberStatsCalculator.calculate(WarType.WAR, listOf(detail), roster.map { it.member }, roster)

        assertEquals(3, data.rosterCount)
        assertEquals(1, data.participatedCount)
        assertEquals(2, data.notParticipatedCount)
        assertEquals(3, data.members.size)
        assertNotNull(data.members.firstOrNull { it.memberId == 2L })
    }

    @Test
    fun `空详情时空花名册返回空视图`() {
        val data = MemberStatsCalculator.calculate(
            WarType.WAR,
            emptyList(),
            StatsFixture20.members,
            emptyList(),
        )

        assertTrue(data.rosterEmpty)
        assertEquals(0, data.rosterCount)
        assertEquals(0, data.participatedCount)
        assertEquals(0, data.notParticipatedCount)
        assertTrue(data.members.isEmpty())
    }

    @Test
    fun `类型不匹配时拒绝计算`() {
        assertThrows(IllegalArgumentException::class.java) {
            MemberStatsCalculator.calculate(
                WarType.WAR,
                StatsFixture20.leagueDetails(9),
                StatsFixture20.members,
                StatsFixture20.roster,
            )
        }
    }

}
