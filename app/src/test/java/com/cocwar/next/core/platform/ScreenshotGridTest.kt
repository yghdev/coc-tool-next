package com.cocwar.next.core.platform

import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.cocwar.next.core.platform.capture.ScreenshotGrid
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * 粗网格采样：[ScreenshotGrid] 是滚动截屏「画面有没有变」的唯一判据，
 * 判错就会提前收工（漏截）或重复截同一屏（浪费识别额度），所以必须锁住。
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class ScreenshotGridTest {

    @Test
    fun `grid has expected shape`() {
        val grid = ScreenshotGrid.coarseGrid(frame(rows = 8, startRow = 0))

        assertEquals(ScreenshotGrid.GRID_ROWS, grid.size)
        assertEquals(ScreenshotGrid.GRID_COLS, grid.first().size)
    }

    @Test
    fun `same frame yields identical grid`() {
        val first = ScreenshotGrid.coarseGrid(frame(rows = 8, startRow = 0))
        val identical = ScreenshotGrid.coarseGrid(frame(rows = 8, startRow = 0))

        assertEquals(first.map { it.toList() }, identical.map { it.toList() })
    }

    @Test
    fun `scrolled frame changes the grid`() {
        val first = ScreenshotGrid.coarseGrid(frame(rows = 8, startRow = 0))
        val scrolled = ScreenshotGrid.coarseGrid(frame(rows = 8, startRow = 2))

        assertFalse(
            "滚动后网格不应完全相同（否则会提前停正截屏）",
            first.map { it.toList() } == scrolled.map { it.toList() },
        )
    }

    /**
     * 造一张「每行一种灰阶」的位图。
     *
     * 用 [Bitmap.setPixel] 而不是 Canvas 绘制：Robolectric（legacy graphics）里
     * canvas.drawRect 不会真正写入像素，getPixel 恒为 0 —— 用 Canvas 造图会让采样
     * 拿到全 0 网格而假通过（已踩过）。
     */
    private fun frame(rows: Int, startRow: Int): Bitmap {
        val stride = 20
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

    /** 行号 → 灰阶颜色（相邻行/相隔若干行都相差足够大，采样不会撞值）。 */
    private fun rowColor(row: Int): Int {
        val gray = (row * 97) % 251
        return Color.rgb(gray, gray, gray)
    }
}
