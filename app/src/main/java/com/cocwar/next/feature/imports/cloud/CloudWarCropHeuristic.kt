package com.cocwar.next.feature.imports.cloud

import android.graphics.Bitmap
import android.graphics.Color
import kotlin.math.max
import kotlin.math.min

/**
 * COC 截图表格区域启发式裁剪（M4）。
 *
 * 思路（只做保守裁剪，宁可不裁也不裁掉姓名/星数）：
 * 1. **竖屏直接放弃**：手机竖屏截图往往是全屏纵向长图，表格区无法用左右留白判断，
 *    回退整图（PRD M4「检测失败/竖屏回退整图」）；
 * 2. 在缩小网格上采样亮度：游戏背景是深色，表格/文字是浅色，亮区包围盒即表格区；
 * 3. 亮区必须在合理范围内、且裁剪后确实能去掉一部分画面（否则回退整图）；
 * 4. 包围盒外再留安全边距（水平 2% 宽、垂直 3% 高），确保姓名、星数、页签边缘不被切掉。
 *
 * 纯 Bitmap 读取 + 整数运算，Robolectric 可用合成图直接验证。
 */
object CloudWarCropHeuristic {

    /** 裁剪矩形（像素，右/下为开区间）。 */
    data class CropRect(
        val left: Int,
        val top: Int,
        val right: Int,
        val bottom: Int,
    ) {
        init {
            require(left >= 0 && top >= 0 && right > left && bottom > top) { "裁剪矩形非法：$this" }
        }

        val width: Int get() = right - left
        val height: Int get() = bottom - top
    }

    /** 采样网格列/行数（足够判断包围盒，又不至于读太多像素）。 */
    private const val GRID_COLS = 48
    private const val GRID_ROWS = 32

    /** 判定「表格亮区」的灰度阈值（0..255）：游戏深色背景通常 < 90。 */
    private const val BRIGHT_THRESHOLD = 140

    /** 亮区至少占网格的百分比，低于此值认为不是战报表格截图。 */
    private const val MIN_BRIGHT_PERCENT = 8

    /** 裁剪后宽/高至少占原图的比例，太窄说明检测到的是异常高光。 */
    private const val MIN_SIZE_PERCENT = 30

    /** 裁剪必须至少去掉 3% 的面积，否则不值得重编码（直接回退整图）。 */
    private const val MIN_REMOVED_PERCENT = 3

    /** 安全边距：水平 2% 宽、垂直 3% 高（保证姓名/星数不被切）。 */
    private const val HORIZONTAL_MARGIN_PERCENT = 2
    private const val VERTICAL_MARGIN_PERCENT = 3

    /**
     * 检测表格区域；返回 null 表示**不裁剪**（竖屏、不是表格截图、检测失败或裁剪收益太小）。
     */
    fun detect(bitmap: Bitmap): CropRect? {
        val width = bitmap.width
        val height = bitmap.height
        if (width <= 0 || height <= 0) return null
        // 竖屏/方图：无法用左右背景判断表格区，直接回退整图。
        if (width <= height) return null

        var brightCount = 0
        var minCol = GRID_COLS
        var maxCol = -1
        var minRow = GRID_ROWS
        var maxRow = -1
        for (row in 0 until GRID_ROWS) {
            val y = (row * (height - 1)) / (GRID_ROWS - 1)
            for (col in 0 until GRID_COLS) {
                val x = (col * (width - 1)) / (GRID_COLS - 1)
                if (isBright(bitmap.getPixel(x, y))) {
                    brightCount++
                    minCol = min(minCol, col)
                    maxCol = max(maxCol, col)
                    minRow = min(minRow, row)
                    maxRow = max(maxRow, row)
                }
            }
        }
        val gridTotal = GRID_COLS * GRID_ROWS
        if (brightCount * 100 < gridTotal * MIN_BRIGHT_PERCENT) return null
        if (maxCol < 0 || maxRow < 0) return null

        // 整屏都亮 = 表格已经铺满，不需要裁；裁剪反而会切内容。
        val fillsScreen = minCol <= 0 && maxCol >= GRID_COLS - 1 && minRow <= 0 && maxRow >= GRID_ROWS - 1
        if (fillsScreen) return null

        val horizontalMargin = max(1, width * HORIZONTAL_MARGIN_PERCENT / 100)
        val verticalMargin = max(1, height * VERTICAL_MARGIN_PERCENT / 100)
        val left = ((minCol * width) / GRID_COLS - horizontalMargin).coerceAtLeast(0)
        val top = ((minRow * height) / GRID_ROWS - verticalMargin).coerceAtLeast(0)
        val right = (((maxCol + 1) * width) / GRID_COLS + horizontalMargin).coerceAtMost(width)
        val bottom = (((maxRow + 1) * height) / GRID_ROWS + verticalMargin).coerceAtMost(height)

        val rect = CropRect(left = left, top = top, right = right, bottom = bottom)
        if (rect.width * 100 < width * MIN_SIZE_PERCENT) return null
        if (rect.height * 100 < height * MIN_SIZE_PERCENT) return null

        val keptArea = rect.width.toLong() * rect.height.toLong()
        val totalArea = width.toLong() * height.toLong()
        val removedPercent = 100 - (keptArea * 100 / totalArea)
        if (removedPercent < MIN_REMOVED_PERCENT) return null
        return rect
    }

    /** 按检测结果裁剪；[CropRect] 由 [detect] 保证合法性。 */
    fun crop(bitmap: Bitmap, rect: CropRect): Bitmap =
        Bitmap.createBitmap(bitmap, rect.left, rect.top, rect.width, rect.height)

    private fun isBright(color: Int): Boolean {
        val brightness = (
            Color.red(color) * 299 +
                Color.green(color) * 587 +
                Color.blue(color) * 114
            ) / 1000
        return brightness >= BRIGHT_THRESHOLD
    }
}
