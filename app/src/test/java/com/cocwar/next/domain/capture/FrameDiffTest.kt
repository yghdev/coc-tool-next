package com.cocwar.next.domain.capture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 画面变化判定（PRD FR-11.2 滚动截屏的停止条件）。
 *
 * 这些用例锁的是真机暴露的问题：游戏列表滚动位移不是采样步长整数倍，
 * 行级重叠恒为 null，若拿它当停止条件就会「截一张就停」。
 * 停止条件必须只看「画面整体有没有变」，与位移是否可对齐无关。
 */
class FrameDiffTest {

    private fun grid(rows: Int, cols: Int, value: Int = 120): List<IntArray> =
        List(rows) { IntArray(cols) { value } }

    @Test
    fun `完全相同的两帧判为同一屏`() {
        val a = grid(rows = 18, cols = 32)
        assertTrue(FrameDiff.isSameFrame(a, grid(rows = 18, cols = 32)))
        assertEquals(0f, FrameDiff.changedRatio(a, grid(rows = 18, cols = 32)), 0f)
    }

    @Test
    fun `容差内的噪点不算变化`() {
        val a = grid(rows = 18, cols = 32, value = 120)
        // 每点抖动 ±FrameDiff.PIXEL_TOLERANCE（JPEG 压缩噪点级别）
        val b = List(18) { r -> IntArray(32) { c -> 120 + if ((r + c) % 2 == 0) 8 else -8 } }
        assertTrue("容差内抖动应仍判为同一屏", FrameDiff.isSameFrame(a, b))
    }

    @Test
    fun `超过容差的整片变化判为不同屏`() {
        val a = grid(rows = 18, cols = 32, value = 60)
        val b = List(18) { r -> IntArray(32) { c -> if (r >= 9) 200 else 60 } }
        assertFalse(FrameDiff.isSameFrame(a, b))
        // 半张画面变化 ⇒ 变化率约 50%
        assertEquals(0.5f, FrameDiff.changedRatio(a, b), 0.02f)
    }

    @Test
    fun `少量变化低于阈值仍判为同一屏`() {
        val a = grid(rows = 18, cols = 32, value = 100)
        val b = List(18) { r -> IntArray(32) { c -> if (r == 0 && c < 3) 250 else 100 } }
        // 3 / (18*32) ≈ 0.005 < 0.02
        assertTrue(FrameDiff.isSameFrame(a, b))
    }

    @Test
    fun `空网格或不一致尺寸视为变化`() {
        assertEquals(1f, FrameDiff.changedRatio(emptyList(), emptyList()), 0f)
        assertFalse(FrameDiff.isSameFrame(emptyList(), grid(1, 1)))
        val a = grid(rows = 2, cols = 2)
        val b = List(2) { IntArray(3) { 120 } }
        // 列数不一致 ⇒ 不能当成「没动」，否则会提前停止丢内容
        assertEquals(1f, FrameDiff.changedRatio(a, b), 0f)
    }

    @Test
    fun `大位移但内容仍然不同必须判为变化`() {
        // 模拟游戏列表整屏滚动：上框静态、下框全换 —— 不做对齐也要判出变化
        val previous = List(18) { r -> IntArray(32) { c -> if (r < 6) 220 else 80 + (r * 3 + c) % 40 } }
        val next = List(18) { r -> IntArray(32) { c -> if (r < 6) 220 else 80 + (r * 7 + c * 5) % 40 } }
        assertFalse(FrameDiff.isSameFrame(previous, next))
    }
}
