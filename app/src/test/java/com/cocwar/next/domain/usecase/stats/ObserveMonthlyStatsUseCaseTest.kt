package com.cocwar.next.domain.usecase.stats

import com.cocwar.next.domain.model.WarType
import com.cocwar.next.domain.rule.stats.fixtures.StatsFixture20
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 月度统计 use case：只验证「五路数据组装 + 空态层级 + pending 事件 id」，
 * 各视图口径在 Calculator 测试里逐项覆盖（use case 不复制业务规则）。
 */
class ObserveMonthlyStatsUseCaseTest {

    private fun fixtureWarRepository(): FakeStatsWarEventRepository =
        FakeStatsWarEventRepository(
            allEvents = StatsFixture20.allEvents,
            detailsByTypeAndMonth = buildMap {
                StatsFixture20.MONTHS.forEach { month ->
                    put(WarType.WAR to month, StatsFixture20.warDetails(month))
                    put(WarType.LEAGUE to month, StatsFixture20.leagueDetails(month))
                }
            },
        )

    private fun fixtureUseCase(
        warRepository: FakeStatsWarEventRepository = fixtureWarRepository(),
    ): ObserveMonthlyStatsUseCase = ObserveMonthlyStatsUseCase(
        warEventRepository = warRepository,
        memberRepository = FakeStatsMemberRepository(StatsFixture20.members),
        rosterRepository = FakeStatsRosterRepository(StatsFixture20.roster),
        defaultDispatcher = Dispatchers.Default,
    )

    @Test
    fun `月度数据包组装五路数据`() = runTest {
        val data = fixtureUseCase()(WarType.WAR, 2026, 9).first()

        assertEquals(WarType.WAR, data.type)
        assertEquals(2026, data.year)
        assertEquals(9, data.month)

        // overview（总览视图）
        assertEquals(3, data.overview.eventCount)
        assertEquals(165, data.overview.totalStars)

        // memberData（成员数据视图）
        assertEquals(35, data.memberData.rosterCount)
        assertEquals(30, data.memberData.participatedCount)
        assertEquals(5, data.memberData.notParticipatedCount)

        // alerts（预警视图）
        assertEquals(5, data.alerts.size)

        // pending + 空态层级
        assertEquals(1, data.pendingIdentityCount)
        assertEquals(listOf("war-2026-09-02"), data.pendingEventIds)
        assertEquals(20, data.globalEventCount)
        assertEquals(5, data.monthEventCountAllTypes)
    }

    @Test
    fun `空月份保留选中月份并给出零值总览`() = runTest {
        val data = fixtureUseCase()(WarType.WAR, 2026, 12).first()

        // FR-4.1/6.10：选 12 月就是 12 月，不回落到有数据的月份。
        assertEquals(2026, data.year)
        assertEquals(12, data.month)
        assertEquals(0, data.overview.eventCount)
        assertEquals(2026, data.overview.year)
        assertEquals(12, data.overview.month)

        // 全库有 20 场、但 12 月整月无数据（FR-4.5 的空态层级）。
        assertEquals(20, data.globalEventCount)
        assertEquals(0, data.monthEventCountAllTypes)

        // 在册成员仍补零行（花名册非空时零参战沉底）。
        assertEquals(35, data.memberData.members.size)
        assertTrue(data.memberData.members.all { it.participated == 0 })
        assertTrue(data.alerts.isEmpty())
        assertEquals(0, data.pendingIdentityCount)
        assertTrue(data.pendingEventIds.isEmpty())
    }

    @Test
    fun `联赛pending事件id按事件顺序且去重`() = runTest {
        val data = fixtureUseCase()(WarType.LEAGUE, 2026, 9).first()

        assertEquals(2, data.pendingIdentityCount)
        assertEquals(listOf("league-2026-09-02"), data.pendingEventIds)
        assertEquals(2, data.overview.eventCount)
        assertEquals(80, data.overview.totalStars)
    }

    @Test
    fun `详情流更新后重新发射`() = runTest {
        val warRepository = fixtureWarRepository()
        val useCase = fixtureUseCase(warRepository)

        assertEquals(3, useCase(WarType.WAR, 2026, 9).first().overview.eventCount)

        warRepository.setDetails(WarType.WAR, 9, emptyList())

        val updated = useCase(WarType.WAR, 2026, 9).first()
        assertEquals(0, updated.overview.eventCount)
        assertEquals(35, updated.memberData.members.size)
        assertEquals(20, updated.globalEventCount)
    }

    @Test
    fun `月份非法时拒绝创建数据流`() {
        assertThrows(IllegalArgumentException::class.java) {
            fixtureUseCase()(WarType.WAR, 2026, 13)
        }
    }
}
