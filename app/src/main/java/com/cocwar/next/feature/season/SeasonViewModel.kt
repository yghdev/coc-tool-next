package com.cocwar.next.feature.season

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cocwar.next.domain.usecase.stats.ObserveSeasonStatsUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn

/**
 * 联赛赛季视图 ViewModel（PRD FR-5.1 ~ FR-5.4）。
 *
 * 只消费 domain use case 的输出模型 [com.cocwar.next.domain.rule.stats.SeasonStatsData]，
 * 不在 UI 层重算任何统计口径；按 (year, month) 重新收集 Flow，切换月份不会串数据。
 *
 * 失败可恢复：[retry] 用新的订阅重试同一个 (year, month)，失败不会把页面钉死在错误态。
 */
@HiltViewModel
class SeasonViewModel @Inject constructor(
    private val observeSeasonStats: ObserveSeasonStatsUseCase,
) : ViewModel() {

    private val requestedPeriod = MutableStateFlow<SeasonPeriod?>(null)

    val state: StateFlow<SeasonUiState> = resolveRequestedPeriod()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = SeasonUiState.Loading,
        )

    /** 绑定要展示的年月；重复传入同一对参数不会重新订阅。 */
    fun load(year: Int, month: Int) {
        requestedPeriod.value = SeasonPeriod(year = year, month = month)
    }

    /** 失败后重试：递增订阅代号，重新收集同一个年月。 */
    fun retry() {
        val current = requestedPeriod.value ?: return
        requestedPeriod.value = current.copy(attempt = current.attempt + 1)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun resolveRequestedPeriod(): Flow<SeasonUiState> =
        requestedPeriod.flatMapLatest(::resolve)

    private fun resolve(period: SeasonPeriod?): Flow<SeasonUiState> {
        if (period == null) return flowOf(SeasonUiState.Loading)
        if (period.month !in MIN_MONTH..MAX_MONTH) return flowOf(SeasonUiState.Failure)
        return observeSeasonStats(period.year, period.month)
            .map { data ->
                if (data.isEmpty) SeasonUiState.Empty else SeasonUiState.Content(data)
            }
            .onStart { emit(SeasonUiState.Loading) }
            .catch { emit(SeasonUiState.Failure) }
    }

    /** 当前请求的年月；[attempt] 只用于让重试产生新的 Flow 订阅。 */
    private data class SeasonPeriod(
        val year: Int,
        val month: Int,
        val attempt: Int = 0,
    )

    private companion object {
        /** 旋转屏幕等短暂离开时保持订阅，避免页面闪回 Loading。 */
        const val STOP_TIMEOUT_MILLIS = 5_000L
        const val MIN_MONTH = 1
        const val MAX_MONTH = 12
    }
}
