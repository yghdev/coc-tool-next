package com.cocwar.next.domain.model

/**
 * 首页/数据概览用的库内计数（全部来自 Room，不使用假数据）。
 */
data class StoredDataSummary(
    val warEventCount: Int,
    val memberCount: Int,
    val rosterCount: Int,
) {
    init {
        require(warEventCount >= 0 && memberCount >= 0 && rosterCount >= 0) {
            "库内计数不能为负：$this"
        }
    }

    val isEmpty: Boolean get() = warEventCount == 0 && memberCount == 0 && rosterCount == 0
}
