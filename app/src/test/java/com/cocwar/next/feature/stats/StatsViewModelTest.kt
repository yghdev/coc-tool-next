package com.cocwar.next.feature.stats

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.cocwar.next.domain.model.LinkStatus
import com.cocwar.next.domain.model.WarType
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * 统计页 ViewModel 测试（PRD FR-4.1 ~ FR-4.6）。
 *
 * 组合方式：真实 [com.cocwar.next.domain.usecase.stats.ObserveMonthlyStatsUseCase] +
 * 可控 fake Repository + 临时文件 Preferences DataStore。
 * 期望值来自 PRD 口径（空态矩阵、类型切换重置视图、月份不回落）与固定 fixture。
 */
@OptIn(ExperimentalCoroutinesApi::class)
class StatsViewModelTest {

    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private val mainDispatcher = UnconfinedTestDispatcher()
    private lateinit var dataStoreScope: CoroutineScope
    private lateinit var dataStore: DataStore<Preferences>
    private lateinit var warEventRepository: FakeStatsWarEventRepository
    private lateinit var memberRepository: FakeStatsMemberRepository
    private lateinit var rosterRepository: FakeStatsRosterRepository

    @Before
    fun setUp() {
        Dispatchers.setMain(mainDispatcher)
        dataStoreScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        val file = File(temporaryFolder.newFolder("stats-datastore"), "stats.preferences_pb")
        dataStore = PreferenceDataStoreFactory.create(
            scope = dataStoreScope,
            produceFile = { file },
        )
        warEventRepository = FakeStatsWarEventRepository()
        memberRepository = FakeStatsMemberRepository()
        rosterRepository = FakeStatsRosterRepository()
    }

    @After
    fun tearDown() {
        dataStoreScope.cancel()
        Dispatchers.resetMain()
    }

    @Test
    fun `defaults to war and the current east eight month`() = runTest(mainDispatcher) {
        val viewModel = createViewModel()

        // 首帧：部落战 + 当前东八区自然月（2026-11），尚未订阅 use case。
        assertEquals(
            StatsUiState.Loading(StatsFilter(WarType.WAR, 2026, 11)),
            viewModel.state.value,
        )

        val content = viewModel.awaitState { it is StatsUiState.Content } as StatsUiState.Content
        assertEquals(StatsFilter(WarType.WAR, 2026, 11), content.filter)
    }

    @Test
    fun `type and month selection is persisted with the stats filter keys and restored on restart`() =
        runTest(mainDispatcher) {
            val first = createViewModel()
            first.awaitState { it is StatsUiState.Content }

            first.selectType(WarType.LEAGUE)
            first.selectMonth(2026, 3)
            first.awaitState { state ->
                state is StatsUiState.Content &&
                    state.filter == StatsFilter(WarType.LEAGUE, 2026, 3)
            }

            // 键名是持久化契约：与列表页 list_filter_* 隔离（PRD FR-4.1）。
            val preferences = dataStore.data.first { prefs ->
                prefs[stringPreferencesKey("stats_filter_type")] == "league" &&
                    prefs[intPreferencesKey("stats_filter_year")] == 2026 &&
                    prefs[intPreferencesKey("stats_filter_month")] == 3
            }
            assertEquals("league", preferences[stringPreferencesKey("stats_filter_type")])
            assertEquals(2026, preferences[intPreferencesKey("stats_filter_year")])
            assertEquals(3, preferences[intPreferencesKey("stats_filter_month")])

            val restarted = createViewModel()
            val restored = restarted.awaitState { it is StatsUiState.Content } as StatsUiState.Content
            assertEquals(StatsFilter(WarType.LEAGUE, 2026, 3), restored.filter)
        }

    @Test
    fun `switching type resets the tab to overview`() = runTest(mainDispatcher) {
        warEventRepository.globalCount.value = 1
        val viewModel = createViewModel()
        viewModel.awaitState { it is StatsUiState.Content }

        viewModel.selectTab(StatsTab.ALERTS)
        viewModel.awaitState { state ->
            state is StatsUiState.Content && state.selectedTab == StatsTab.ALERTS
        }

        viewModel.selectType(WarType.LEAGUE)

        val switched = viewModel.awaitState { state ->
            state is StatsUiState.Content &&
                state.filter.type == WarType.LEAGUE &&
                state.selectedTab == StatsTab.OVERVIEW
        }
        assertEquals(StatsTab.OVERVIEW, (switched as StatsUiState.Content).selectedTab)
    }

    @Test
    fun `selected empty month is kept and never falls back to a month with data`() = runTest(mainDispatcher) {
        warEventRepository.globalCount.value = 4
        val viewModel = createViewModel()
        viewModel.awaitState { it is StatsUiState.Content }

        viewModel.selectMonth(2026, 3)

        // 必须等到「新筛选」的 Content，否则会拿到切换前的旧 Content（StateFlow 会先发当前值）。
        val state = viewModel.awaitState { state ->
            state is StatsUiState.Content && state.filter == StatsFilter(WarType.WAR, 2026, 3)
        } as StatsUiState.Content
        assertEquals(StatsFilter(WarType.WAR, 2026, 3), state.filter)
        assertEquals(StatsEmptyState.MonthEmpty(2026, 3), state.emptyState)
    }

    @Test
    fun `empty library shows global empty state`() = runTest(mainDispatcher) {
        warEventRepository.globalCount.value = 0
        val state = createViewModel().awaitState { it is StatsUiState.Content } as StatsUiState.Content

        assertEquals(StatsEmptyState.GlobalEmpty, state.emptyState)
    }

    @Test
    fun `month without any event shows month empty state`() = runTest(mainDispatcher) {
        warEventRepository.globalCount.value = 3
        warEventRepository.monthEvents.value = emptyList()
        val state = createViewModel().awaitState { it is StatsUiState.Content } as StatsUiState.Content

        assertEquals(StatsEmptyState.MonthEmpty(2026, 11), state.emptyState)
    }

    @Test
    fun `month with only the other type shows type empty state`() = runTest(mainDispatcher) {
        warEventRepository.globalCount.value = 3
        warEventRepository.monthEvents.value = listOf(
            statsWarEvent(id = "league-1", createdAt = utc8Millis(2026, 11, 2), type = WarType.LEAGUE, round = 1),
        )
        val state = createViewModel().awaitState { it is StatsUiState.Content } as StatsUiState.Content

        assertEquals(StatsEmptyState.TypeEmpty(WarType.WAR), state.emptyState)
    }

    @Test
    fun `members tab shows members empty state when the month has events but no members`() =
        runTest(mainDispatcher) {
            val event = statsWarEvent(id = "war-1", createdAt = utc8Millis(2026, 11, 2))
            warEventRepository.globalCount.value = 1
            warEventRepository.monthEvents.value = listOf(event)
            warEventRepository.details.value = listOf(statsDetail(event, members = emptyList()))
            val viewModel = createViewModel()
            viewModel.awaitState { it is StatsUiState.Content }

            viewModel.selectTab(StatsTab.MEMBERS)

            val state = viewModel.awaitState { state ->
                state is StatsUiState.Content && state.selectedTab == StatsTab.MEMBERS
            } as StatsUiState.Content
            assertEquals(StatsEmptyState.MembersEmpty, state.emptyState)
        }

    @Test
    fun `alerts tab shows neutral completion state when nobody missed an attack`() = runTest(mainDispatcher) {
        val member = statsMember(id = 1, name = "阿蛮")
        val event = statsWarEvent(id = "war-1", createdAt = utc8Millis(2026, 11, 2))
        warEventRepository.globalCount.value = 1
        warEventRepository.monthEvents.value = listOf(event)
        memberRepository.members.value = listOf(member)
        rosterRepository.roster.value = listOf(statsRosterMember(member))
        warEventRepository.details.value = listOf(
            statsDetail(
                event,
                listOf(
                    statsWarMember(
                        eventId = event.id,
                        memberId = member.id,
                        rank = 1,
                        totalStars = 3,
                        attacks = listOf(statsAttack(member.id, 1, 100, opponentRank = 1)),
                    ),
                ),
            ),
        )
        val viewModel = createViewModel()
        viewModel.awaitState { it is StatsUiState.Content }

        viewModel.selectTab(StatsTab.ALERTS)

        val state = viewModel.awaitState { state ->
            state is StatsUiState.Content && state.selectedTab == StatsTab.ALERTS
        } as StatsUiState.Content
        assertEquals(StatsEmptyState.AlertsEmpty, state.emptyState)
        assertTrue(state.data.alerts.isEmpty())
    }

    @Test
    fun `pending identities expose count and the first pending event id`() = runTest(mainDispatcher) {
        val event = statsWarEvent(id = "war-1", createdAt = utc8Millis(2026, 11, 2))
        warEventRepository.globalCount.value = 1
        warEventRepository.monthEvents.value = listOf(event)
        warEventRepository.details.value = listOf(
            statsDetail(
                event,
                listOf(
                    statsWarMember(
                        eventId = event.id,
                        memberId = 1,
                        rank = 1,
                        totalStars = 3,
                        attacks = listOf(statsAttack(1, 1, 80, opponentRank = 2)),
                        linkStatus = LinkStatus.PENDING,
                    ),
                ),
            ),
        )
        val state = createViewModel().awaitState { it is StatsUiState.Content } as StatsUiState.Content

        assertEquals(1, state.data.pendingIdentityCount)
        assertEquals(listOf("war-1"), state.data.pendingEventIds)
        assertEquals("war-1", state.pendingEventId)
    }

    @Test
    fun `first pending event id follows createdAt ascending order`() = runTest(mainDispatcher) {
        val early = statsWarEvent(id = "war-early", createdAt = utc8Millis(2026, 11, 2))
        val late = statsWarEvent(id = "war-late", createdAt = utc8Millis(2026, 11, 5))
        warEventRepository.globalCount.value = 2
        warEventRepository.monthEvents.value = listOf(early, late)
        warEventRepository.details.value = listOf(
            statsDetail(
                early,
                listOf(
                    statsWarMember(early.id, 1, 1, 3, listOf(statsAttack(1, 1, 80)), LinkStatus.PENDING),
                ),
            ),
            statsDetail(
                late,
                listOf(
                    statsWarMember(late.id, 2, 1, 2, listOf(statsAttack(2, 1, 60)), LinkStatus.PENDING),
                ),
            ),
        )
        val state = createViewModel().awaitState { it is StatsUiState.Content } as StatsUiState.Content

        assertEquals(2, state.data.pendingIdentityCount)
        assertEquals(listOf("war-early", "war-late"), state.data.pendingEventIds)
        assertEquals("war-early", state.pendingEventId)
    }

    @Test
    fun `use case failure becomes failed state and retry recovers`() = runTest(mainDispatcher) {
        warEventRepository.failDetails = true
        val viewModel = createViewModel()

        val failed = viewModel.awaitState { it is StatsUiState.Failed } as StatsUiState.Failed
        assertEquals(StatsFilter(WarType.WAR, 2026, 11), failed.filter)

        warEventRepository.failDetails = false
        viewModel.retry()

        val recovered = viewModel.awaitState { it is StatsUiState.Content } as StatsUiState.Content
        assertEquals(StatsFilter(WarType.WAR, 2026, 11), recovered.filter)
    }

    @Test
    fun `month switch propagates the selected year and month to the use case query`() =
        runTest(mainDispatcher) {
            val viewModel = createViewModel()
            viewModel.awaitState { it is StatsUiState.Content }

            viewModel.selectMonth(2026, 3)
            viewModel.awaitState { state ->
                state is StatsUiState.Content && state.filter.month == 3
            }

            assertTrue(
                "use case 必须按选中的东八区年月查询",
                warEventRepository.detailQueries.contains(Triple(WarType.WAR, 2026, 3)),
            )
        }

    @Test
    fun `member data keeps per-event breakdown for the member dialog`() = runTest(mainDispatcher) {
        val member = statsMember(id = 7, name = "余味")
        val event = statsWarEvent(id = "war-1", createdAt = utc8Millis(2026, 11, 2))
        warEventRepository.globalCount.value = 1
        warEventRepository.monthEvents.value = listOf(event)
        memberRepository.members.value = listOf(member)
        rosterRepository.roster.value = listOf(statsRosterMember(member))
        warEventRepository.details.value = listOf(
            statsDetail(
                event,
                listOf(
                    statsWarMember(
                        eventId = event.id,
                        memberId = member.id,
                        rank = 2,
                        totalStars = 5,
                        attacks = listOf(
                            statsAttack(member.id, 1, 100, opponentRank = 2, rawStars = 3),
                            statsAttack(member.id, 2, 90, opponentRank = 1, rawStars = 2),
                        ),
                    ),
                ),
            ),
        )
        val viewModel = createViewModel()
        viewModel.awaitState { it is StatsUiState.Content }

        viewModel.selectTab(StatsTab.MEMBERS)

        val state = viewModel.awaitState { state ->
            state is StatsUiState.Content && state.selectedTab == StatsTab.MEMBERS
        } as StatsUiState.Content
        val row = state.data.memberData.members.single()
        assertEquals("余味", row.displayName)
        assertEquals(1, row.eventBreakdown.size)
        assertEquals(2, row.eventBreakdown.single().attacks.size)
        assertNull(state.emptyState)
    }

    private fun createViewModel(): StatsViewModel {
        val useCase = createStatsUseCase(
            warEventRepository = warEventRepository,
            memberRepository = memberRepository,
            rosterRepository = rosterRepository,
        )
        val filterStore = StatsFilterStore(dataStore) { STATS_FIXED_NOW }
        return StatsViewModel(observeMonthlyStats = useCase, filterStore = filterStore)
    }

    /** 等到满足条件的状态；时钟与调度器都由测试控制。 */
    private suspend fun StatsViewModel.awaitState(
        predicate: (StatsUiState) -> Boolean,
    ): StatsUiState = state.first(predicate)
}
