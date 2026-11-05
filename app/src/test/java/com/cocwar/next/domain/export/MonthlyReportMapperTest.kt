package com.cocwar.next.domain.export

import com.cocwar.next.domain.model.Role
import com.cocwar.next.domain.model.WarType
import com.cocwar.next.domain.rule.stats.MemberDataView
import com.cocwar.next.domain.rule.stats.MemberMonthlyStats
import com.cocwar.next.domain.rule.stats.MemberStatsCalculator
import com.cocwar.next.domain.rule.stats.MonthlyOverviewStats
import com.cocwar.next.domain.rule.stats.MonthlyStatsData
import com.cocwar.next.domain.rule.stats.OverviewStatsCalculator
import com.cocwar.next.domain.rule.stats.fixtures.StatsFixture20
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 月度报告映射（PRD FR-8.5）：复用 M2 的 MonthlyStatsData，只搬运不重算。
 */
class MonthlyReportMapperTest {

    private fun fixtureStats(month: Int, type: WarType): MonthlyStatsData {
        val details = when (type) {
            WarType.WAR -> StatsFixture20.warDetails(month)
            WarType.LEAGUE -> StatsFixture20.leagueDetails(month)
        }
        return MonthlyStatsData(
            type = type,
            year = 2026,
            month = month,
            overview = OverviewStatsCalculator.calculate(type, details, 2026, month),
            memberData = MemberStatsCalculator.calculate(
                type,
                details,
                StatsFixture20.members,
                StatsFixture20.roster,
            ),
            alerts = emptyList(),
            pendingIdentityCount = 0,
            globalEventCount = 20,
            monthEventCountAllTypes = StatsFixture20.detailsInMonth(month).size,
        )
    }

    @Test
    fun `从九月部落战统计映射汇总字段`() {
        val report = MonthlyReportMapper.from(fixtureStats(9, WarType.WAR), "2026年9月")

        assertEquals("2026年9月", report.monthLabel)
        assertEquals("部落战", report.typeLabel)
        assertEquals(3, report.eventCount)
        assertEquals(165, report.totalStars)
        assertEquals(7.0 / 12.0, report.attackRate, 1e-12)
        assertEquals(2.0 / 7.0, report.threeStarRate, 1e-12)
        assertEquals(70.0, report.averageDestruction, 1e-12)
        assertEquals(35, report.memberCount)
        assertEquals(35, report.members.size)
    }

    @Test
    fun `从联赛统计映射时类型标签为联赛`() {
        val report = MonthlyReportMapper.from(fixtureStats(9, WarType.LEAGUE), "2026年9月")

        assertEquals("联赛", report.typeLabel)
        assertEquals(2, report.eventCount)
        assertEquals(80, report.totalStars)
        assertEquals(0.8, report.attackRate, 1e-12)
        assertEquals(0.5, report.threeStarRate, 1e-12)
        assertEquals(70.0, report.averageDestruction, 1e-12)
        assertEquals(35, report.memberCount)
    }

    @Test
    fun `成员顺序与统计页 MemberDataView 一致`() {
        val stats = fixtureStats(9, WarType.WAR)
        val report = MonthlyReportMapper.from(stats, "2026年9月")

        assertEquals(
            stats.memberData.members.map { it.displayName },
            report.members.map { it.name },
        )
        assertEquals("成员01", report.members.first().name)
        assertEquals("成员35", report.members.last().name)
    }

    @Test
    fun `成员逐字段映射与统计页一致`() {
        val stats = fixtureStats(9, WarType.WAR)
        val report = MonthlyReportMapper.from(stats, "2026年9月")
        val byName = report.members.associateBy { it.name }

        val member1 = byName.getValue("成员01")
        assertEquals(Role.LEADER, member1.role)
        assertEquals(3, member1.participated)
        assertEquals(3, member1.attacked)
        assertEquals(0, member1.missed)
        assertEquals(9, member1.totalStars)
        assertEquals(3.0, member1.avgStars, 1e-12)
        assertEquals(3, member1.threeStarCount)
        assertEquals(1.0, member1.threeStarRate, 1e-12)
        assertEquals(100.0, member1.averageDestruction, 1e-12)
        assertEquals(1.0, member1.participationRate, 1e-12)

        val member11 = byName.getValue("成员11")
        assertEquals(3, member11.participated)
        assertEquals(6, member11.totalStars)
        assertEquals(2.0, member11.avgStars, 1e-12)
        assertEquals(60.0, member11.averageDestruction, 1e-12)

        val member21 = byName.getValue("成员21")
        assertEquals(3, member21.participated)
        assertEquals(0, member21.attacked)
        assertEquals(3, member21.missed)

        val member31 = byName.getValue("成员31")
        assertEquals(0, member31.participated)
        assertEquals(0.0, member31.participationRate, 1e-12)
    }

    @Test
    fun `成员角色为空时回退为成员`() {
        val overview = MonthlyOverviewStats(
            type = WarType.WAR,
            year = 2026,
            month = 9,
            eventCount = 0,
            totalStars = 0,
            usedAttackCount = 0,
            theoreticalSlotCount = 0,
            attackRate = 0.0,
            threeStarCount = 0,
            threeStarRate = 0.0,
            averageDestruction = 0.0,
            events = emptyList(),
        )
        val memberData = MemberDataView(
            rosterCount = 0,
            participatedCount = 1,
            notParticipatedCount = 0,
            rosterEmpty = true,
            members = listOf(
                MemberMonthlyStats(
                    memberId = 1,
                    displayName = "临时名",
                    role = null,
                    inRoster = false,
                    participated = 1,
                    attacked = 0,
                    missedCount = 1,
                    totalStars = 0,
                    avgStars = 0.0,
                    usedAttackCount = 0,
                    threeStarCount = 0,
                    threeStarRate = 0.0,
                    averageDestruction = 0.0,
                    starRate = 0.0,
                    participationRate = 1.0,
                    effectiveRate = 0.0,
                    hasParticipation = true,
                ),
            ),
        )
        val stats = MonthlyStatsData(
            type = WarType.WAR,
            year = 2026,
            month = 9,
            overview = overview,
            memberData = memberData,
            alerts = emptyList(),
            pendingIdentityCount = 0,
            globalEventCount = 1,
            monthEventCountAllTypes = 1,
        )

        val report = MonthlyReportMapper.from(stats, "2026年9月")

        assertEquals(Role.MEMBER, report.members.single().role)
    }

    @Test
    fun `映射只搬运不重算统计口径`() {
        val overview = MonthlyOverviewStats(
            type = WarType.WAR,
            year = 2026,
            month = 1,
            eventCount = 0,
            totalStars = 0,
            usedAttackCount = 0,
            theoreticalSlotCount = 0,
            attackRate = 0.0,
            threeStarCount = 0,
            threeStarRate = 0.0,
            averageDestruction = 0.0,
            events = emptyList(),
        )
        val memberData = MemberDataView(
            rosterCount = 0,
            participatedCount = 1,
            notParticipatedCount = 0,
            rosterEmpty = true,
            members = listOf(
                MemberMonthlyStats(
                    memberId = 7,
                    displayName = "某成员",
                    role = Role.ELDER,
                    inRoster = false,
                    participated = 5,
                    attacked = 4,
                    missedCount = 1,
                    totalStars = 99,
                    avgStars = 19.8,
                    usedAttackCount = 9,
                    threeStarCount = 4,
                    threeStarRate = 0.8,
                    averageDestruction = 12.34,
                    starRate = 0.5,
                    participationRate = 0.5,
                    effectiveRate = 0.8,
                    hasParticipation = true,
                ),
            ),
        )
        val stats = MonthlyStatsData(
            type = WarType.WAR,
            year = 2026,
            month = 1,
            overview = overview,
            memberData = memberData,
            alerts = emptyList(),
            pendingIdentityCount = 0,
            globalEventCount = 1,
            monthEventCountAllTypes = 1,
        )

        val report = MonthlyReportMapper.from(stats, "2026年1月")

        assertEquals(0, report.eventCount)
        assertEquals(0, report.totalStars)
        assertEquals(1, report.memberCount)
        val member = report.members.single()
        assertEquals(5, member.participated)
        assertEquals(4, member.attacked)
        assertEquals(1, member.missed)
        assertEquals(99, member.totalStars)
        assertEquals(19.8, member.avgStars, 1e-12)
        assertEquals(4, member.threeStarCount)
        assertEquals(0.8, member.threeStarRate, 1e-12)
        assertEquals(12.34, member.averageDestruction, 1e-12)
        assertEquals(0.5, member.participationRate, 1e-12)
    }

    @Test
    fun `空成员数据映射为空报告`() {
        val overview = MonthlyOverviewStats(
            type = WarType.WAR,
            year = 2026,
            month = 12,
            eventCount = 0,
            totalStars = 0,
            usedAttackCount = 0,
            theoreticalSlotCount = 0,
            attackRate = 0.0,
            threeStarCount = 0,
            threeStarRate = 0.0,
            averageDestruction = 0.0,
            events = emptyList(),
        )
        val stats = MonthlyStatsData(
            type = WarType.WAR,
            year = 2026,
            month = 12,
            overview = overview,
            memberData = MemberDataView(
                rosterCount = 0,
                participatedCount = 0,
                notParticipatedCount = 0,
                rosterEmpty = true,
                members = emptyList(),
            ),
            alerts = emptyList(),
            pendingIdentityCount = 0,
            globalEventCount = 0,
            monthEventCountAllTypes = 0,
        )

        val report = MonthlyReportMapper.from(stats, "2026年12月")

        assertEquals(0, report.memberCount)
        assertTrue(report.members.isEmpty())
    }

    @Test
    fun `月份标签为空时拒绝映射`() {
        assertThrows(IllegalArgumentException::class.java) {
            MonthlyReportMapper.from(fixtureStats(9, WarType.WAR), " ")
        }
    }

    @Test
    fun `映射后格式化输出与统计页数字一致`() {
        val report = MonthlyReportMapper.from(fixtureStats(9, WarType.WAR), "2026年9月")

        val csv = MonthlyReportFormatter.format(report)

        assertTrue(csv.startsWith("2026年9月 部落战月度报告\n"))
        assertTrue(csv.contains("\n场次,3\n"))
        assertTrue(csv.contains("\n总星数,165\n"))
        assertTrue(csv.contains("\n进攻率,58.3%\n"))
        assertTrue(csv.contains("\n三星率,28.6%\n"))
        assertTrue(csv.contains("\n场均摧毁率,70.0%\n"))
        assertTrue(csv.contains("\n成员数,35\n"))
        assertTrue(csv.contains("\n成员01,首领,3,3,0,9,3.00,3,100.0%,100.0%,100.0%\n"))
    }
}
