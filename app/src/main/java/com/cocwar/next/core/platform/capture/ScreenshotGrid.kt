package com.cocwar.next.core.platform.capture

import android.graphics.Bitmap
import android.graphics.Color

/**
 * 粗网格灰度采样：把一屏截图压成「行 × 列」的低频灰度网格。
 *
 * 用途只有一个 —— 判定「画面有没有变」（配合 [com.cocwar.next.domain.capture.FrameDiff]）。
 * 不锁定行位置，只做低频采样，所以位移不是采样步长整数倍时也能可靠判断。
 *
 * 早先这里还承担「多帧拼长图」，但外部 AI 对图片尺寸有上限、长图会被压缩丢细节，
 * 因此改为连续保存多张原图，拼接逻辑已移除（PRD FR-11.2 的实际形态）。
 */
internal object ScreenshotGrid {

    /** 粗网格行数。 */
    const val GRID_ROWS = 18

    /** 粗网格列数。 */
    const val GRID_COLS = 32

    fun coarseGrid(bitmap: Bitmap): List<IntArray> {
        val rows = ArrayList<IntArray>(GRID_ROWS)
        for (row in 0 until GRID_ROWS) {
            val y = (row * (bitmap.height - 1) / (GRID_ROWS - 1)).coerceIn(0, bitmap.height - 1)
            val values = IntArray(GRID_COLS)
            for (col in 0 until GRID_COLS) {
                val x = (col * (bitmap.width - 1) / (GRID_COLS - 1)).coerceIn(0, bitmap.width - 1)
                values[col] = gray(bitmap.getPixel(x, y))
            }
            rows += values
        }
        return rows
    }

    /** 灰度：0.299R + 0.587G + 0.114B 的整数近似，避免浮点开销。 */
    private fun gray(pixel: Int): Int =
        (Color.red(pixel) * 77 + Color.green(pixel) * 150 + Color.blue(pixel) * 29) shr 8
}
