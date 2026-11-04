package com.cocwar.next.feature.home

import com.cocwar.next.domain.model.StoredDataSummary

/**
 * 首页状态。
 *
 * - [Loading]：库内计数尚未就绪（首次收集 Flow 的瞬间）；不是错误态。
 * - [Loaded]：三个计数都来自 Room 的真实查询；[StoredDataSummary.isEmpty] 为真时
 *   展示中性空态「还没有战报」，而不是「加载失败」（PRD FR-2.2 / FR-4.5 的空态原则）。
 */
sealed interface HomeUiState {

    data object Loading : HomeUiState

    data class Loaded(val summary: StoredDataSummary) : HomeUiState
}
