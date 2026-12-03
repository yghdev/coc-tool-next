package cococr.jvm

import cococr.FrameRowSignatures
import cococr.RowKey
import cococr.RowOverlapDedupe
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * 保序配对回归锁：滚动截图相邻帧的重叠区一定是**一段连续的行**，配对不得交叉。
 *
 * 真机取证（ocr-train 12 帧组 1795182378667）：贪心配对同时接受了
 * 「上一帧第 1 行 ≈ 下一帧第 1 行」与「上一帧第 2 行 ≈ 下一帧第 1 行」，
 * 于是 62 条观测只剩 48 条，名次跨度却是 50 —— 整批被判「识别缺行」。
 */
class RowOverlapDedupeOrderTest {

    private val cols = 256

    private fun signature(base: Float, rows: Int = 130): FloatArray = FloatArray(rows * cols) { base }

    @Test
    fun crossingMatchIsRejected() {
        // 上一帧：A(0) B(100)；下一帧：A'(0) C(300)。
        // 贪心会先配 A↔A'，再配 B↔C（若 B 与 C 距离也在阈值内则两对都收），
        // 但 B 与 C 内容不同（差 200 灰阶 > 70 容差），这里只验证不交叉的两对。
        val a = FrameRowSignatures("f1", listOf(signature(0f), signature(100f)))
        val b = FrameRowSignatures("f2", listOf(signature(0f), signature(100f), signature(300f)))
        val dropped = RowOverlapDedupe.duplicates(listOf(a, b), RowOverlapDedupe.DEFAULT_THRESHOLD)
        assertEquals(setOf(RowKey("f1", 0), RowKey("f1", 1)), dropped)
    }

    @Test
    fun twoPrevRowsNeverBothMatchOneCurrentRow() {
        // 上一帧两行内容相同（都是 0 星未使用），下一帧只有一行能对上：
        // 只能删一行（旧贪心也如此，这里锁住 DP 版本的行为）。
        val dup = signature(100f)
        val a = FrameRowSignatures("f1", listOf(dup, dup))
        val b = FrameRowSignatures("f2", listOf(dup))
        val dropped = RowOverlapDedupe.duplicates(listOf(a, b), RowOverlapDedupe.DEFAULT_THRESHOLD)
        assertEquals(1, dropped.size)
    }

    @Test
    fun reversedOrderPairIsNotTaken() {
        // 上一帧：B(100) A(0)；下一帧：A'(0) B'(100)。
        // 严格保序时最多只能配一对（B↔B' 或 A↔A' 二选一），不能交叉配成两对。
        val a = FrameRowSignatures("f1", listOf(signature(100f), signature(0f)))
        val b = FrameRowSignatures("f2", listOf(signature(0f), signature(100f)))
        val dropped = RowOverlapDedupe.duplicates(listOf(a, b), RowOverlapDedupe.DEFAULT_THRESHOLD)
        assertEquals(1, dropped.size, "交叉配对会让上一帧两条真实行只留下一条")
    }

    @Test
    fun unrelatedRowsAreNeverDropped() {
        val a = FrameRowSignatures("f1", listOf(signature(0f), signature(60f)))
        val b = FrameRowSignatures("f2", listOf(signature(200f), signature(240f)))
        assertTrue(RowOverlapDedupe.duplicates(listOf(a, b), RowOverlapDedupe.DEFAULT_THRESHOLD).isEmpty())
    }
}
