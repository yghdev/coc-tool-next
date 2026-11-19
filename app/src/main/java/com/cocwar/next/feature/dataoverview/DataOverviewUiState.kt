package com.cocwar.next.feature.dataoverview

import com.cocwar.next.domain.model.StoredDataSummary

/**
 * 数据概览状态（设置 → 数据与安全）。
 *
 * - [Loading]：库内计数尚未就绪（首次收集 Flow 的瞬间）；不是错误态。
 * - [Loaded]：三个计数都来自 Room 的真实查询；summary.isEmpty 为真时展示中性空态。
 */
sealed interface DataOverviewUiState {

    data object Loading : DataOverviewUiState

    data class Loaded(val summary: StoredDataSummary) : DataOverviewUiState
}
