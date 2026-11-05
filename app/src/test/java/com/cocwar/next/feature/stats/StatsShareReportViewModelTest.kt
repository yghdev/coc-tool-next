package com.cocwar.next.feature.stats

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import com.cocwar.next.domain.export.MonthlyReportFormatter
import com.cocwar.next.domain.model.WarType
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * 统计页月度报告 ViewModel 测试（PRD FR-8.5）。
 *
 * 报告由 `MonthlyReportMapper` + `MonthlyReportFormatter` 生成，ViewModel 只产出文本、
 * 不碰 Intent；期望值核对报告标题与成员表头（格式细节由 domain 测试覆盖）。
 */
@OptIn(ExperimentalCoroutinesApi::class)
class StatsShareReportViewModelTest {

    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private val mainDispatcher = StandardTestDispatcher()
    private lateinit var dataStoreScope: CoroutineScope
    private lateinit var dataStore: DataStore<Preferences>
    private lateinit var warEventRepository: FakeStatsWarEventRepository
    private lateinit var memberRepository: FakeStatsMemberRepository
    private lateinit var rosterRepository: FakeStatsRosterRepository

    @Before
    fun setUp() {
        Dispatchers.setMain(mainDispatcher)
        dataStoreScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        val file = File(temporaryFolder.newFolder("stats-share-datastore"), "stats.preferences_pb")
        dataStore = PreferenceDataStoreFactory.create(scope = dataStoreScope, produceFile = { file })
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
    fun `shareable report is null before monthly data is loaded`() = runTest(mainDispatcher) {
        val viewModel = createViewModel()

        assertNull(viewModel.shareableReport.value)
    }

    @Test
    fun `shareable report contains month title and member header`() = runTest(mainDispatcher) {
        seedNovemberData()
        val viewModel = createViewModel()
        viewModel.state.first { it is StatsUiState.Content }

        val report = viewModel.shareableReport.first { it != null }!!

        assertTrue(report.contains("2026年11月 部落战月度报告"))
        assertTrue(report.contains(MonthlyReportFormatter.MEMBER_HEADER))
        assertTrue(report.contains("余味"))
    }

    @Test
    fun `report becomes null when the selected month has no more data`() = runTest(mainDispatcher) {
        seedNovemberData()
        val viewModel = createViewModel()
        viewModel.state.first { it is StatsUiState.Content }
        assertNotNull(viewModel.shareableReport.first { it != null })

        // 数据被清空/删除后：同一筛选下报告应变为 null（分享按钮随之为禁用）。
        warEventRepository.globalCount.value = 0
        warEventRepository.monthEvents.value = emptyList()
        warEventRepository.details.value = emptyList()

        viewModel.state.first { it is StatsUiState.Content && it.data.globalEventCount == 0 }
        val report = viewModel.shareableReport.first { it == null }
        assertNull(report)
    }

    @Test
    fun `league report uses league month title`() = runTest(mainDispatcher) {
        val event = statsWarEvent(
            id = "league-1",
            createdAt = utc8Millis(2026, 11, 6),
            type = WarType.LEAGUE,
            round = 1,
        )
        warEventRepository.globalCount.value = 1
        warEventRepository.monthEvents.value = listOf(event)
        warEventRepository.details.value = listOf(
            statsDetail(event, listOf(statsWarMember(event.id, 1, rank = 1, totalStars = 3))),
        )
        val viewModel = createViewModel()
        viewModel.state.first { it is StatsUiState.Content }
        viewModel.selectType(WarType.LEAGUE)
        viewModel.state.first {
            it is StatsUiState.Content && it.filter.type == WarType.LEAGUE
        }

        val report = viewModel.shareableReport.first { it != null }!!

        assertTrue(report.contains("2026年11月 联赛月度报告"))
    }

    private fun seedNovemberData() {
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
                        rank = 1,
                        totalStars = 3,
                        attacks = listOf(statsAttack(member.id, 1, 100, opponentRank = 1)),
                    ),
                ),
            ),
        )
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
}
