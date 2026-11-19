package com.cocwar.next.domain.rule.stats

import com.cocwar.next.domain.model.Role
import com.cocwar.next.domain.model.WarType
import com.cocwar.next.domain.rule.stats.fixtures.StatsFixture20
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 成员数据视图（PRD FR-4.3 / 6.4 / 6.5 / 6.8）的 fixture 场景。
 *
 * 统计页按「类型」过滤，因此本文件的成员视图只统计该类型的场次：
 * 9/10/11 月分别有 3/4/5 场部落战。手算模式：成员 1..10 每场 3 星/1 刀；
 * 11..20 每场 2 星/2 刀（各 60）；21..25 只参战不出刀；26..30 每场 1 星/1 刀（50）；
 * 31..35 零参战；36..40 只打联赛且已离队。
 * 公式与边界见 [MemberStatsCalculatorFormulaTest]。
 */
class MemberStatsCalculatorTest {

    private val eps = 1e-9

    private fun fixtureMemberData(month: Int) = MemberStatsCalculator.calculate(
        WarType.WAR,
        StatsFixture20.warDetails(month),
        StatsFixture20.members,
        StatsFixture20.roster,
    )

    private fun paddedName(memberId: Int): String = "成员" + memberId.toString().padStart(2, '0')

    private fun expectedParticipationOrder(): List<String> =
        ((1..10) + (11..20) + (26..30) + (21..25) + (31..35)).map { paddedName(it) }


    @Test
    fun `fixture 九月成员数据汇总与手算一致`() {
        val data = fixtureMemberData(9)

        assertFalse(data.rosterEmpty)
        assertEquals(35, data.rosterCount)
        assertEquals(30, data.participatedCount)
        assertEquals(5, data.notParticipatedCount)
        assertEquals(35, data.members.size)
    }

    @Test
    fun `fixture 九月成员排序符合PRD6_5`() {
        val data = fixtureMemberData(9)

        assertEquals(expectedParticipationOrder(), data.members.map { it.displayName })
    }

    @Test
    fun `fixture 三名成员公式与手算一致`() {
        val data = fixtureMemberData(9)
        val byId = data.members.associateBy { it.memberId }

        // 统计页按「类型」过滤：本视图只含 9 月的 3 场部落战。
        // 成员 1（部落战 rank1）：每场 3 星、1 次使用进攻、100 摧毁。
        val member1 = byId.getValue(1)
        assertEquals("成员01", member1.displayName)
        assertEquals(Role.LEADER, member1.role)
        assertTrue(member1.inRoster)
        assertEquals(3, member1.participated)
        assertEquals(3, member1.attacked)
        assertEquals(0, member1.missedCount)
        assertEquals(9, member1.totalStars)
        assertEquals(3.0, member1.avgStars, eps)
        assertEquals(3, member1.usedAttackCount)
        assertEquals(3, member1.threeStarCount)
        assertEquals(1.0, member1.threeStarRate, eps)
        assertEquals(100.0, member1.averageDestruction, eps)
        assertEquals(1.0, member1.starRate, eps)
        assertEquals(1.0, member1.participationRate, eps)
        assertEquals(1.0, member1.effectiveRate, eps)
        assertTrue(member1.hasParticipation)

        // 成员 11（部落战 rank11 两刀各 60）：总星 6、使用进攻 6、场均 60。
        val member11 = byId.getValue(11)
        assertEquals(3, member11.participated)
        assertEquals(3, member11.attacked)
        assertEquals(6, member11.totalStars)
        assertEquals(2.0, member11.avgStars, eps)
        assertEquals(6, member11.usedAttackCount)
        assertEquals(0, member11.threeStarCount)
        assertEquals(0.0, member11.threeStarRate, eps)
        assertEquals(60.0, member11.averageDestruction, eps)
        assertEquals(1.0 / 3.0, member11.starRate, eps)
        assertEquals(1.0, member11.participationRate, eps)

        // 成员 21（部落战 rank21 两刀皆空）：参战不出刀。
        val member21 = byId.getValue(21)
        assertEquals(3, member21.participated)
        assertEquals(0, member21.attacked)
        assertEquals(3, member21.missedCount)
        assertTrue(member21.hasParticipation)
        assertEquals(0, member21.totalStars)
        assertEquals(0.0, member21.avgStars, eps)
        assertEquals(0, member21.usedAttackCount)
        assertEquals(0.0, member21.averageDestruction, eps)
        assertEquals(0.0, member21.starRate, eps)
        assertEquals(1.0, member21.participationRate, eps)
        assertEquals(0.0, member21.effectiveRate, eps)

        // 成员 26（部落战 rank26 一刀 50）：1 星、1 次使用进攻。
        val member26 = byId.getValue(26)
        assertEquals(3, member26.participated)
        assertEquals(3, member26.attacked)
        assertEquals(3, member26.totalStars)
        assertEquals(1.0, member26.avgStars, eps)
        assertEquals(3, member26.usedAttackCount)
        assertEquals(50.0, member26.averageDestruction, eps)
        assertEquals(1.0 / 3.0, member26.starRate, eps)
        assertEquals(1.0, member26.participationRate, eps)

        // 成员 31（在册但零参战）：补零值行。
        val member31 = byId.getValue(31)
        assertTrue(member31.inRoster)
        assertEquals(0, member31.participated)
        assertEquals(0, member31.attacked)
        assertEquals(0, member31.missedCount)
        assertEquals(0, member31.totalStars)
        assertEquals(0.0, member31.avgStars, eps)
        assertEquals(0.0, member31.participationRate, eps)
        assertEquals(0.0, member31.effectiveRate, eps)
        assertFalse(member31.hasParticipation)
        assertTrue(member31.eventBreakdown.isEmpty())
    }

    @Test
    fun `fixture 十月与十一月的成员公式随场次数变化`() {
        val october = fixtureMemberData(10).members.associateBy { it.memberId }
        val november = fixtureMemberData(11).members.associateBy { it.memberId }

        // 10 月 4 场部落战；11 月 5 场部落战（统计页按类型过滤，联赛不计入本视图）。
        val octoberMember1 = october.getValue(1)
        assertEquals(4, octoberMember1.participated)
        assertEquals(12, octoberMember1.totalStars)
        assertEquals(4, octoberMember1.usedAttackCount)

        val octoberMember11 = october.getValue(11)
        assertEquals(4, octoberMember11.participated)
        assertEquals(8, octoberMember11.totalStars)
        assertEquals(2.0, octoberMember11.avgStars, eps)
        assertEquals(60.0, octoberMember11.averageDestruction, eps)

        val novemberMember1 = november.getValue(1)
        assertEquals(5, novemberMember1.participated)
        assertEquals(15, novemberMember1.totalStars)
        assertEquals(5, novemberMember1.usedAttackCount)

        val novemberMember11 = november.getValue(11)
        assertEquals(10, novemberMember11.totalStars)
        assertEquals(2.0, novemberMember11.avgStars, eps)
        assertEquals(60.0, novemberMember11.averageDestruction, eps)

        val novemberMember21 = november.getValue(21)
        assertEquals(5, novemberMember21.missedCount)
        assertEquals(1.0, novemberMember21.participationRate, eps)
    }

    @Test
    fun `fixture 已离队成员在成员数据视图中整行隐藏`() {
        val data = fixtureMemberData(9)
        val visibleIds = data.members.map { it.memberId }.toSet()

        assertTrue(data.members.all { it.inRoster })
        assertTrue(visibleIds.none { it in 36L..40L })
    }

    // ---------- 花名册为空：按战绩列出（FR-4.3） ----------

    @Test
    fun `fixture 花名册为空时按战绩列出且包含已离队`() {
        // 联赛范围的参与者是 1..20 号 + 36..40 号（21..30 号只打部落战，不在该范围）。
        val data = MemberStatsCalculator.calculate(
            WarType.LEAGUE,
            StatsFixture20.leagueDetails(11),
            StatsFixture20.members,
            emptyList(),
        )

        assertTrue(data.rosterEmpty)
        assertEquals(0, data.rosterCount)
        assertEquals(25, data.participatedCount)
        assertEquals(0, data.notParticipatedCount)
        assertEquals(25, data.members.size)
        assertTrue(data.members.all { it.hasParticipation })
        // 不补零行：该范围内没有战绩的成员不会出现。
        assertTrue(data.members.none { it.memberId in 21L..35L })

        val expectedOrder = (1..10).map { paddedName(it) } +
            (11..20).map { paddedName(it) } +
            listOf("余味1", "余味2", "成员38", "成员39", "成员40")
        assertEquals(expectedOrder, data.members.map { it.displayName })

        // 36/37 是同名「余味」的两个身份：按 memberId 各自独立成行。
        val fallbackRows = data.members.filter { it.memberId in 36L..40L }
        assertEquals(5, fallbackRows.size)
        assertEquals(setOf(36L, 37L, 38L, 39L, 40L), fallbackRows.map { it.memberId }.toSet())

        val member36 = data.members.first { it.memberId == 36L }
        assertFalse(member36.inRoster)
        assertEquals(Role.ELDER, member36.role)
        assertEquals(3, member36.participated)
        assertEquals(1, member36.attacked)
        assertEquals(3, member36.totalStars)
        assertEquals(1, member36.threeStarCount)
        assertEquals(1.0, member36.starRate, eps)
        assertEquals(100.0, member36.averageDestruction, eps)
    }

    // ---------- 边界与公式 ----------

    @Test
    fun `空详情时在册成员全部补零沉底`() {
        val data = MemberStatsCalculator.calculate(
            WarType.WAR,
            emptyList(),
            StatsFixture20.members,
            StatsFixture20.roster,
        )

        assertEquals(35, data.members.size)
        assertEquals(0, data.participatedCount)
        assertEquals(35, data.notParticipatedCount)
        assertTrue(data.members.all { !it.hasParticipation && it.totalStars == 0 })
        assertEquals(
            (1..35).map { paddedName(it) },
            data.members.map { it.displayName },
        )
    }

    @Test
    fun `fixture 联赛类型的成员数据只统计联赛场次`() {
        val data = MemberStatsCalculator.calculate(
            WarType.LEAGUE,
            StatsFixture20.leagueDetails(9),
            StatsFixture20.members,
            StatsFixture20.roster,
        )

        // 9 月 2 场联赛：在册 1..20 号参战，21..35 号零参战沉底，36..40 号已离队隐藏。
        assertEquals(35, data.rosterCount)
        assertEquals(20, data.participatedCount)
        assertEquals(15, data.notParticipatedCount)
        assertEquals(35, data.members.size)
        assertTrue(data.members.none { it.memberId in 36L..40L })

        val byId = data.members.associateBy { it.memberId }
        val member1 = byId.getValue(1)
        assertEquals(2, member1.participated)
        assertEquals(2, member1.attacked)
        assertEquals(6, member1.totalStars)
        assertEquals(2, member1.usedAttackCount)
        assertEquals(100.0, member1.averageDestruction, eps)

        val member11 = byId.getValue(11)
        assertEquals(2, member11.participated)
        assertEquals(2, member11.totalStars)
        assertEquals(40.0, member11.averageDestruction, eps)
        assertEquals(1.0 / 3.0, member11.starRate, eps)

        val member25 = byId.getValue(25)
        assertEquals(0, member25.participated)
        assertFalse(member25.hasParticipation)
    }

    // ---------------------------------------------------------------------
    // 成员详情页轻量读（FR-6.5）：calculateForMember 与全量管线同口径
    // ---------------------------------------------------------------------

    @Test
    fun `单成员计算与全量管线逐字段一致`() {
        val details = StatsFixture20.warDetails(9)
        val singleDetails = details.map { detail ->
            detail.copy(members = detail.members.filter { row -> row.warMember.memberId == 1L })
        }
        val pipeline = fixtureMemberData(9).members.first { it.memberId == 1L }

        val single = MemberStatsCalculator.calculateForMember(
            memberId = 1L,
            type = WarType.WAR,
            details = singleDetails,
            totalEventCount = details.size,
            member = StatsFixture20.members.first { it.id == 1L },
            roster = StatsFixture20.roster,
        )

        assertNotNull(single)
        assertEquals(pipeline, single)
    }

    @Test
    fun `单成员计算在册零参战补零行`() {
        val single = MemberStatsCalculator.calculateForMember(
            memberId = 31L,
            type = WarType.WAR,
            details = emptyList(),
            totalEventCount = 3,
            member = StatsFixture20.members.first { it.id == 31L },
            roster = StatsFixture20.roster,
        )

        assertNotNull(single)
        val stats = single!!
        assertEquals(0, stats.participated)
        assertEquals(0.0, stats.participationRate, eps)
        assertFalse(stats.hasParticipation)
        assertEquals(paddedName(31), stats.displayName)
        assertTrue(stats.inRoster)
    }

    @Test
    fun `单成员计算离队成员无战绩返回null`() {
        val single = MemberStatsCalculator.calculateForMember(
            memberId = 36L,
            type = WarType.WAR,
            details = emptyList(),
            totalEventCount = 3,
            member = StatsFixture20.members.first { it.id == 36L },
            roster = StatsFixture20.roster,
        )

        assertNull(single)
    }

    @Test
    fun `单成员计算花名册空退回按战绩列出`() {
        val details = StatsFixture20.leagueDetails(9)
        val pipeline = MemberStatsCalculator.calculate(
            WarType.LEAGUE,
            details,
            StatsFixture20.members,
            emptyList(),
        ).members.first { it.memberId == 36L }
        val singleDetails = details.map { detail ->
            detail.copy(members = detail.members.filter { row -> row.warMember.memberId == 36L })
        }

        val single = MemberStatsCalculator.calculateForMember(
            memberId = 36L,
            type = WarType.LEAGUE,
            details = singleDetails,
            totalEventCount = details.size,
            member = StatsFixture20.members.first { it.id == 36L },
            roster = emptyList(),
        )

        assertNotNull(single)
        assertEquals(pipeline, single)
    }

    @Test
    fun `单成员计算花名册空且无战绩返回null`() {
        val single = MemberStatsCalculator.calculateForMember(
            memberId = 31L,
            type = WarType.WAR,
            details = emptyList(),
            totalEventCount = 3,
            member = StatsFixture20.members.first { it.id == 31L },
            roster = emptyList(),
        )

        assertNull(single)
    }
}
