package com.cocwar.next.domain.rule.stats

import com.cocwar.next.domain.model.Attack
import com.cocwar.next.domain.model.Role
import com.cocwar.next.domain.model.WarMember
import com.cocwar.next.domain.model.WarMemberWithAttacks
import com.cocwar.next.domain.model.WarType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 单场统计（PRD 6.3 / 6.1 / 6.8）：逐字段断言 + 零分母不 NaN + 空刀名单。
 *
 * 所有期望值来自 PRD 第 6 章公式手算，例如三星率 = 三星次数 ÷ 使用进攻次数。
 */
class SingleEventStatsTest {

    private fun member(
        rank: Int,
        totalStars: Int,
        destructions: List<Int> = emptyList(),
        memberId: Long = rank.toLong(),
    ): WarMemberWithAttacks {
        val warMember = WarMember(
            eventId = "event-1",
            memberId = memberId,
            rawName = "成员$rank",
            playerName = "成员$rank",
            rank = rank,
            roleSnapshot = Role.MEMBER,
            totalStars = totalStars,
        )
        val attacks = destructions.mapIndexed { index, destruction ->
            Attack(
                warMemberId = 1L,
                order = index + 1,
                destruction = destruction,
                opponentRank = null,
            )
        }
        return WarMemberWithAttacks(warMember = warMember, attacks = attacks)
    }

    // ------------------------------------------------------------------
    // 6.3 全部字段
    // ------------------------------------------------------------------

    @Test
    fun `PRD6_3 单场统计逐字段`() {
        val members = listOf(
            // A：两刀都用掉，一刀三星 100%、一刀 80%。
            member(rank = 1, totalStars = 3, destructions = listOf(100, 80)),
            // B：一刀 50%，第二刀空刀占位 0。
            member(rank = 2, totalStars = 1, destructions = listOf(50, 0)),
            // C：一次都没出刀。
            member(rank = 3, totalStars = 0),
        )

        val stats = SingleEventStatsCalculator.calculate(WarType.WAR, members)

        assertEquals("成员数 = WarMember 行数", 3, stats.memberCount)
        assertEquals("出刀人数 = 至少一次 destruction > 0", 2, stats.attackedMemberCount)
        assertEquals("空刀人数 = 成员数 − 出刀人数", 1, stats.emptyAttackMemberCount)
        assertEquals("使用进攻次数 = destruction > 0 的条数", 3, stats.usedAttackCount)
        assertEquals("理论槽位 = 成员数 × 2", 6, stats.theoreticalSlotCount)
        assertEquals("三星次数 = destruction == 100 的条数", 1, stats.threeStarCount)
        assertEquals("三星率 = 三星次数 ÷ 使用进攻次数", 1.0 / 3.0, stats.threeStarRate, 1e-9)
        assertEquals(
            "场均摧毁率 = 已使用进攻摧毁率均值 (100+80+50)/3",
            230.0 / 3.0,
            stats.averageDestruction,
            1e-9,
        )
        assertEquals("参与率 = 使用进攻次数 ÷ 理论槽位", 0.5, stats.participationRate, 1e-9)
        assertEquals("成员星数合计 = Σ totalStars（有效贡献）", 4, stats.memberStarsSum)
    }

    @Test
    fun `联赛理论槽位为成员数乘1`() {
        val members = listOf(
            member(rank = 1, totalStars = 2, destructions = listOf(80)),
            member(rank = 2, totalStars = 3, destructions = listOf(100)),
        )

        val stats = SingleEventStatsCalculator.calculate(WarType.LEAGUE, members)

        assertEquals(2, stats.theoreticalSlotCount)
        assertEquals(1.0, stats.participationRate, 1e-9)
        assertEquals(0.5, stats.threeStarRate, 1e-9)
        assertEquals(90.0, stats.averageDestruction, 1e-9)
        assertEquals(5, stats.memberStarsSum)
    }

    @Test
    fun `三星次数只认destruction等于100`() {
        val members = listOf(
            member(rank = 1, totalStars = 3, destructions = listOf(100, 99)),
        )

        val stats = SingleEventStatsCalculator.calculate(WarType.WAR, members)

        assertEquals(1, stats.threeStarCount)
        assertEquals(2, stats.usedAttackCount)
        assertEquals(0.5, stats.threeStarRate, 1e-9)
    }

    @Test
    fun `空刀占位不计入使用进攻次数与三星次数`() {
        val members = listOf(
            member(rank = 1, totalStars = 0, destructions = listOf(0, 0)),
        )

        val stats = SingleEventStatsCalculator.calculate(WarType.WAR, members)

        assertEquals(0, stats.usedAttackCount)
        assertEquals(0, stats.threeStarCount)
        assertEquals(1, stats.emptyAttackMemberCount)
    }

    @Test
    fun `成员星数合计用totalStars不是rawStars之和`() {
        // RL-14 反向断言：两刀 rawStars 之和 = 6，但有效贡献按游戏显示值 = 3。
        val warMember = WarMember(
            eventId = "event-1",
            memberId = 1L,
            rawName = "补刀手",
            playerName = "补刀手",
            rank = 1,
            roleSnapshot = Role.MEMBER,
            totalStars = 3,
        )
        val memberWithAttacks = WarMemberWithAttacks(
            warMember = warMember,
            attacks = listOf(
                Attack(warMemberId = 1L, order = 1, destruction = 100, rawStars = 3),
                Attack(warMemberId = 1L, order = 2, destruction = 100, rawStars = 3),
            ),
        )

        val stats = SingleEventStatsCalculator.calculate(WarType.WAR, listOf(memberWithAttacks))

        assertEquals("有效贡献 = 游戏显示的 totalStars", 3, stats.memberStarsSum)
        assertTrue("rawStars 之和不等于有效贡献", stats.memberStarsSum != 6)
    }

    // ------------------------------------------------------------------
    // 零分母与空集合（PRD 6.8：绝不返回 NaN）
    // ------------------------------------------------------------------

    @Test
    fun `全员空刀 零分母返回0且不NaN`() {
        val members = listOf(
            member(rank = 1, totalStars = 0, destructions = listOf(0, 0)),
            member(rank = 2, totalStars = 0),
        )

        val stats = SingleEventStatsCalculator.calculate(WarType.WAR, members)

        assertEquals(0.0, stats.threeStarRate, 0.0)
        assertEquals(0.0, stats.averageDestruction, 0.0)
        assertEquals(0.0, stats.participationRate, 0.0)
        assertFalse(stats.threeStarRate.isNaN())
        assertFalse(stats.averageDestruction.isNaN())
        assertFalse(stats.participationRate.isNaN())
    }

    @Test
    fun `空成员集合所有比率为0且不NaN`() {
        val stats = SingleEventStatsCalculator.calculate(WarType.WAR, emptyList())

        assertEquals(0, stats.memberCount)
        assertEquals(0, stats.attackedMemberCount)
        assertEquals(0, stats.emptyAttackMemberCount)
        assertEquals(0, stats.usedAttackCount)
        assertEquals(0, stats.theoreticalSlotCount)
        assertEquals(0, stats.threeStarCount)
        assertEquals(0.0, stats.threeStarRate, 0.0)
        assertEquals(0.0, stats.averageDestruction, 0.0)
        assertEquals(0.0, stats.participationRate, 0.0)
        assertEquals(0, stats.memberStarsSum)
        assertFalse(stats.threeStarRate.isNaN())
        assertFalse(stats.averageDestruction.isNaN())
        assertFalse(stats.participationRate.isNaN())
    }

    @Test
    fun `参与率clamp到1以内`() {
        // 数据非法（3 个成员 3 刀 > 联赛 3 槽位不可能，但函数必须 clamp 0..1）。
        val members = listOf(
            member(rank = 1, totalStars = 3, destructions = listOf(100, 90)),
            member(rank = 2, totalStars = 3, destructions = listOf(100, 90)),
        )

        val stats = SingleEventStatsCalculator.calculate(WarType.LEAGUE, members)

        assertEquals(2, stats.theoreticalSlotCount)
        assertEquals(1.0, stats.participationRate, 1e-9)
    }

    // ------------------------------------------------------------------
    // 空刀人员（PRD FR-3.5：按 rank 升序）
    // ------------------------------------------------------------------

    @Test
    fun `空刀成员按rank升序且排除出刀者`() {
        val members = listOf(
            member(rank = 3, totalStars = 0),
            member(rank = 1, totalStars = 2, destructions = listOf(80)),
            member(rank = 2, totalStars = 0, destructions = listOf(0, 0)),
            member(rank = 4, totalStars = 0),
        )

        val empty = emptyAttackMembers(WarType.WAR, members)

        assertEquals(listOf(2, 3, 4), empty.map { it.warMember.rank })
        assertEquals(listOf("成员2", "成员3", "成员4"), empty.map { it.warMember.playerName })
    }

    @Test
    fun `空刀成员对联赛同样生效`() {
        val members = listOf(
            member(rank = 2, totalStars = 0),
            member(rank = 1, totalStars = 1, destructions = listOf(50)),
        )

        assertEquals(listOf(2), emptyAttackMembers(WarType.LEAGUE, members).map { it.warMember.rank })
    }
}
