package com.cocwar.next.domain.usecase.stats

import com.cocwar.next.domain.model.WarType
import com.cocwar.next.domain.rule.stats.fixtures.StatsFixture20
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 赛季统计 use case：验证联赛详情流 + 成员 + 在册三路组装，
 * 口径在 [com.cocwar.next.domain.rule.stats.SeasonStatsCalculator] 测试里逐项覆盖。
 */
class ObserveSeasonStatsUseCaseTest {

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
    ): ObserveSeasonStatsUseCase = ObserveSeasonStatsUseCase(
        warEventRepository = warRepository,
        memberRepository = FakeStatsMemberRepository(StatsFixture20.members),
        rosterRepository = FakeStatsRosterRepository(StatsFixture20.roster),
    )

    @Test
    fun `赛季数据包组装十一月hero与轮换`() = runTest {
        val season = fixtureUseCase()(2026, 11).first()

        assertEquals(2026, season.year)
        assertEquals(11, season.month)
        assertEquals(3, season.hero.recordedRounds)
        assertEquals(155, season.hero.totalStars)
        assertEquals(225, season.hero.maxStarsSum)
        assertEquals(1, season.hero.fullRoundCount)
        assertEquals(1.0 / 3.0, season.hero.fullRoundRate, 1e-9)
        assertEquals(listOf(1, 2, 7), season.rounds.map { it.round })
        assertEquals(25, season.members.size)
    }

    @Test
    fun `赛季数据包组装九月轮换`() = runTest {
        val season = fixtureUseCase()(2026, 9).first()

        assertEquals(2, season.hero.recordedRounds)
        assertEquals(80, season.hero.totalStars)
        assertEquals(150, season.hero.maxStarsSum)
        assertEquals(0, season.hero.fullRoundCount)
        assertEquals(listOf(1, 2), season.rounds.map { it.round })
        val leaver = season.members.first { it.memberId == 36L }
        assertEquals("余味1", leaver.displayName)
        assertTrue(!leaver.inRoster)
    }

    @Test
    fun `空月份返回空赛季`() = runTest {
        val season = fixtureUseCase()(2026, 12).first()

        assertEquals(2026, season.year)
        assertEquals(12, season.month)
        assertEquals(0, season.hero.recordedRounds)
        assertEquals(0, season.hero.totalStars)
        assertEquals(0.0, season.hero.starCompletion, 1e-9)
        assertTrue(season.rounds.isEmpty())
        assertTrue(season.members.isEmpty())
        assertTrue(season.isEmpty)
    }

    @Test
    fun `联赛详情流更新后重新发射`() = runTest {
        val warRepository = fixtureWarRepository()
        val useCase = fixtureUseCase(warRepository)

        assertEquals(3, useCase(2026, 10).first().rounds.size)

        warRepository.setDetails(WarType.LEAGUE, 10, emptyList())

        assertTrue(useCase(2026, 10).first().isEmpty)
    }

    @Test
    fun `月份非法时拒绝创建数据流`() {
        assertThrows(IllegalArgumentException::class.java) {
            fixtureUseCase()(2026, 0)
        }
    }
}
