package com.cocwar.next.feature.season

import app.cash.turbine.test
import com.cocwar.next.domain.model.WarType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * 联赛赛季 ViewModel 单测（PRD FR-5.1 ~ FR-5.4 / 6.6）。
 *
 * 注入真实的 [com.cocwar.next.domain.usecase.stats.ObserveSeasonStatsUseCase] + fake repositories，
 * 测的是「domain 输出 → UI 状态」的映射，以及空态/失败/重试的具体行为；
 * 期望值来自 PRD 6.6 手算（fixture 见 SeasonTestFixtures）。
 */
@OptIn(ExperimentalCoroutinesApi::class)
class SeasonViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `loads Loading then Content for the selected month`() = runTest(dispatcher) {
        val environment = SeasonTestEnvironment()

        environment.viewModel.state.test {
            assertEquals(SeasonUiState.Loading, awaitItem())
            environment.viewModel.load(SEASON_YEAR, SEASON_MONTH)
            val content = awaitItem() as SeasonUiState.Content
            assertEquals(SEASON_YEAR, content.data.year)
            assertEquals(SEASON_MONTH, content.data.month)
            assertEquals(4, content.data.hero.recordedRounds)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `requests league details for the selected year and month`() = runTest(dispatcher) {
        val environment = SeasonTestEnvironment()
        environment.viewModel.loadContent()

        assertEquals(
            listOf(Triple(WarType.LEAGUE, SEASON_YEAR, SEASON_MONTH)),
            environment.warEventRepository.observedRequests,
        )
    }

    @Test
    fun `hero maps star completion full rate and recorded rounds`() = runTest(dispatcher) {
        val content = SeasonTestEnvironment().viewModel.loadContent()
        val hero = content.data.hero

        assertEquals(4, hero.recordedRounds)
        assertEquals(17, hero.totalStars)
        assertEquals(24, hero.maxStarsSum)
        assertEquals(17.0 / 24.0, hero.starCompletion, 1e-9)
        assertEquals(1, hero.fullRoundCount)
        // 满场率分母是已录场次（4），不是固定 7：1/4 而不是 1/7。
        assertEquals(0.25, hero.fullRoundRate, 1e-9)
    }

    @Test
    fun `rounds are ascending and carry per-round summaries`() = runTest(dispatcher) {
        val content = SeasonTestEnvironment().viewModel.loadContent()
        val rounds = content.data.rounds

        assertEquals(listOf(1, 2, 3, 4), rounds.map { it.round })
        assertEquals(true, rounds.zipWithNext().all { (left, right) -> left.round < right.round })

        val first = rounds.first()
        assertEquals(5, first.totalStars)
        assertEquals(6, first.maxStars)
        assertFalse(first.isFull)
        assertEquals(2, first.attackedMemberCount)
        assertEquals(2, first.memberCount)

        val second = rounds[1]
        assertEquals(1, second.attackedMemberCount)
        assertEquals(2, second.memberCount)

        assertTrue(rounds.last().isFull)
    }

    @Test
    fun `member rotation flags departed members and computes absent rounds`() = runTest(dispatcher) {
        val content = SeasonTestEnvironment().viewModel.loadContent()
        val byMemberId = content.data.members.associateBy { it.memberId }

        val alpha = byMemberId.getValue(1L)
        assertEquals("Alpha", alpha.displayName)
        assertTrue(alpha.inRoster)
        assertEquals(4, alpha.appearedRounds)
        assertEquals(4, alpha.attackedRounds)
        assertEquals(0, alpha.absentRounds)
        assertEquals(12, alpha.totalStars)
        assertEquals(4, alpha.threeStarCount)

        val beta = byMemberId.getValue(2L)
        assertTrue(beta.inRoster)
        assertEquals(2, beta.appearedRounds)
        assertEquals(2, beta.attackedRounds)
        assertEquals(2, beta.absentRounds)
        assertEquals(5, beta.totalStars)

        val gamma = byMemberId.getValue(3L)
        assertFalse("Gamma 不在花名册，应标记为已离队", gamma.inRoster)
        assertEquals(2, gamma.appearedRounds)
        assertEquals(0, gamma.attackedRounds)
        assertEquals(2, gamma.absentRounds)
        assertEquals(0, gamma.totalStars)
    }

    @Test
    fun `members are ordered by total stars then attacked rounds`() = runTest(dispatcher) {
        val content = SeasonTestEnvironment().viewModel.loadContent()

        assertEquals(
            listOf("Alpha", "Beta", "Gamma"),
            content.data.members.map { it.displayName },
        )
    }

    @Test
    fun `empty month produces Empty instead of an error state`() = runTest(dispatcher) {
        val environment = SeasonTestEnvironment(details = emptyList())

        environment.viewModel.state.test {
            assertEquals(SeasonUiState.Loading, awaitItem())
            environment.viewModel.load(SEASON_YEAR, SEASON_MONTH)
            assertEquals(SeasonUiState.Empty, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `failure produces Failure and retry recovers`() = runTest(dispatcher) {
        val environment = SeasonTestEnvironment()
        environment.warEventRepository.failNextSubscription = true

        environment.viewModel.state.test {
            assertEquals(SeasonUiState.Loading, awaitItem())
            environment.viewModel.load(SEASON_YEAR, SEASON_MONTH)
            assertEquals(SeasonUiState.Failure, awaitItem())

            environment.viewModel.retry()
            // 重试重新订阅：先回到 Loading，再拿到 Content。
            assertEquals(SeasonUiState.Loading, awaitItem())
            val content = awaitItem() as SeasonUiState.Content
            assertEquals(4, content.data.hero.recordedRounds)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `invalid month produces Failure without requesting data`() = runTest(dispatcher) {
        val environment = SeasonTestEnvironment()

        environment.viewModel.state.test {
            assertEquals(SeasonUiState.Loading, awaitItem())
            environment.viewModel.load(SEASON_YEAR, 13)
            assertEquals(SeasonUiState.Failure, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
        assertTrue(environment.warEventRepository.observedRequests.isEmpty())
    }

    @Test
    fun `live detail updates replace the rendered season data`() = runTest(dispatcher) {
        val environment = SeasonTestEnvironment()

        environment.viewModel.state.test {
            assertEquals(SeasonUiState.Loading, awaitItem())
            environment.viewModel.load(SEASON_YEAR, SEASON_MONTH)
            awaitItem() as SeasonUiState.Content

            environment.warEventRepository.detailsFlow.value = emptyList()
            assertEquals(SeasonUiState.Empty, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    private suspend fun SeasonViewModel.loadContent(): SeasonUiState.Content {
        load(SEASON_YEAR, SEASON_MONTH)
        return state.first { it is SeasonUiState.Content } as SeasonUiState.Content
    }
}
