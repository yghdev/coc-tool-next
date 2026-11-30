package cococr.roster

import cococr.Geometry
import cococr.RgbImage
import cococr.RowGrid
import cococr.RowStrips

/**
 * 花名册页面的几何：浅色面板 → 绿色名次徽章行 → 名次条 + 名字条。
 *
 * 观察（不绑定分辨率，全部按面板比例）：
 * - 每行最左是彩色名次方块，颜色随段位/名次变化（绿、橙、红等）；
 * - 之后是头像（跳过），再往右是名字 + 职位（两行小字）；
 * - 行高由同一帧的徽章中位间距决定，不假定固定 6 行或固定像素。
 *
 * 只做像素统计，不联网、不依赖 Android。
 */
object RosterGeometry {

    /** 面板（闭区间；对外统一转成开区间用 [crop]）。 */
    data class Panel(val x0: Int, val y0: Int, val x1: Int, val y1: Int) {
        val width: Int get() = x1 - x0 + 1
        val height: Int get() = y1 - y0 + 1
    }

    /** 一行：纵向范围与帧内序号。 */
    data class Row(val index: Int, val top: Int, val bottom: Int)

    /** 名次条 / 名字条在面板宽度中的位置（比例，已用真机图校准）。 */
    private const val RANK_LEFT = 0.025f
    private const val RANK_RIGHT = 0.070f
    private const val NAME_LEFT = 0.210f
    private const val NAME_RIGHT = 0.490f

    /** 名次徽章不是固定绿色（随段位/名次会变橙、红等），用「高饱和彩色块」而不是单一色相。 */
    private const val COLOR_MIN_SATURATION = 40
    private const val COLOR_MIN_VALUE = 80

    private fun isSaturated(im: RgbImage, x: Int, y: Int): Boolean {
        val r = im.r(x, y)
        val g = im.g(x, y)
        val b = im.b(x, y)
        val hi = maxOf(r, g, b)
        val lo = minOf(r, g, b)
        return hi >= COLOR_MIN_VALUE && hi - lo >= COLOR_MIN_SATURATION
    }

    fun panel(im: RgbImage): Panel? {
        val box = Geometry.panelBox(im) ?: return null
        return Panel(box[0], box[1], box[2], box[3])
    }

    /**
     * 用左侧绿色名次徽章定位每一行。
     *
     * 返回空列表表示这一帧没有稳定行网格（介绍页、非常规主题、截图被截断）：
     * 调用方应跳过该帧，不能退回模板补行。
     */
    fun rows(im: RgbImage, panel: Panel): List<Row> {
        val left = panel.x0 + (panel.width * RANK_LEFT).toInt()
        val right = panel.x0 + (panel.width * RANK_RIGHT).toInt()
        if (right - left < 4) return emptyList()
        val w = right - left
        // 整行高亮（绿色底）会让名次列同样饱和，必须排除：同一 y 上若行中部也整片饱和，
        // 说明这是高亮行背景而不是名次徽章，否则会把整行当成一个超高徽章、把行中心拉偏。
        val midLeft = panel.x0 + (panel.width * 0.52f).toInt()
        val midRight = panel.x0 + (panel.width * 0.62f).toInt()
        val midWidth = (midRight - midLeft).coerceAtLeast(1)
        val mask = BooleanArray(panel.height)
        var count = 0
        for (yy in 0 until panel.height) {
            val y = panel.y0 + yy
            var colored = 0
            for (x in left until right) {
                if (isSaturated(im, x, y)) colored++
            }
            var midColored = 0
            for (x in midLeft until midRight) {
                if (isSaturated(im, x, y)) midColored++
            }
            val highlighted = midColored * 100 / midWidth >= 60
            val hit = !highlighted && colored * 100 / w >= 18
            mask[yy] = hit
            if (hit) count++
        }
        if (count < panel.height / 30) return emptyList()

        val runs = ArrayList<IntArray>()
        var start = -1
        for (i in 0..panel.height) {
            val on = i < panel.height && mask[i]
            if (on && start < 0) start = i
            if (!on && start >= 0) {
                runs += intArrayOf(start, i)
                start = -1
            }
        }
        if (runs.isEmpty()) return emptyList()
        // 合并徽章内部被白字打断的小缺口。
        val merged = ArrayList<IntArray>()
        merged += runs.first()
        for (k in 1 until runs.size) {
            val prev = merged.last()
            val cur = runs[k]
            if (cur[0] - prev[1] <= 30) prev[1] = cur[1] else merged += cur
        }
        val minH = (panel.height / 90).coerceAtLeast(5)
        val badges = merged.filter { it[1] - it[0] >= minH }
        if (badges.size < 3) return emptyList()
        // 同屏徽章高度应接近；顶部/底部被截断的半截徽章不参与行网格，
        // 否则会把半行裁出来送 OCR。阈值按本帧中位数计算，不依赖分辨率。
        val heights = badges.map { it[1] - it[0] }.sorted()
        val medianHeight = heights[heights.size / 2]
        val usable = badges
        if (usable.size < 3) return emptyList()

        // 与战报共用 RowGrid：严格剔除截断徽章、按行距铺网格。
        // 本函数的游程是面板内相对坐标，RowGrid 统一用原图绝对坐标，这里补回 panel.y0。
        val absolute = usable.map { intArrayOf(it[0] + panel.y0, it[1] + panel.y0) }
        val grid = RowGrid.fromRuns(absolute, im.height, intArrayOf(panel.x0, panel.y0, panel.x1, panel.y1))
        if (grid.rows.isEmpty()) return emptyList()
        // 与战报同一套黑边判定：贴到屏幕黑底上的条带是半行，宁可这帧少一行也不上传半截。
        return grid.rows
            .filterNot { RowStrips.edgeClipped(im, panel.x0, panel.x1 + 1, it.top, it.bottom) }
            .mapIndexed { index, row -> Row(index = index, top = row.top, bottom = row.bottom) }
    }

    /** 判断 [rows] 是否只是按面板均分出来的兜底网格（没有真正的绿色名次徽章）。 */
    fun isFallbackRows(panel: Panel, rows: List<Row>): Boolean {
        if (rows.isEmpty()) return true
        val fallback = fallbackRows(panel, rows.size)
        return rows.size == fallback.size && rows.zip(fallback).all { (a, b) ->
            a.top == b.top && a.bottom == b.bottom
        }
    }

    /** 没识别到绿色徽章时的兜底：按面板高度均分 6 行（花名册一屏 6 行）。 */
    fun fallbackRows(panel: Panel, count: Int = 6): List<Row> {
        val h = panel.height / count
        return (0 until count).map { i ->
            val top = panel.y0 + i * h
            val bottom = if (i == count - 1) panel.y1 + 1 else panel.y0 + (i + 1) * h
            Row(i, top, bottom)
        }
    }

    /** 名次条（绿色徽章 + 数字）。 */
    fun rankStrip(im: RgbImage, panel: Panel, row: Row): RgbImage =
        im.crop(
            panel.x0 + (panel.width * RANK_LEFT).toInt(),
            row.top,
            panel.x0 + (panel.width * RANK_RIGHT).toInt(),
            row.bottom,
        )

    /** 身份条：联赛/大本徽章 + 名字 + 职位，不含名次；只用于视觉去重。 */
    fun identityStrip(im: RgbImage, panel: Panel, row: Row): RgbImage =
        im.crop(
            panel.x0 + (panel.width * 0.070f).toInt(),
            row.top,
            panel.x0 + (panel.width * NAME_RIGHT).toInt(),
            row.bottom,
        )

    /** 名字条（名字 + 职位，跳过左侧头像与名字右侧的绿色聊天图标）。 */
    fun nameStrip(im: RgbImage, panel: Panel, row: Row): RgbImage {
        val strip = im.crop(
            panel.x0 + (panel.width * NAME_LEFT).toInt(),
            row.top,
            panel.x0 + (panel.width * NAME_RIGHT).toInt(),
            row.bottom,
        )
        return trimTrailingBackground(trimRightChatIcon(strip))
    }

    /**
     * 名字右侧有一块白色名牌底，固定右边界会留白条；长名字又会被截断。
     * 这里按「文字像素」找最右一列（深色描边/彩色字形），在其后留 6px 裁掉空白。
     * 整行绿色高亮时所有列都算“有墨”，直接返回原图，避免误裁。
     */
    private fun trimTrailingBackground(strip: RgbImage): RgbImage {
        val w = strip.width
        val h = strip.height
        if (w < 30 || h < 10) return strip
        val ink = BooleanArray(w)
        val yStart = h * 25 / 100
        val yEnd = (h * 78 / 100).coerceAtLeast(yStart + 1)
        for (x in 0 until w) {
            var count = 0
            for (y in yStart until yEnd) {
                val r = strip.r(x, y)
                val g = strip.g(x, y)
                val b = strip.b(x, y)
                val max = maxOf(r, g, b)
                val min = minOf(r, g, b)
                val gray = (r * 299 + g * 587 + b * 114) / 1000
                if (gray < 135 || (max - min > 45 && gray < 220)) count++
            }
            ink[x] = count * 100 / h >= 2
        }
        var right = -1
        for (x in w - 1 downTo 0) {
            if (ink[x]) { right = x; break }
        }
        if (right < 0 || right > w - 5) return strip
        return strip.crop(0, 0, (right + 6).coerceAtMost(w), h)
    }

    /**
     * 名字右侧有一个绿色聊天气泡图标，OCR 会把它读成「目」粘在名字后面。
     * 从右往左找一段绿色列（高约 10%~30% 的局部块），裁掉它；整行绿色高亮不做处理。
     */
    private fun trimRightChatIcon(strip: RgbImage): RgbImage {
        val w = strip.width
        val h = strip.height
        if (w < 40 || h < 20) return strip
        val greenCol = BooleanArray(w)
        for (x in 0 until w) {
            var green = 0
            for (y in 0 until h) {
                val r = strip.r(x, y)
                val g = strip.g(x, y)
                val b = strip.b(x, y)
                if (g > 110 && g > r + 15 && g > b + 15) green++
            }
            greenCol[x] = green * 100 / h >= 12
        }
        var end = -1
        var start = -1
        for (x in w - 1 downTo 0) {
            if (greenCol[x] && end < 0) end = x
            if (!greenCol[x] && end >= 0) { start = x + 1; break }
        }
        if (end < 0) return strip
        if (start < 0) start = 0
        val clusterWidth = end - start + 1
        if (clusterWidth > w * 35 / 100 || clusterWidth < w * 3 / 100) return strip
        val cut = (start - 3).coerceAtLeast(w * 25 / 100)
        return strip.crop(0, 0, cut, h)
    }

    /** 与战报一致的整行条带：面板整宽 + 固定行高，只用于上传 OCR。 */
    fun rowStrip(im: RgbImage, panel: Panel, row: Row): RgbImage =
        im.crop(panel.x0, row.top, panel.x1 + 1, row.bottom)

    /** 一个格子 = 名次条 + 名字条，横向拼接。 */
    fun cell(im: RgbImage, panel: Panel, row: Row, gap: Int = 10): RgbImage =
        RosterImages.composeHorizontal(
            listOf(rankStrip(im, panel, row), nameStrip(im, panel, row)),
            gap = gap,
            background = WHITE,
        )

    /** A 路线：面板左侧 45%（名次 + 名字 + 职位），纵向从第一行到最后一行。 */
    fun listCrop(im: RgbImage, panel: Panel, rows: List<Row>): RgbImage {
        val top = rows.firstOrNull()?.top ?: panel.y0
        val bottom = rows.lastOrNull()?.bottom ?: (panel.y1 + 1)
        return im.crop(
            panel.x0,
            top.coerceAtLeast(panel.y0),
            panel.x0 + (panel.width * 0.45f).toInt(),
            bottom.coerceAtMost(panel.y1 + 1),
        )
    }

    const val WHITE: Int = -0x1 // 0xFFFFFFFF
}