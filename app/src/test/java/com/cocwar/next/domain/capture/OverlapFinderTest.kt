package com.cocwar.next.domain.capture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 滚动截屏重叠检测（PRD FR-11.2）：密集覆盖「正常滚动 / 大幅重叠 / 无重叠 / 噪点 / 空输入」。
 */
class OverlapFinderTest {

    @Test
    fun `detects the exact overlapping rows`() {
        val next = rows(0..9)
        // 上一张的最后 4 行 == 下一张的前 4 行
        val previous = rows(0..5) + next.take(4)

        assertEquals(4, OverlapFinder.findOverlapRows(previous, next))
    }

    @Test
    fun `detects large overlap when scrolling a little`() {
        val next = rows(0..9)
        val previous = rows(0..1) + next.take(8)

        assertEquals(8, OverlapFinder.findOverlapRows(previous, next))
    }

    @Test
    fun `returns null when there is no overlap`() {
        val previous = rows(0..9)
        val next = rows(100..109)

        assertNull(OverlapFinder.findOverlapRows(previous, next))
    }

    @Test
    fun `tolerates small compression noise`() {
        val next = rows(0..9)
        val noisy = rows(0..5) + next.take(4).map { row -> IntArray(row.size) { row[it] + 6 } }

        assertEquals("每点 ±6 灰度应仍然匹配", 4, OverlapFinder.findOverlapRows(noisy, next))
    }

    @Test
    fun `rejects overlap below the minimum`() {
        val next = rows(0..9)
        val previous = rows(0..7) + next.take(2)

        assertNull(
            "只重叠 2 行太低，容易误判",
            OverlapFinder.findOverlapRows(previous, next, minOverlapRows = 4),
        )
    }

    @Test
    fun `handles empty input`() {
        assertNull(OverlapFinder.findOverlapRows(emptyList(), rows(0..5)))
        assertNull(OverlapFinder.findOverlapRows(rows(0..5), emptyList()))
    }

    @Test
    fun `converts overlap rows to pixels`() {
        assertEquals(80, OverlapFinder.overlapPixels(overlapRows = 4, sampledRowStride = 20))
    }

    /**
     * 造 [range] 个互不相同的行签名（16 个采样点）。
     *
     * 用哈希而不是 `(value * k) % 256`：线性取模会让「不同 value」算出的签名只差一个
     * 小常数（例如差 7），落进 ±12 容差就变成假匹配——这是**用例数据**的问题，
     * 不是重叠算法的问题。哈希保证不同 value 的行差异是弥散的。
     */
    private fun rows(range: IntRange): List<IntArray> = range.map { value ->
        IntArray(16) { index -> hashToByte(value, index) }
    }

    /** 确定性哈希 → 0..255，测试内使用，保证同一 (value, index) 恒等。 */
    private fun hashToByte(value: Int, index: Int): Int {
        var x = value * 73856093 xor index * 19349663
        x = x xor (x ushr 13)
        x *= 0x5bd1e995
        x = x xor (x ushr 15)
        return x and 0xFF
    }

}
