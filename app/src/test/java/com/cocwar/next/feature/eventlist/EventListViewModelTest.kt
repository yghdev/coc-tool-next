package com.cocwar.next.feature.eventlist

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.cocwar.next.domain.model.WarType
import com.cocwar.next.domain.repository.WarEventRepository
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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * 战报列表 ViewModel 测试（PRD FR-2.1 / FR-2.2 / FR-2.3）。
 *
 * 用 fake [WarEventRepository] 控制库内数据、用**临时文件 Preferences DataStore** 验证筛选持久化，
 * 不渲染 Compose、不 mock DataStore —— 测的是真实的读写路径。
 * 时钟固定为 2026-11-04 12:00（东八区），使「默认当前月」可复现。
 *
 * 跑在 Robolectric sdk=35 上：DataStore 按 `SDK_INT >= 26` 才用 NIO 原子移动，
 * 纯 JVM 单测里 SDK_INT=0 会走 legacy `renameTo`，既不是真机路径，Windows 上还会失败。
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class EventListViewModelTest {

    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private val mainDispatcher = StandardTestDispatcher()
    private lateinit var dataStoreScope: CoroutineScope
    private lateinit var dataStore: DataStore<Preferences>

    @Before
    fun setUp() {
        Dispatchers.setMain(mainDispatcher)
        dataStoreScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        val file = File(temporaryFolder.newFolder("datastore"), "eventlist.preferences_pb")
        dataStore = PreferenceDataStoreFactory.create(
            scope = dataStoreScope,
            produceFile = { file },
        )
    }

    @After
    fun tearDown() {
        dataStoreScope.cancel()
        Dispatchers.resetMain()
    }

    @Test
    fun `defaults to war and the current east eight month`() = runTest(mainDispatcher) {
        val viewModel = createViewModel()

        // 首帧（未订阅上游）就是默认筛选：部落战 + 当前东八区自然月（PRD 6.10）。
        assertTrue(viewModel.state.value.isLoading)
        assertEquals(EventListFilter(WarType.WAR, 2026, 11), viewModel.state.value.filter)

        val loaded = viewModel.awaitState { !it.isLoading }
        assertEquals(EventListFilter(WarType.WAR, 2026, 11), loaded.filter)
        // 空库是中性空态，不是错误态，也不存在「加载失败」分支。
        assertEquals(EventListEmptyState.NoEventsAnywhere, loaded.emptyState)
    }

    @Test
    fun `type and month selection is persisted with the list_filter keys and restored on restart`() =
        runTest(mainDispatcher) {
            val first = createViewModel()
            first.awaitState { !it.isLoading }

            first.selectType(WarType.LEAGUE)
            first.selectMonth(2026, 3)
            val updated = first.awaitState { state ->
                state.filter == EventListFilter(WarType.LEAGUE, 2026, 3) && !state.isLoading
            }
            assertEquals(WarType.LEAGUE, updated.filter.type)

            // 键名属于持久化契约：改名会让已有偏好失效。等到真实写盘完成再断言。
            val preferences = dataStore.data.first { prefs ->
                prefs[stringPreferencesKey("list_filter_type")] == "league" &&
                    prefs[intPreferencesKey("list_filter_year")] == 2026 &&
                    prefs[intPreferencesKey("list_filter_month")] == 3
            }
            assertEquals("league", preferences[stringPreferencesKey("list_filter_type")])
            assertEquals(2026, preferences[intPreferencesKey("list_filter_year")])
            assertEquals(3, preferences[intPreferencesKey("list_filter_month")])

            // 「重启」= 用同一份 DataStore 新建 ViewModel：筛选原样恢复。
            val restarted = createViewModel()
            val restored = restarted.awaitState { !it.isLoading }
            assertEquals(EventListFilter(WarType.LEAGUE, 2026, 3), restored.filter)
        }

    @Test
    fun `empty database shows the no events anywhere state instead of an error`() = runTest(mainDispatcher) {
        val viewModel = createViewModel(FakeWarEventRepository())

        val state = viewModel.awaitState { !it.isLoading }
        assertEquals(EventListEmptyState.NoEventsAnywhere, state.emptyState)
        assertTrue(state.items.isEmpty())
        assertTrue(state.leagueGroup == null)
        assertTrue(state.userMessage == null)
    }

    @Test
    fun `selected empty month shows the month empty state and never falls back`() = runTest(mainDispatcher) {
        // 库里有 10 月的战报，但默认筛选是 11 月：必须停在 11 月空态，不回落。
        val repository = FakeWarEventRepository(
            events = listOf(warEvent(id = "oct", createdAt = utc8Millis(2026, 10, 8))),
        )
        val viewModel = createViewModel(repository)

        val state = viewModel.awaitState { !it.isLoading }
        assertEquals(EventListEmptyState.NoEventsInMonth(2026, 11), state.emptyState)
        assertEquals(EventListFilter(WarType.WAR, 2026, 11), state.filter)
    }

    @Test
    fun `month with the other type only shows the type empty state`() = runTest(mainDispatcher) {
        // 11 月只有联赛场次，默认筛选是部落战：空态第三种，且筛选月份不被改写。
        val repository = FakeWarEventRepository(
            events = listOf(leagueEvent(round = 1, createdAt = utc8Millis(2026, 11, 6))),
        )
        val viewModel = createViewModel(repository)

        val state = viewModel.awaitState { !it.isLoading }
        assertEquals(EventListEmptyState.NoEventsOfType(WarType.WAR), state.emptyState)
        assertEquals(EventListFilter(WarType.WAR, 2026, 11), state.filter)
    }

    @Test
    fun `switching to a month queries that month with the UTC plus eight window`() = runTest(mainDispatcher) {
        // 东八区 3 月 1 日 00:00 属于 3 月；东八区 2 月 28 日 23:59 属于 2 月（PRD 6.10）。
        val marchEvent = warEvent(id = "march", createdAt = utc8Millis(2026, 3, 1, hour = 0))
        val februaryEvent = warEvent(id = "feb", createdAt = utc8Millis(2026, 2, 28, hour = 23, minute = 59))
        val repository = FakeWarEventRepository(events = listOf(marchEvent, februaryEvent))
        val viewModel = createViewModel(repository)
        viewModel.awaitState { !it.isLoading }

        viewModel.selectMonth(2026, 3)

        val state = viewModel.awaitState { current ->
            !current.isLoading && current.filter.month == 3 && current.items.isNotEmpty()
        }
        assertEquals(listOf("march"), state.items.map { it.event.id })
        assertTrue(
            "查询参数必须按选中的东八区年月下推",
            repository.typeMonthQueries.contains(Triple(WarType.WAR, 2026, 3)),
        )
    }

    @Test
    fun `delete takes a snapshot before deleting and undo restores it`() = runTest(mainDispatcher) {
        val event = warEvent(id = "event-1", createdAt = utc8Millis(2026, 11, 2))
        val repository = FakeWarEventRepository(events = listOf(event))
        repository.details[event.id] = detailOf(event, memberCount = 2)
        val viewModel = createViewModel(repository)

        val loaded = viewModel.awaitState { !it.isLoading && it.items.isNotEmpty() }
        assertEquals(2, loaded.items.single().memberCount)

        viewModel.requestDelete(loaded.items.single())
        val pending = viewModel.awaitState { it.pendingDelete != null }
        assertEquals(event.id, pending.pendingDelete?.event?.id)

        val callsBeforeDelete = repository.calls.size
        viewModel.confirmDelete()

        val deleted = viewModel.awaitState { state ->
            state.userMessage is EventListUserMessage.Deleted && state.items.isEmpty()
        }
        assertTrue(deleted.items.isEmpty())
        val message = deleted.userMessage as EventListUserMessage.Deleted
        assertEquals("第 1 场", message.eventName)

        val deleteCalls = repository.calls.drop(callsBeforeDelete)
        val snapshotIndex = deleteCalls.indexOf("getEventDetail:${event.id}")
        val deleteIndex = deleteCalls.indexOf("deleteEvent:${event.id}")
        assertTrue("必须先取快照再删除：$deleteCalls", snapshotIndex in 0 until deleteIndex)

        viewModel.undoDelete()
        val restored = viewModel.awaitState { state ->
            state.userMessage == null && state.items.any { it.event.id == event.id }
        }
        assertNull(restored.userMessage)
        assertEquals(1, repository.restored.size)
        assertEquals(2, repository.restored.single().members.size)
        assertEquals(event.id, repository.restored.single().event.id)
    }

    @Test
    fun `restore failure keeps the snackbar informed instead of crashing`() = runTest(mainDispatcher) {
        val event = warEvent(id = "event-1", createdAt = utc8Millis(2026, 11, 2))
        val repository = FakeWarEventRepository(events = listOf(event))
        repository.details[event.id] = detailOf(event, memberCount = 2)
        repository.restoreError = IllegalStateException("restore boom")
        val viewModel = createViewModel(repository)

        val loaded = viewModel.awaitState { !it.isLoading && it.items.isNotEmpty() }
        viewModel.requestDelete(loaded.items.single())
        viewModel.confirmDelete()
        viewModel.awaitState { it.userMessage is EventListUserMessage.Deleted }

        viewModel.undoDelete()

        val state = viewModel.awaitState { it.userMessage == EventListUserMessage.RestoreFailed }
        assertEquals(EventListUserMessage.RestoreFailed, state.userMessage)
        assertTrue(repository.restored.isEmpty())
    }

    @Test
    fun `delete failure when the snapshot cannot be read leaves the event untouched`() = runTest(mainDispatcher) {
        val event = warEvent(id = "event-1", createdAt = utc8Millis(2026, 11, 2))
        // 详情读不到（例如库内数据异常）时不能盲删：先提示失败，不调用 deleteEvent。
        val repository = FakeWarEventRepository(events = listOf(event))
        val viewModel = createViewModel(repository)

        val loaded = viewModel.awaitState { !it.isLoading && it.items.isNotEmpty() }
        viewModel.requestDelete(loaded.items.single())
        viewModel.confirmDelete()

        val state = viewModel.awaitState { it.userMessage == EventListUserMessage.DeleteFailed }
        assertEquals(EventListUserMessage.DeleteFailed, state.userMessage)
        assertTrue(repository.calls.none { it.startsWith("deleteEvent:") })
    }

    @Test
    fun `league group reports recorded rounds from one to seven`() = runTest(mainDispatcher) {

        val repository = FakeWarEventRepository()
        val viewModel = createViewModel(repository)
        viewModel.awaitState { !it.isLoading }

        viewModel.selectType(WarType.LEAGUE)
        viewModel.awaitState { it.filter.type == WarType.LEAGUE && !it.isLoading }

        for (rounds in 1..7) {
            repository.events.value = (1..rounds).map { round ->
                leagueEvent(round = round, createdAt = utc8Millis(2026, 11, round))
            }
            val state = viewModel.awaitState { it.leagueGroup?.recordedCount == rounds }
            assertEquals(rounds, state.items.size)
            assertEquals(EventListLeagueGroup(2026, 11, rounds), state.leagueGroup)
            assertNull(state.emptyState)
        }
    }

    @Test
    fun `undo is no longer available after five seconds`() = runTest(mainDispatcher) {
        val event = warEvent(id = "event-1", createdAt = utc8Millis(2026, 11, 2))
        val repository = FakeWarEventRepository(events = listOf(event))
        repository.details[event.id] = detailOf(event, memberCount = 1)
        val viewModel = createViewModel(repository)

        val loaded = viewModel.awaitState { !it.isLoading && it.items.isNotEmpty() }
        viewModel.requestDelete(loaded.items.single())
        viewModel.confirmDelete()
        viewModel.awaitState { it.userMessage is EventListUserMessage.Deleted }

        // 自定义 5 秒计时（PRD FR-2.3），不依赖 Snackbar 默认时长。
        mainDispatcher.scheduler.advanceTimeBy(EventListViewModel.UNDO_WINDOW_MILLIS + 1)
        mainDispatcher.scheduler.runCurrent()
        viewModel.awaitState { it.userMessage == null }

        viewModel.undoDelete()
        mainDispatcher.scheduler.runCurrent()

        assertTrue("5 秒后撤销必须失效，不得再还原任何数据", repository.restored.isEmpty())
        assertTrue(repository.calls.none { it.startsWith("restoreEvent:") })
    }

    private fun createViewModel(
        repository: FakeWarEventRepository = FakeWarEventRepository(),
    ): EventListViewModel = EventListViewModel(
        warEventRepository = repository,
        dataStore = dataStore,
        nowMillis = { FIXED_NOW_MILLIS },
    )

    /** 等到满足条件的状态；时钟与调度器都是测试控制的。 */
    private suspend fun EventListViewModel.awaitState(
        predicate: (EventListUiState) -> Boolean,
    ): EventListUiState = state.first(predicate)
}
