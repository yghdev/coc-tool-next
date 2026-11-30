package com.cocwar.next.feature.eventlist

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cocwar.next.domain.model.WarEvent
import com.cocwar.next.domain.model.WarEventDetail
import com.cocwar.next.domain.model.WarType
import com.cocwar.next.domain.repository.WarEventRepository
import com.cocwar.next.domain.rule.naming.WarNameFormatter
import com.cocwar.next.domain.rule.scope.MonthWindow
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * 战报列表 ViewModel（PRD FR-2.1 / FR-2.2 / FR-2.3）。
 *
 * 数据流：`Room Flow → WarEventRepository（domain 接口）→ combine → UI`，
 * 不碰 DAO、不造假的业务数据（PRD 9.3）。
 *
 * 筛选持久化：类型与年月分别写入 DataStore 的 `list_filter_type` / `list_filter_year` /
 * `list_filter_month`，重启保留；年月默认取**当前东八区自然月**（PRD 6.10，不读设备时区）。
 * 选中空月份时查询照常执行、结果自然为空，由三层空态呈现，**绝不回落到有数据的月份**。
 */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class EventListViewModel @Inject constructor(
    private val warEventRepository: WarEventRepository,
    private val dataStore: DataStore<Preferences>,
) : ViewModel() {

    /**
     * 当前时间来源（epoch millis）。
     *
     * 默认取系统时钟；测试用 [EventListViewModel] 的内部构造注入固定时间，
     * 以便断言「默认当前东八区年月」而不用依赖真实日期。
     */
    private var nowMillis: () -> Long = System::currentTimeMillis

    /** 测试专用构造：固定时钟后默认筛选可复现。Hilt 走主构造，不经过这里。 */
    internal constructor(
        warEventRepository: WarEventRepository,
        dataStore: DataStore<Preferences>,
        nowMillis: () -> Long,
    ) : this(warEventRepository, dataStore) {
        this.nowMillis = nowMillis
    }

    /** 一次性 UI 状态：确认弹层 / Snackbar，与库内查询结果分开，避免每次查询都重置提示。 */
    private val transient = MutableStateFlow(TransientState())

    /** 已删除、等待撤销的快照；5 秒后置空（PRD FR-2.3）。 */
    private var pendingUndo: PendingUndo? = null
    private var undoExpiryJob: Job? = null
    private var messageExpiryJob: Job? = null

    /**
     * 当前筛选的唯一写入点。
     *
     * 首次从 DataStore 读一次（重启保留）；此后以用户选择为准，避免「刚点完又被旧值覆盖」。
     * 未设置过的键回落到「部落战 + 当前东八区自然月」；月份非法（持久化数据被改坏）时同样回落，
     * 但**已选中的空月份不会被改写**——这里只处理「读不到值」的情况。
     */
    private val filterState = MutableStateFlow<EventListFilter?>(null)

    init {
        viewModelScope.launch {
            dataStore.data
                // 偏好文件损坏时回落默认筛选，不能把异常抛进 viewModelScope 让进程崩溃。
                .catch { emit(emptyPreferences()) }
                .collect { preferences ->
                    if (filterState.value == null) {
                        filterState.value = parseFilter(preferences)
                    }
                }
        }
    }

    private val filterFlow: Flow<EventListFilter> = filterState
        .filterNotNull()
        .distinctUntilChanged()

    /**
     * 库内查询合并：当前类型 + 当前月份的列表、当月全部类型（判断「当月是否有另一类型」）、
     * 全库计数（判断「全库是否为空」）。
     *
     * 每次筛选变化都重新订阅（flatMapLatest），月份窗口由 Repository 用 `MonthWindow` 计算。
     */
    private val contentFlow: Flow<EventListUiState> = filterFlow.flatMapLatest { filter ->
        combine(
            warEventRepository.observeEventsByTypeAndMonth(filter.type, filter.year, filter.month),
            warEventRepository.observeEventsInMonth(filter.year, filter.month),
            warEventRepository.observeEventCount(),
        ) { typedEvents, monthEvents, totalEventCount ->
            buildContentState(filter, typedEvents, monthEvents, totalEventCount)
        }
    }
        // Room 读失败（库损坏 / 迁移后约束不满足）必须落到错误态并允许重试，
        // 否则 stateIn 的上游终止，页面会永远停在「加载中」。
        .catch { throwable ->
            emit(
                EventListUiState(
                    filter = filterState.value ?: defaultFilter(),
                    isLoading = false,
                    errorMessage = throwable.message ?: "读取战报失败",
                ),
            )
        }

    /**
     * 页面状态：查询结果 + 一次性 UI 状态。
     *
     * `lazy` 只为让测试注入的时钟在初始值计算前生效；首帧是加载态，筛选值取默认当前月。
     */
    val state: StateFlow<EventListUiState> by lazy {
        combine(contentFlow, transient) { content, current ->
            content.copy(
                pendingDelete = current.pendingDelete,
                userMessage = current.userMessage,
            )
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = EventListUiState(filter = defaultFilter(), isLoading = true),
        )
    }

    /**
     * 错误态重试：把筛选流重新发一次，触发上游重新订阅 Room。
     *
     * 单纯「再 collect 一次」不会重建已被 catch 终止的上游，因此先写回当前筛选值。
     */
    fun retry() {
        val current = filterState.value ?: return
        filterState.value = current
    }

    /** 切换类型（部落战 / 联赛），结果持久化（PRD FR-2.2）。 */
    fun selectType(type: WarType) {
        if ((filterState.value ?: defaultFilter()).type == type) return
        updateFilter { it.copy(type = type) }
    }

    /** 选中任意年月（含空月份），结果持久化；不做任何「回落到有数据月份」的修正。 */
    fun selectMonth(year: Int, month: Int) {
        if (month !in 1..12) return
        updateFilter { it.copy(year = year, month = month) }
    }

    /** 请求删除某行：先弹确认（PRD FR-2.3），此时不动库。 */
    fun requestDelete(item: EventListItem) {
        transient.update { it.copy(pendingDelete = item) }
    }

    fun dismissDelete() {
        transient.update { it.copy(pendingDelete = null) }
    }

    /**
     * 确认删除：先取完整业务快照（撤销的还原依据），再删库，最后给出 5 秒撤销提示。
     *
     * 快照必须在删除前读取，否则参战记录与进攻已被外键级联删除（PRD FR-2.3 / 7.8）。
     */
    fun confirmDelete() {
        val item = transient.value.pendingDelete ?: return
        transient.update { it.copy(pendingDelete = null) }
        viewModelScope.launch {
            val snapshot = runCatching { warEventRepository.getEventDetail(item.event.id) }.getOrNull()
            if (snapshot == null) {
                showMessage(EventListUserMessage.DeleteFailed)
                return@launch
            }
            val deleted = runCatching { warEventRepository.deleteEvent(item.event.id) }.isSuccess
            if (!deleted) {
                showMessage(EventListUserMessage.DeleteFailed)
                return@launch
            }
            showUndoableDelete(eventName = WarNameFormatter.displayName(item.event.name), snapshot = snapshot)
        }
    }

    /** 撤销删除：按业务字段整体还原（PRD FR-2.3），失败给出提示。 */
    fun undoDelete() {
        val pending = pendingUndo ?: return
        undoExpiryJob?.cancel()
        pendingUndo = null
        viewModelScope.launch {
            runCatching { warEventRepository.restoreEvent(pending.snapshot) }
                .onSuccess {
                    transient.update { it.copy(userMessage = null) }
                }
                .onFailure {
                    showMessage(EventListUserMessage.RestoreFailed)
                }
        }
    }

    private fun defaultFilter(): EventListFilter {
        val currentMonth = MonthWindow.yearMonthOf(nowMillis())
        return EventListFilter(
            type = WarType.WAR,
            year = currentMonth.year,
            month = currentMonth.month,
        )
    }

    private fun parseFilter(preferences: Preferences): EventListFilter {
        val currentMonth = MonthWindow.yearMonthOf(nowMillis())
        val type = preferences[FilterTypeKey]?.let(WarType::fromWire) ?: WarType.WAR
        val year = preferences[FilterYearKey] ?: currentMonth.year
        val month = preferences[FilterMonthKey]?.takeIf { it in 1..12 } ?: currentMonth.month
        return EventListFilter(type = type, year = year, month = month)
    }

    private fun updateFilter(transform: (EventListFilter) -> EventListFilter) {
        val current = filterState.value ?: defaultFilter()
        val next = transform(current)
        filterState.value = next
        viewModelScope.launch {
            dataStore.edit { preferences ->
                preferences[FilterTypeKey] = next.type.wireValue
                preferences[FilterYearKey] = next.year
                preferences[FilterMonthKey] = next.month
            }
        }
    }

    /**
     * 把三路查询结果合成内容状态：
     * 行数据（createdAt 倒序 + 成员数）、联赛分组头、三类空态之一。
     */
    private suspend fun buildContentState(
        filter: EventListFilter,
        typedEvents: List<WarEvent>,
        monthEvents: List<WarEvent>,
        totalEventCount: Int,
    ): EventListUiState {
        val orderedEvents = typedEvents.sortedByDescending(WarEvent::createdAt)
        // 成员数不在 WarEvent 上：一次批量聚合拿全，读不到显示「—」。
        // 不能逐场 getEventDetail（三表事务读 × N），那会让列表在 Room 每次变更时重跑 N 次事务。
        val memberCounts = runCatching {
            warEventRepository.getMemberCounts(orderedEvents.map(WarEvent::id))
        }.getOrDefault(emptyMap())
        val items = orderedEvents.map { event ->
            EventListItem(event = event, memberCount = memberCounts[event.id])
        }
        val emptyState = when {
            totalEventCount == 0 -> EventListEmptyState.NoEventsAnywhere
            monthEvents.isEmpty() -> EventListEmptyState.NoEventsInMonth(filter.year, filter.month)
            orderedEvents.isEmpty() -> EventListEmptyState.NoEventsOfType(filter.type)
            else -> null
        }
        val leagueGroup = if (filter.type == WarType.LEAGUE && orderedEvents.isNotEmpty()) {
            EventListLeagueGroup(
                year = filter.year,
                month = filter.month,
                recordedCount = orderedEvents.size,
            )
        } else {
            null
        }
        val monthLeagueCount = monthEvents.count { it.type == WarType.LEAGUE }
        return EventListUiState(
            filter = filter,
            isLoading = false,
            items = items,
            leagueGroup = leagueGroup,
            monthLeagueCount = monthLeagueCount,
            emptyState = emptyState,
        )
    }

    private fun showUndoableDelete(eventName: String, snapshot: WarEventDetail) {
        messageExpiryJob?.cancel()
        undoExpiryJob?.cancel()
        pendingUndo = PendingUndo(snapshot = snapshot)
        transient.update { it.copy(userMessage = EventListUserMessage.Deleted(eventName)) }
        undoExpiryJob = viewModelScope.launch {
            delay(UNDO_WINDOW_MILLIS)
            if (pendingUndo != null) {
                pendingUndo = null
                transient.update { it.copy(userMessage = null) }
            }
        }
    }

    private fun showMessage(message: EventListUserMessage) {
        messageExpiryJob?.cancel()
        undoExpiryJob?.cancel()
        pendingUndo = null
        transient.update { it.copy(userMessage = message) }
        messageExpiryJob = viewModelScope.launch {
            delay(MESSAGE_WINDOW_MILLIS)
            transient.update { current ->
                if (current.userMessage == message) current.copy(userMessage = null) else current
            }
        }
    }

    private data class TransientState(
        val pendingDelete: EventListItem? = null,
        val userMessage: EventListUserMessage? = null,
    )

    private data class PendingUndo(
        val snapshot: WarEventDetail,
    )

    internal companion object {
        /** 筛选持久化键（契约）：改名会让已有偏好失效。 */
        val FilterTypeKey = stringPreferencesKey("list_filter_type")
        val FilterYearKey = intPreferencesKey("list_filter_year")
        val FilterMonthKey = intPreferencesKey("list_filter_month")

        /** 撤销窗口 5 秒（PRD FR-2.3，不用 Snackbar 默认时长）。 */
        const val UNDO_WINDOW_MILLIS: Long = 5_000L

        /** 失败提示的最短可见时长。 */
        const val MESSAGE_WINDOW_MILLIS: Long = 4_000L

        /** 短暂退后台/旋转屏幕时不重订阅 Room 查询。 */
        const val STOP_TIMEOUT_MILLIS: Long = 5_000L
    }
}
