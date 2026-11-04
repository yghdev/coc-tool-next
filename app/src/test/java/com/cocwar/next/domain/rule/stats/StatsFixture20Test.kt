package com.cocwar.next.domain.rule.stats

import com.cocwar.next.domain.model.LinkStatus
import com.cocwar.next.domain.rule.stats.fixtures.StatsFixture20
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * PRD 11.3 fixture 自身的完整性（期望值手算，不由被测 calculator 生成）。
 *
 * 规模：12 场部落战 + 8 场联赛，跨 2026 年 9/10/11 三个月，40 名成员（35 在册）。
 */
class StatsFixture20Test {

    @Test
    fun `fixture规模为12场部落战加8场联赛`() {
        assertEquals(StatsFixture20.WAR_EVENT_COUNT, StatsFixture20.warDetailsByMonth.values.sumOf { it.size })
        assertEquals(StatsFixture20.LEAGUE_EVENT_COUNT, StatsFixture20.leagueDetailsByMonth.values.sumOf { it.size })
        assertEquals(20, StatsFixture20.allDetails.size)
        assertEquals(listOf(9, 10, 11), StatsFixture20.warDetailsByMonth.keys.toList())
        assertEquals(listOf(9, 10, 11), StatsFixture20.leagueDetailsByMonth.keys.toList())
    }

    @Test
    fun `每月场次数与手算一致`() {
        listOf(9, 10, 11).forEach { month ->
            assertEquals(
                "2026-${month} 部落战场次",
                StatsFixture20.WAR_COUNT_BY_MONTH.getValue(month),
                StatsFixture20.warDetails(month).size,
            )
            assertEquals(
                "2026-${month} 联赛场次",
                StatsFixture20.LEAGUE_COUNT_BY_MONTH.getValue(month),
                StatsFixture20.leagueDetails(month).size,
            )
        }
    }

    @Test
    fun `fixture有40名成员其中35名在册`() {
        assertEquals(StatsFixture20.MEMBER_COUNT, StatsFixture20.members.size)
        assertEquals(StatsFixture20.ROSTER_COUNT, StatsFixture20.roster.size)
        assertEquals((1L..35L).toList(), StatsFixture20.roster.map { it.member.id })
        // 36..40 有战绩但不在册（已离队），用于验证成员数据隐藏 / 赛季保留。
        assertTrue(StatsFixture20.roster.none { it.member.id in 36L..40L })
    }

    @Test
    fun `每场clanTotalStars等于成员有效贡献之和`() {
        StatsFixture20.allDetails.forEach { detail ->
            val sum = detail.members.sumOf { it.warMember.totalStars }
            assertEquals(
                "事件 ${detail.event.name} 的 clanTotalStars 必须与 Σ 成员有效贡献一致（PRD 6.9）",
                detail.event.clanTotalStars,
                sum,
            )
        }
    }

    /** RL-14：部落战补刀数据里 rawStars 直接求和会得到错误值。 */
    @Test
    fun `部落战补刀的rawStars求和不等于有效贡献`() {
        val detail = StatsFixture20.warDetails(9).first()

        val rawStarsSum = detail.members.flatMap { it.attacks }.sumOf { it.rawStars ?: 0 }
        val effectiveStars = detail.members.sumOf { it.warMember.totalStars }

        assertEquals(95, rawStarsSum)
        assertEquals(StatsFixture20.WAR_TOTAL_STARS, effectiveStars)
        assertNotEquals("拿 rawStars 直接求和会得到 95，与有效贡献 55 不同", rawStarsSum, effectiveStars)
    }

    @Test
    fun `部落战与联赛的rank都是连续的1到N`() {
        StatsFixture20.warDetailsByMonth.values.flatten().forEach { detail ->
            assertEquals((1..StatsFixture20.WAR_MEMBER_COUNT).toList(), detail.members.map { it.warMember.rank })
        }
        StatsFixture20.leagueDetailsByMonth.values.flatten().forEach { detail ->
            assertEquals((1..detail.members.size).toList(), detail.members.map { it.warMember.rank })
        }
    }

    @Test
    fun `联赛每人只有一个进攻槽位`() {
        StatsFixture20.leagueDetailsByMonth.values.flatten().forEach { detail ->
            detail.members.forEach { memberWithAttacks ->
                assertEquals(1, memberWithAttacks.attacks.size)
            }
        }
    }

    @Test
    fun `fixture含待确认身份与同名成员`() {
        val pendingCount = StatsFixture20.allDetails.sumOf { detail ->
            detail.members.count { it.warMember.linkStatus == LinkStatus.PENDING }
        }
        assertEquals(4, pendingCount)

        val leagueDetail = StatsFixture20.leagueDetails(9).first()
        val sameNameMembers = leagueDetail.members.filter { it.warMember.rawName == "余味" }
        assertEquals(2, sameNameMembers.size)
        assertEquals(setOf(36L, 37L), sameNameMembers.map { it.warMember.memberId }.toSet())
        assertEquals(
            setOf("余味1", "余味2"),
            sameNameMembers.map { it.warMember.playerName }.toSet(),
        )
    }

    @Test
    fun `十月的第三场联赛少一人用于验证缺阵`() {
        val octoberRounds = StatsFixture20.leagueDetails(10)
        val third = octoberRounds.first { it.event.round == 3 }

        assertEquals(24, third.members.size)
        assertTrue(third.members.none { it.warMember.memberId == 40L })
    }
}
