package com.cocwar.next.domain.rule.roster

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 花名册 sortOrder 间隔分配（PRD 4.2.6）：GAP=1024、递增分配、重排阈值与重排序列。
 */
class RosterSortOrderTest {

    @Test
    fun `间隔常量为1024`() {
        assertEquals(1024, RosterSortOrder.GAP)
    }

    @Test
    fun `空表首个序号为1024`() {
        assertEquals(RosterSortOrder.GAP, RosterSortOrder.next(null))
    }

    @Test
    fun `基于已有最大值追加GAP`() {
        assertEquals(1024, RosterSortOrder.next(0))
        assertEquals(2048, RosterSortOrder.next(1024))
        assertEquals(4096, RosterSortOrder.next(3072))
    }

    @Test
    fun `连续插入序号严格递增且互不相同`() {
        var currentMax: Int? = null
        val assigned = mutableListOf<Int>()
        repeat(5) {
            val next = RosterSortOrder.next(currentMax)
            assigned += next
            currentMax = next
        }

        assertEquals(listOf(1024, 2048, 3072, 4096, 5120), assigned)
        assertEquals(assigned.size, assigned.toSet().size)
    }

    @Test
    fun `重排阈值是再加GAP会溢出`() {
        assertFalse(RosterSortOrder.needsRebalance(0))
        assertFalse(RosterSortOrder.needsRebalance(1024))
        assertFalse(RosterSortOrder.needsRebalance(Int.MAX_VALUE - RosterSortOrder.GAP))

        assertTrue(
            RosterSortOrder.needsRebalance(Int.MAX_VALUE - RosterSortOrder.GAP + 1),
        )
        assertTrue(RosterSortOrder.needsRebalance(Int.MAX_VALUE))
    }

    @Test
    fun `需要重排时next拒绝分配`() {
        assertThrows(IllegalStateException::class.java) {
            RosterSortOrder.next(Int.MAX_VALUE - RosterSortOrder.GAP + 1)
        }
    }

    @Test
    fun `重排序列为序号乘GAP`() {
        assertEquals(emptyList<Int>(), RosterSortOrder.rebalancedOrders(0))
        assertEquals(listOf(1024, 2048, 3072), RosterSortOrder.rebalancedOrders(3))
        assertEquals(RosterSortOrder.GAP, RosterSortOrder.rebalancedOrders(1).single())
        assertEquals(RosterSortOrder.GAP * 50, RosterSortOrder.rebalancedOrders(50).last())
    }

    @Test
    fun `重排后序号全局唯一且严格递增`() {
        val orders = RosterSortOrder.rebalancedOrders(40)

        assertEquals(40, orders.size)
        assertEquals(orders.size, orders.toSet().size)
        assertEquals(orders.sorted(), orders)
    }

    @Test
    fun `负数入参抛异常`() {
        assertThrows(IllegalArgumentException::class.java) { RosterSortOrder.next(-1) }
        assertThrows(IllegalArgumentException::class.java) { RosterSortOrder.needsRebalance(-1) }
        assertThrows(IllegalArgumentException::class.java) { RosterSortOrder.rebalancedOrders(-1) }
        assertThrows(IllegalArgumentException::class.java) {
            RosterSortOrder.rebalancedOrders(Int.MAX_VALUE)
        }
    }
}
