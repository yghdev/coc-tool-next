package com.cocwar.next.feature.season

import com.cocwar.next.domain.rule.stats.SeasonStatsData

/**
 * 联赛赛季页状态（PRD FR-5.1 ~ FR-5.4）。
 *
 * - [Loading]：正在读取该年月的联赛聚合数据；
 * - [Content]：数据非空，Hero/场次总览/成员轮换都从这里渲染；
 * - [Empty]：该月一条联赛都没有，展示中性空态（不是错误态，FR-5.1「不足 7 场/空月份正常展示」）；
 * - [Failure]：读取失败（如数据库异常），展示 [com.cocwar.next.core.ui.components.ErrorState] 并可重试。
 *
 * 空态与错误态严格区分：空月份不显示「加载失败」（PRD FR-2.2 / FR-4.5 的空态原则）。
 */
sealed interface SeasonUiState {

    data object Loading : SeasonUiState

    data object Empty : SeasonUiState

    data object Failure : SeasonUiState

    data class Content(val data: SeasonStatsData) : SeasonUiState
}
