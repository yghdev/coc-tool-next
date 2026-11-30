package cococr.jvm

import cococr.RowGrid
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** 行网格：干净锚点铺行、截断行与合并游程严格剔除。 */
class RowGridTest {
    private val box = intArrayOf(0, 20, 1000, 2000)

    private fun runs(vararg spans: IntArray) = spans.toList()

    @Test
    fun `等距干净锚点铺满整表`() {
        val anchors = (0 until 5).map { intArrayOf(300 + it * 130, 300 + it * 130 + 45) }
        val result = RowGrid.fromRuns(anchors, 2000, box)
        assertEquals(5, result.rows.size)
        assertEquals(130, result.rows.first().bottom - result.rows.first().top)
    }

    @Test
    fun `两行合并的游程不算干净锚点`() {
        // 5 个正常锚点 + 一个 90px 的合并游程：合并游程不参与行距，也不额外生成行。
        val anchors = (0 until 5).map { intArrayOf(300 + it * 130, 300 + it * 130 + 45) } +
            intArrayOf(950, 1040)
        val result = RowGrid.fromRuns(anchors, 2000, box)
        assertEquals(5, result.rows.size)
    }

    @Test
    fun `贴边的半截锚点不生成行`() {
        // 半截锚点（高度远小于中位数）不能支撑网格位，也不参与行距。
        val anchors = listOf(intArrayOf(4, 16)) +
            (0 until 4).map { intArrayOf(300 + it * 130, 300 + it * 130 + 45) }
        val result = RowGrid.fromRuns(anchors, 2000, box)
        assertEquals(4, result.rows.size)
        assertTrue(result.rows.all { it.top >= 4 })
    }

    @Test
    fun `干净锚点不足三行时不铺网格`() {
        val anchors = runs(intArrayOf(300, 345), intArrayOf(430, 475))
        val result = RowGrid.fromRuns(anchors, 2000, box)
        assertTrue(result.rows.isEmpty())
    }

    @Test
    fun `中间漏检的锚点按行距补齐`() {
        // 首末锚点之间按行距补齐：行距 195 时中间槽位也要成行。
        val anchors = listOf(intArrayOf(300, 345), intArrayOf(430, 475), intArrayOf(690, 735))
        val result = RowGrid.fromRuns(anchors, 2000, box)
        assertEquals(3, result.rows.size)
        assertTrue(kotlin.math.abs((result.rows[1].top - result.rows[0].top) - 195) <= 2)
    }
}