package cococr.jvm

import cococr.FrameRowSignatures
import cococr.RowKey
import cococr.RowOverlapDedupe
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** 跨帧重叠去重：只删「上一帧尾部 = 下一帧头部」的重复行，判不准就不删。 */
class RowOverlapDedupeTest {

    private fun signature(base: Int, rows: Int = 130, cols: Int = 64): FloatArray =
        FloatArray(rows * cols) { i -> (base + (i % cols)).toFloat() }

    /** 把 [source] 的前 [keepRows] 行整体上移一行：模拟同一行在两帧里纵向错位。 */
    private fun shifted(source: FloatArray, keepRows: Int, cols: Int = 64): FloatArray {
        val out = FloatArray(source.size)
        for (r in 0 until keepRows) {
            System.arraycopy(source, (r + 1) * cols, out, r * cols, cols)
        }
        return out
    }

    @Test
    fun `相邻帧尾部与头部相同则删上一帧那份`() {
        val a = FrameRowSignatures("f1", listOf(signature(10), signature(20), signature(30)))
        val b = FrameRowSignatures("f2", listOf(signature(30), signature(40)))
        val dropped = RowOverlapDedupe.duplicates(listOf(a, b), RowOverlapDedupe.DEFAULT_THRESHOLD)
        assertEquals(setOf(RowKey("f1", 2)), dropped)
    }

    @Test
    fun `纵向错位一行也能认出重叠`() {
        // 第二帧的「同一行」比第一帧低一行：比对时要靠纵向平移搜索对上。
        val row = signature(20, rows = 130)
        val a = FrameRowSignatures("f1", listOf(signature(10), row))
        val b = FrameRowSignatures("f2", listOf(shifted(row, keepRows = 129), signature(50)))
        val dropped = RowOverlapDedupe.duplicates(listOf(a, b), RowOverlapDedupe.DEFAULT_THRESHOLD)
        assertEquals(setOf(RowKey("f1", 1)), dropped)
    }

    @Test
    fun `不同行不删`() {
        val a = FrameRowSignatures("f1", listOf(signature(0), signature(120)))
        val b = FrameRowSignatures("f2", listOf(signature(60), signature(180)))
        val dropped = RowOverlapDedupe.duplicates(listOf(a, b), RowOverlapDedupe.DEFAULT_THRESHOLD)
        assertTrue(dropped.isEmpty())
    }

    @Test
    fun `单帧不删任何行`() {
        val a = FrameRowSignatures("f1", listOf(signature(10), signature(20)))
        assertTrue(RowOverlapDedupe.duplicates(listOf(a), RowOverlapDedupe.DEFAULT_THRESHOLD).isEmpty())
    }
}