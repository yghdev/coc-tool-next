package cococr.roster

import cococr.Geometry
import cococr.RgbImage
import cococr.RowGrid
import cococr.RowLines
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
     * 用**行分隔线**定位每一行，用左侧名次徽章做成员行门控（PRD FR-7.7 修订，与战报同源）。
     *
     * 为什么不再拿徽章当行锚点：徽章是「0 星 / 高亮行 / 不同段位色」会变形的元素，
     * 拿它铺网格时首/末行容易被判成截断而整行丢掉——战报真机就是这么把 35 行导成 34 行的。
     * 线条只看「横向均匀且比邻域暗」，与徽章颜色、名字长短无关；徽章只回答「这段是不是成员行」。
     *
     * 返回空列表表示这一帧没有稳定行网格（介绍页、非常规主题、截图被截断）：
     * 调用方应跳过该帧，不能退回模板补行。
     */
    fun rows(im: RgbImage, panel: Panel, pitch: Double = 0.0): List<Row> {
        val box = intArrayOf(panel.x0, panel.y0, panel.x1, panel.y1)
        val lines = RowLines.scan(im, box)
        val used = if (pitch > 0) pitch else lines.selfPitch
        if (used > 0) {
            val res = RowLines.crop(im, box, lines, used) { top, bottom -> hasRankBadge(im, panel, top, bottom) }
            if (res.rows.size >= MIN_LINE_ROWS) {
                // 与战报同一套黑边判定：贴到屏幕黑底上的条带是半行，宁可这帧少一行也不上传半截。
                return res.rows
                    .filterNot { RowStrips.edgeClipped(im, panel.x0, panel.x1 + 1, it.top, it.bottom) }
                    .mapIndexed { index, row -> Row(index = index, top = row.top, bottom = row.bottom) }
            }
        }
        return badgeRows(im, panel)
    }

    /**
     * 兜底：线条切不出稳定网格时（合成图、旧主题），退回左侧名次徽章铺网格。
     *
     * 这条路径对「首/末行徽章被截断」敏感，所以只在主路径失效时使用。
     */
    private fun badgeRows(im: RgbImage, panel: Panel): List<Row> {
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
        // 与战报共用 RowGrid：严格剔除截断徽章、按行距铺网格。
        // 本函数的游程是面板内相对坐标，RowGrid 统一用原图绝对坐标，这里补回 panel.y0。
        val absolute = badges.map { intArrayOf(it[0] + panel.y0, it[1] + panel.y0) }
        val grid = RowGrid.fromRuns(absolute, im.height, intArrayOf(panel.x0, panel.y0, panel.x1, panel.y1))
        if (grid.rows.isEmpty()) return emptyList()
        // 与战报同一套黑边判定：贴到屏幕黑底上的条带是半行，宁可这帧少一行也不上传半截。
        return grid.rows
            .filterNot { RowStrips.edgeClipped(im, panel.x0, panel.x1 + 1, it.top, it.bottom) }
            .mapIndexed { index, row -> Row(index = index, top = row.top, bottom = row.bottom) }
    }


    /** 一帧至少这么多行才算稳定网格；低于此值多半是介绍页或非列表界面。 */
    private const val MIN_LINE_ROWS = 3

    /**
     * 批次共识行距：各帧自算行距的中位数。
     *
     * 单帧自算行距会被列表顶部那帧的按钮条、「成员 50/50」分隔带带偏（实测 71 vs 真实 87），
     * 整批复用同一个值才稳。没有可信帧时返回 0，调用方退回各帧自算。
     */
    fun consensusPitch(images: List<RgbImage>): Double {
        val pitches = images.mapNotNull { im ->
            val panel = panel(im) ?: return@mapNotNull null
            val lines = RowLines.scan(im, intArrayOf(panel.x0, panel.y0, panel.x1, panel.y1))
            lines.selfPitch.takeIf { it > 0 }
        }.sorted()
        return if (pitches.isEmpty()) 0.0 else pitches[pitches.size / 2]
    }

    /**
     * 这段纵向区间里有没有名次徽章：左侧名次列中「高饱和彩色」像素占比 ≥ 12%。
     *
     * 成员行恒有徽章；表头带、「成员 50/50」分隔带与按钮条没有。整行高亮时名次列也会饱和，
     * 但高亮行本身就是成员行，不构成误判。
     */
    fun hasRankBadge(im: RgbImage, panel: Panel, top: Int, bottom: Int): Boolean {
        val left = panel.x0 + (panel.width * RANK_LEFT).toInt()
        val right = panel.x0 + (panel.width * RANK_RIGHT).toInt()
        if (right - left < 4) return false
        var colored = 0
        var total = 0
        for (y in maxOf(top, panel.y0) until minOf(bottom, panel.y1 + 1)) {
            for (x in left until right) {
                if (isSaturated(im, x, y)) colored++
                total++
            }
        }
        return total > 0 && colored * 100 >= total * 12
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