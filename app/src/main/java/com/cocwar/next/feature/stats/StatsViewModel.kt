package com.cocwar.next.feature.stats

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cocwar.next.core.ui.format.DateTimeFormat
import com.cocwar.next.domain.export.MonthlyReportFormatter
import com.cocwar.next.domain.export.MonthlyReportMapper
import com.cocwar.next.domain.model.WarType
import com.cocwar.next.domain.usecase.stats.ObserveMonthlyStatsUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * 统计页 ViewModel（PRD FR-4.1 ~ FR-4.6）。
 *
 * 职责只有三件事：
 * 1. 维护筛选（类型 + 任意年月，持久化在 [StatsFilterStore]）；
 * 2. 按筛选收集 [ObserveMonthlyStatsUseCase] 的输出，得到 Loading / Content / Failed；
 * 3. 维护三视图 Tab 的选择（类型切换时重置为总览，FR-4.1）。
 *
 * 统计口径全部在 domain 纯计算里，本类不重算任何数字、不碰 DAO。
 */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class StatsViewModel @Inject constructor(
    private val observeMonthlyStats: ObserveMonthlyStatsUseCase,
    private val filterStore: StatsFilterStore,
) : ViewModel() {

    private val selectedTab = MutableStateFlow(StatsTab.OVERVIEW)
    private val filterState = MutableStateFlow<StatsFilter?>(null)

    /** 失败重试用：自增令牌让 [contentFlow] 重新订阅 use case。 */
    private val refreshToken = MutableStateFlow(0)

    init {
        viewModelScope.launch {
            filterStore.observeFilter().collect { filter ->
                filterState.value = filter
            }
        }
    }

    /** 筛选（含重试令牌）→ use case 输出；每次筛选变化先发 Loading，异常转 Failed。 */
    private val contentFlow: Flow<StatsUiState> = combine(
        filterState.filterNotNull(),
        refreshToken,
    ) { filter, token -> filter to token }
        .flatMapLatest { (filter, _) ->
            observeMonthlyStats(filter.type, filter.year, filter.month)
                .map { data -> StatsUiState.Content(filter = filter, data = data) as StatsUiState }
                .onStart { emit(StatsUiState.Loading(filter)) }
                .catch { emit(StatsUiState.Failed(filter)) }
        }

    /**
     * 页面状态：查询结果 + 当前视图 Tab。
     *
     * Tab 变化不重新订阅 use case（只重新组合状态），避免切视图时重复读库。
     * `lazy` 只为让测试注入的固定时钟在初始值计算前生效。
     */
    val state: StateFlow<StatsUiState> by lazy {
        combine(contentFlow, selectedTab) { content, tab ->
            if (content is StatsUiState.Content) content.copy(selectedTab = tab) else content
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = StatsUiState.Loading(filterStore.defaultFilter()),
        )
    }

    /**
     * 月度报告 CSV（PRD FR-8.5）：当前筛选有数据时非空，否则 null。
     *
     * ViewModel 只产出文本，**不碰 Intent/剪贴板**；发送由界面层负责。
     * 报告与统计页同源（MonthlyStatsData），保证数字口径一致。
     */
    val shareableReport: StateFlow<String?> by lazy {
        state.map { current ->
            val content = current as? StatsUiState.Content ?: return@map null
            if (content.data.overview.eventCount == 0) return@map null
            val monthLabel = DateTimeFormat.formatMonth(content.filter.year, content.filter.month)
            MonthlyReportFormatter.format(MonthlyReportMapper.from(content.data, monthLabel))
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = null,
        )
    }

    /** 切换类型；**视图重置为总览**（PRD FR-4.1），筛选持久化。 */
    fun selectType(type: WarType) {
        val current = filterState.value ?: filterStore.defaultFilter()
        if (current.type == type) return
        selectedTab.value = StatsTab.OVERVIEW
        applyFilter(current.copy(type = type))
    }

    /** 选中任意年月（含空月份）；不做任何「回落到有数据月份」的修正，筛选持久化。 */
    fun selectMonth(year: Int, month: Int) {
        if (month !in 1..12) return
        val current = filterState.value ?: filterStore.defaultFilter()
        applyFilter(current.copy(year = year, month = month))
    }

    fun selectTab(tab: StatsTab) {
        selectedTab.value = tab
    }

    /** 失败态重试：重新订阅 use case。 */
    fun retry() {
        refreshToken.update { it + 1 }
    }

    private fun applyFilter(filter: StatsFilter) {
        filterState.value = filter
        viewModelScope.launch {
            filterStore.updateFilter(filter)
        }
    }

    private companion object {
        /** 短暂退后台/旋转屏幕时不重订阅统计 Flow。 */
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
