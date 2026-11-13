package com.cocwar.next.core.platform.capture

import android.graphics.Bitmap
import android.graphics.Color

/**
 * 列表区域探测（配合 [ScrollWindowPlanner] 计算精确滑动距离）。
 *
 * 做法与 M4 的截图自动裁剪同源：游戏背景偏暗、列表/表格偏亮，
 * 在采样网格上找亮区包围盒，取它的高度当「可滚动列表高度」。
 *
 * 只在**可信**时返回；竖屏、全黑、全亮、亮区过小都返回 null，
 * 调用方退回到「按屏幕比例滑动」，绝不因为探测失败就乱滑。
 */
object ListRegionDetector {

    private const val GRID_COLS = 24
    private const val GRID_ROWS = 40

    /** 判定「列表亮区」的灰度阈值（0..255）。 */
    private const val BRIGHT_THRESHOLD = 140

    /** 亮区至少占网格的这个比例才认为找到了列表。 */
    private const val MIN_BRIGHT_PERCENT = 15

    /** 列表高度至少占屏幕的这个比例（太矮可能是按钮条）。 */
    private const val MIN_HEIGHT_PERCENT = 25

    /** 检测到的可滚动区域（像素，屏幕坐标）。 */
    data class ListRegion(val topPx: Int, val bottomPx: Int) {
        init {
            require(bottomPx > topPx) { "列表区底边必须大于顶边：$topPx..$bottomPx" }
        }

        val heightPx: Int get() = bottomPx - topPx
    }

    /**
     * @return 列表区高度（像素）；无法判断返回 null
     */
    fun detectListHeightPx(bitmap: Bitmap): Int? = detectListRegion(bitmap)?.heightPx

    /**
     * @return 列表区（顶/底像素坐标）；无法判断返回 null
     */
    fun detectListRegion(bitmap: Bitmap): ListRegion? {
        if (bitmap.width <= 0 || bitmap.height <= 0) return null
        // 竖屏长图无法用左右留白判断列表范围，直接放弃。
        if (bitmap.width <= bitmap.height) return null

        var bright = 0
        var minRow = GRID_ROWS
        var maxRow = -1
        for (row in 0 until GRID_ROWS) {
            val y = (row * (bitmap.height - 1)) / (GRID_ROWS - 1)
            for (col in 0 until GRID_COLS) {
                val x = (col * (bitmap.width - 1)) / (GRID_COLS - 1)
                if (gray(bitmap.getPixel(x, y)) >= BRIGHT_THRESHOLD) {
                    bright++
                    if (row < minRow) minRow = row
                    if (row > maxRow) maxRow = row
                }
            }
        }
        if (maxRow < 0) return null
        val brightPercent = bright * 100 / (GRID_ROWS * GRID_COLS)
        if (brightPercent < MIN_BRIGHT_PERCENT) return null

        val top = (minRow * (bitmap.height - 1)) / (GRID_ROWS - 1)
        val bottom = (maxRow * (bitmap.height - 1)) / (GRID_ROWS - 1)
        val height = bottom - top
        if (height * 100 / bitmap.height < MIN_HEIGHT_PERCENT) return null
        return ListRegion(topPx = top, bottomPx = bottom)
    }

    private fun gray(pixel: Int): Int =
        (Color.red(pixel) * 77 + Color.green(pixel) * 150 + Color.blue(pixel) * 29) shr 8
}
