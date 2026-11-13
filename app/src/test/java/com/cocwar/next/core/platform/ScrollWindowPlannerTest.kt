package com.cocwar.next.core.platform

import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.cocwar.next.core.platform.capture.ListRegionDetector
import com.cocwar.next.core.platform.capture.ScrollWindowPlanner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * 滚动步长规划（用户设想：先认列表区域，再算该滑多少）。
 *
 * 纯计算 + 位图探测两部分：步长与闭环校正完全可测；列表探测用合成图验证
 * 「找到亮区 / 竖屏放弃 / 全暗放弃」。
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class ScrollWindowPlannerTest {

    @Test
    fun `scroll distance keeps a large overlap`() {
        // 列表高 1000，目标重叠 45% → 滑 550，只留 45% 重叠（宁可多截一屏，也不漏行）
        assertEquals(550, ScrollWindowPlanner.scrollDistancePx(1000))
    }

    @Test
    fun `correction reduces step when overlap too small`() {
        val next = ScrollWindowPlanner.correct(currentRatio = 0.8f, overlapRatio = 0.02f)

        assertTrue("滑过头了要少滑", next < 0.8f)
    }

    @Test
    fun `correction increases step when overlap too large`() {
        val next = ScrollWindowPlanner.correct(currentRatio = 0.4f, overlapRatio = 0.9f)

        assertTrue("几乎没动要多滑", next > 0.4f)
    }

    @Test
    fun `correction keeps step when overlap is in range`() {
        assertEquals(0.6f, ScrollWindowPlanner.correct(0.6f, 0.25f))
    }

    @Test
    fun `correction is bounded and unknown overlap is passthrough`() {
        assertEquals(0.9f, ScrollWindowPlanner.correct(5f, null))
        assertEquals(0.2f, ScrollWindowPlanner.correct(0.01f, null))
    }

    @Test
    fun `detects bright list region on a landscape screenshot`() {
        val bitmap = landscape(width = 400, height = 200, listTop = 60, listBottom = 160)

        val height = ListRegionDetector.detectListHeightPx(bitmap)

        assertTrue("应识别出列表高度，实际 $height", height != null && height in 60..140)
    }

    @Test
    fun `portrait screenshots are not used for list detection`() {
        val bitmap = Bitmap.createBitmap(200, 450, Bitmap.Config.ARGB_8888)

        assertNull(ListRegionDetector.detectListHeightPx(bitmap))
    }

    @Test
    fun `all dark bitmap yields no list region`() {
        val bitmap = Bitmap.createBitmap(400, 200, Bitmap.Config.ARGB_8888)

        assertNull(ListRegionDetector.detectListHeightPx(bitmap))
    }

    /**
     * 深色背景 + 中间一块浅色「列表」的横屏截图。
     *
     * 同样用 setPixel：Robolectric 的 Canvas 绘制不落像素，用 canvas 造图会得到全 0 图。
     */
    private fun landscape(width: Int, height: Int, listTop: Int, listBottom: Int): Bitmap {
        val dark = Color.rgb(30, 35, 32)
        val light = Color.rgb(240, 238, 232)
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        for (y in 0 until height) {
            val color = if (y in listTop until listBottom) light else dark
            for (x in 0 until width) {
                bitmap.setPixel(x, y, color)
            }
        }
        return bitmap
    }
}
