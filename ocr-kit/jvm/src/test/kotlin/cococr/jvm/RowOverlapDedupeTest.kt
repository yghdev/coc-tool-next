package cococr.jvm

import cococr.FrameRowSignatures
import cococr.RowKey
import cococr.RowOverlapDedupe
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * 跨帧重叠去重：相邻两帧**全行**一对一比对，判不准就不删。
 *
 * 签名用整条带同值的合成数据，不同行之间差 100 灰阶（远大于 70 的单像素容差），
 * 相同行则完全一致——把「比对逻辑」与「真实图像噪声」分开测。
 */
class RowOverlapDedupeTest {

    private val cols = 256

    private fun signature(base: Float, rows: Int = 130): FloatArray = FloatArray(rows * cols) { base }

    /** 把 [source] 整体上移一行：模拟同一行在两帧里纵向错位。 */
    private fun shifted(source: FloatArray, keepRows: Int): FloatArray {
        val out = FloatArray(source.size)
        for (r in 0 until keepRows) {
            System.arraycopy(source, (r + 1) * cols, out, r * cols, cols)
        }
        return out
    }

    @Test
    fun `尾部与头部相同则删上一帧那份`() {
        val a = FrameRowSignatures("f1", listOf(signature(0f), signature(100f), signature(200f)))
        val b = FrameRowSignatures("f2", listOf(signature(200f), signature(300f)))
        val dropped = RowOverlapDedupe.duplicates(listOf(a, b), RowOverlapDedupe.DEFAULT_THRESHOLD)
        assertEquals(setOf(RowKey("f1", 2)), dropped)
    }

    @Test
    fun `纵向错位一行也能认出同一行`() {
        val row = signature(100f)
        val a = FrameRowSignatures("f1", listOf(signature(0f), row))
        val b = FrameRowSignatures("f2", listOf(shifted(row, keepRows = 129), signature(300f)))
        val dropped = RowOverlapDedupe.duplicates(listOf(a, b), RowOverlapDedupe.DEFAULT_THRESHOLD)
        assertEquals(setOf(RowKey("f1", 1)), dropped)
    }

    /**
     * 全行比对的核心用例：重叠不是「尾部对齐头部」，而是上一帧中间某行 == 下一帧第 2 行。
     * 旧的尾部窗口模型认不出这种，新模型必须认出。
     */
    @Test
    fun `上一帧中间的行与下一帧任意位置相同也能删`() {
        val a = FrameRowSignatures("f1", listOf(signature(0f), signature(100f), signature(200f), signature(300f)))
        val b = FrameRowSignatures("f2", listOf(signature(500f), signature(200f), signature(600f)))
        val dropped = RowOverlapDedupe.duplicates(listOf(a, b), RowOverlapDedupe.DEFAULT_THRESHOLD)
        assertEquals(setOf(RowKey("f1", 2)), dropped)
    }

    @Test
    fun `两帧全重叠时每一行都删且保持一对一`() {
        val rows = listOf(signature(0f), signature(100f), signature(200f), signature(300f))
        val a = FrameRowSignatures("f1", rows)
        val b = FrameRowSignatures("f2", rows)
        val dropped = RowOverlapDedupe.duplicates(listOf(a, b), RowOverlapDedupe.DEFAULT_THRESHOLD)
        assertEquals(setOf(RowKey("f1", 0), RowKey("f1", 1), RowKey("f1", 2), RowKey("f1", 3)), dropped)
    }

    @Test
    fun `同一模板不重复吃掉多行`() {
        // 上一帧有两行内容相同，下一帧只有一行能对上：只能删一行。
        val dup = signature(100f)
        val a = FrameRowSignatures("f1", listOf(dup, dup))
        val b = FrameRowSignatures("f2", listOf(dup, signature(600f)))
        val dropped = RowOverlapDedupe.duplicates(listOf(a, b), RowOverlapDedupe.DEFAULT_THRESHOLD)
        assertEquals(1, dropped.size)
    }

    @Test
    fun `不同行不删`() {
        val a = FrameRowSignatures("f1", listOf(signature(0f), signature(200f)))
        val b = FrameRowSignatures("f2", listOf(signature(100f), signature(300f)))
        assertTrue(RowOverlapDedupe.duplicates(listOf(a, b), RowOverlapDedupe.DEFAULT_THRESHOLD).isEmpty())
    }

    @Test
    fun `单帧不删任何行`() {
        val a = FrameRowSignatures("f1", listOf(signature(0f), signature(100f)))
        assertTrue(RowOverlapDedupe.duplicates(listOf(a), RowOverlapDedupe.DEFAULT_THRESHOLD).isEmpty())
    }

    @Test
    fun `空帧不参与比对`() {
        val a = FrameRowSignatures("f1", listOf(signature(0f)))
        val empty = FrameRowSignatures("f2", emptyList())
        val b = FrameRowSignatures("f3", listOf(signature(0f)))
        // 空帧夹在中间：f1 与 f3 不物理相邻，不该互相删。
        assertTrue(RowOverlapDedupe.duplicates(listOf(a, empty, b), RowOverlapDedupe.DEFAULT_THRESHOLD).isEmpty())
    }
}
