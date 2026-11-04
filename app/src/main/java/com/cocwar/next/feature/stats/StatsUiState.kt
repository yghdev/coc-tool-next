package com.cocwar.next.feature.stats

import com.cocwar.next.domain.model.WarType
import com.cocwar.next.domain.rule.stats.MonthlyStatsData

/** 统计页三个视图（PRD FR-4.2 / FR-4.3 / FR-4.4）。 */
enum class StatsTab {
    OVERVIEW,
    MEMBERS,
    ALERTS,
}

/**
 * 统计页的一次性状态（PRD FR-4.1 ~ FR-4.6）。
 *
 * 口径全部由 `MonthlyStatsData`（domain 纯计算）提供，UI 不重算任何统计；
 * 五类空态的判定也集中在 [resolveStatsEmptyState] 纯函数里，Composable 只负责渲染。
 */
sealed interface StatsUiState {

    /** 当前筛选；Loading/Failed 时也要显示月份条，所以放在状态基类。 */
    val filter: StatsFilter

    data class Loading(override val filter: StatsFilter) : StatsUiState

    data class Content(
        override val filter: StatsFilter,
        val data: MonthlyStatsData,
        val selectedTab: StatsTab = StatsTab.OVERVIEW,
    ) : StatsUiState {

        /** 派生空态：随 Tab 变化（成员数据/预警有自己的空态）。 */
        val emptyState: StatsEmptyState?
            get() = resolveStatsEmptyState(data = data, tab = selectedTab)

        /** 待确认横幅「去核对」跳转的事件 id（范围内 createdAt 最早的 pending 事件）。 */
        val pendingEventId: String?
            get() = data.pendingEventIds.firstOrNull()
    }

    data class Failed(override val filter: StatsFilter) : StatsUiState
}

/**
 * 空态矩阵（PRD FR-4.5）。空月份不是错误：这里没有任何「加载失败」分支。
 *
 * 优先级：全库空 → 当月空 → 当前类型空 → 视图级空态（成员无人 / 预警无记录）。
 */
sealed interface StatsEmptyState {

    /** 全库一条战报都没有：引导「去导入」。 */
    data object GlobalEmpty : StatsEmptyState

    /** 所选月份整月无数据：引导「切换月份」+「去导入」。 */
    data class MonthEmpty(val year: Int, val month: Int) : StatsEmptyState

    /** 本月有数据，但当前类型没有：引导切换类型。 */
    data class TypeEmpty(val type: WarType) : StatsEmptyState

    /** 成员数据视图无人（在册为空且无战绩）。 */
    data object MembersEmpty : StatsEmptyState

    /** 预警视图无记录：这是「中性完成态」，不是错误。 */
    data object AlertsEmpty : StatsEmptyState
}

/**
 * 由 use case 输出 + 当前 Tab 推导空态；无空态返回 null。
 *
 * 纯函数，便于 VM 单测逐条断言五类空态，不需要渲染 Compose。
 */
internal fun resolveStatsEmptyState(data: MonthlyStatsData, tab: StatsTab): StatsEmptyState? = when {
    data.globalEventCount == 0 -> StatsEmptyState.GlobalEmpty
    data.monthEventCountAllTypes == 0 -> StatsEmptyState.MonthEmpty(data.year, data.month)
    data.overview.eventCount == 0 -> StatsEmptyState.TypeEmpty(data.type)
    tab == StatsTab.MEMBERS && data.memberData.members.isEmpty() -> StatsEmptyState.MembersEmpty
    tab == StatsTab.ALERTS && data.alerts.isEmpty() -> StatsEmptyState.AlertsEmpty
    else -> null
}
