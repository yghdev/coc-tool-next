package com.cocwar.next.feature.roster

import com.cocwar.next.core.ui.format.DateTimeFormat

/**
 * 花名册的纯展示换算（FR-6.5）。
 *
 * 入册时间口径：
 * 1. `RosterEntry.joinedAt` 有值 → 直接展示（[RosterJoinedAtDisplay.Recorded]）；
 * 2. 没有 joinedAt 但有首次参战时间 → 展示并**明确标注是推导值**；
 * 3. 都没有 → 「暂无记录」。
 *
 * 时间一律东八区展示（PRD 6.10），不读设备时区。
 */
object RosterFormat {

    /** 入册时间展示口径（纯函数，可单测）。 */
    fun joinedAtDisplay(joinedAt: Long?, firstWarCreatedAt: Long?): RosterJoinedAtDisplay = when {
        joinedAt != null -> RosterJoinedAtDisplay.Recorded(joinedAt)
        firstWarCreatedAt != null -> RosterJoinedAtDisplay.DerivedFromFirstWar(firstWarCreatedAt)
        else -> RosterJoinedAtDisplay.None
    }

    /** 东八区日期时间，例如 `2026-11-04 18:30`。 */
    fun formatInstant(epochMillis: Long): String = DateTimeFormat.formatDateTime(epochMillis)
}
