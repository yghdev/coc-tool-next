package com.cocwar.next.core.platform

import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.cocwar.next.core.platform.capture.ScrollCaptureStitcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * 多屏拼接（PRD FR-11.2）：用合成位图验证「去重叠 / 无重叠放弃 / 单帧直通」。
 *
 * 纯算法部分（重叠行数）由 `domain.capture.OverlapFinderTest` 覆盖；
 * 这里验证位图侧的行为：重叠部分被裁掉、总高度正确、找不到重叠就不拼。
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class ScrollCaptureStitcherTest {

    private val stitcher = ScrollCaptureStitcher()

    @Test
    fun `single frame is returned as is`() {
        val frame = frame(rows = 4, startRow = 1)

        val result = stitcher.stitch(listOf(frame))

        assertNotNull(result)
        assertEquals(1, result!!.usedFrames)
        assertEquals(false, result.stitched)
        assertEquals(frame.height, result.bitmap.height)
    }

    @Test
    fun `overlapping frames are stitched without duplicating rows`() {
        // 第一帧逻辑行 0..5；第二帧从 2 开始（2..7），重叠 4 行
        // （OverlapFinder 默认 minOverlapRows=4：宁可漏拼也不要拼错）
        val first = frame(rows = 6, startRow = 0)
        val second = frame(rows = 6, startRow = 2)

        val result = stitcher.stitch(listOf(first, second))

        assertNotNull(result)
        assertEquals(2, result!!.usedFrames)
        assertTrue("应当真的拼接", result.stitched)
        // 拼接高度 = 两张高度 - 重叠部分（重叠行数 × 采样步长）
        val overlapPx = 4 * ScrollCaptureStitcher.ROW_STRIDE_PX
        assertEquals(first.height + second.height - overlapPx, result.bitmap.height)
    }

    @Test
    fun `frames without overlap are not merged`() {
        val first = frame(rows = 6, startRow = 0)
        val unrelated = frame(rows = 6, startRow = 40)

        val result = stitcher.stitch(listOf(first, unrelated))

        assertEquals("没有重叠时只保留第一张，绝不拼出重复内容", 1, result!!.usedFrames)
        assertEquals(first.height, result.bitmap.height)
    }

    @Test
    fun `empty input returns null`() {
        assertNull(stitcher.stitch(emptyList()))
    }

    @Test
    fun `row signatures have expected sample count`() {
        val signatures = stitcher.rowSignatures(frame(rows = 4, startRow = 0))

        assertEquals(4, signatures.size)
        assertEquals(
            ScrollCaptureStitcher.COLUMN_SAMPLES,
            signatures.first().size,
        )
    }

    /**
     * 造一张「每行一种灰阶」的位图。
     *
     * 用 [Bitmap.setPixel] 而不是 Canvas 绘制：Robolectric（legacy graphics）里
     * `canvas.drawRect` **不会真正写入像素**，`getPixel` 恒为 0 —— 用 Canvas 造图会让
     * 「重叠检测」拿到全 0 签名而假通过（已踩过）。
     */
    private fun frame(rows: Int, startRow: Int): Bitmap {
        val stride = ScrollCaptureStitcher.ROW_STRIDE_PX
        val width = 24
        val height = rows * stride
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        for (row in 0 until rows) {
            val color = rowColor(startRow + row)
            for (y in row * stride until (row + 1) * stride) {
                for (x in 0 until width) {
                    bitmap.setPixel(x, y, color)
                }
            }
        }
        return bitmap
    }

    /** 行号 → 灰阶颜色（灰度签名下相邻行/相隔 40 行都相差 90 以上）。 */
    private fun rowColor(row: Int): Int {
        val gray = (row * 97) % 251
        return Color.rgb(gray, gray, gray)
    }
}
