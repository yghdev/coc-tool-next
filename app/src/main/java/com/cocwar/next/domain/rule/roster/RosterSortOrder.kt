package com.cocwar.next.domain.rule.roster

/**
 * 花名册展示顺序 `sortOrder` 的间隔分配（PRD 4.2.6）。
 *
 * `RosterEntry.sortOrder` 全局唯一、表示同级职位内的展示顺序。用间隔 [GAP] 插入，
 * 避免每次加人/拖动都重排全表；只有「间隔不足」时才允许重排并写全表。
 *
 * 「间隔不足」的唯一可判定形态：再加一个 [GAP] 会超出 `Int` 表示范围，
 * 此时 [next] 拒绝分配，调用方必须先 [rebalancedOrders] 重排。
 */
object RosterSortOrder {

    /** 间隔：1024（PRD 4.2.6）。 */
    const val GAP: Int = 1024

    /** 重排阈值：超过它再加 [GAP] 就会溢出 `Int`。 */
    private const val REBALANCE_THRESHOLD: Int = Int.MAX_VALUE - GAP

    /**
     * 分配下一个 [com.cocwar.next.domain.model.RosterEntry.sortOrder]。
     *
     * - 空表（`existingMaxSortOrder == null`）→ [GAP]（1024）；
     * - 否则 → 当前最大值 + [GAP]。
     *
     * 间隔不足（再加 [GAP] 会溢出）时抛 [IllegalStateException]，
     * 调用方应先按 [rebalancedOrders] 重排后重新分配。
     */
    fun next(existingMaxSortOrder: Int?): Int {
        if (existingMaxSortOrder == null) return GAP
        require(existingMaxSortOrder >= 0) { "已有 sortOrder 最大值不能为负：$existingMaxSortOrder" }
        check(!needsRebalance(existingMaxSortOrder)) {
            "sortOrder 剩余间隔不足（max=$existingMaxSortOrder），必须先重排全表再插入"
        }
        return existingMaxSortOrder + GAP
    }

    /**
     * 是否需要重排：现有最大值再加一个 [GAP] 就会溢出 `Int`。
     *
     * 注意：重排是「唯一允许写全表」的场景（PRD 4.2.6），不能为了省事频繁触发。
     */
    fun needsRebalance(maxSortOrder: Int): Boolean {
        require(maxSortOrder >= 0) { "已有 sortOrder 最大值不能为负：$maxSortOrder" }
        return maxSortOrder > REBALANCE_THRESHOLD
    }

    /**
     * 重排后的顺序序列：`1..count` → `i * GAP`（即 1024, 2048, …）。
     *
     * 重排会改写全部在册记录的 `sortOrder`，仅在 [needsRebalance] 为真时使用。
     */
    fun rebalancedOrders(count: Int): List<Int> {
        require(count >= 0) { "重排人数不能为负：$count" }
        require(count <= Int.MAX_VALUE / GAP) { "重排人数过多，序号会溢出 Int：$count" }
        return (1..count).map { it * GAP }
    }
}
