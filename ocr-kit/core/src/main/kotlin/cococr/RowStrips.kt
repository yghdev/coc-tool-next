package cococr

/** 一条成员行条带：index 为帧内 0-based 行序，top/bottom 为原图 y 范围（bottom 开区间）。 */
data class RowStrip(val index: Int, val top: Int, val bottom: Int, val image: RgbImage)

/** 切块结果：strips 只含完整行；skippedIncomplete 为被剔除的残缺行数。 */
data class RowCropResult(val strips: List<RowStrip>, val skippedIncomplete: Int)

/**
 * 按行切块几何：在整帧截图上定位每一条成员行，裁成固定高度条带。
 *
 * 行锚点优先用右侧金色总星徽章的行游程（战报每行一个徽章）；徽章不可用时退回文本行带 /
 * 按 rowCount 均分。只做几何与完整性判断，不做业务校验。
 *
 * 完整性（只剔除被截断的行，不上传）：
 * - 条带超出图像上下边界（滚动截屏的首/末行只露出一半）；
 * - 条带超出浅色面板（行在面板外的深色背景上就是半行）。
 *
 * 字段缺失（名字/进攻/星数读不出）不是截断，**不在这里剔除**：由 [RowJson] 记成缺失字段，
 * 后续跨帧合并时再用其他帧补；否则会把整行弄丢。
 */
object RowStrips {

    /** 条带高度；与 ocr-train 的 build_strips.py 一致（1536×130）。 */
    const val HEIGHT: Int = 130

    /** 判黑边的边缘带高度（像素）。 */
    private const val BAND = 6

    /** 边缘带里暗像素占比达到多少算「压在黑边上」。 */
    private const val CLIP_RATIO = 0.6

    /**
     * @param region 整帧裁剪区域（[x0, top, x1, bot] 闭区间）；null 时内部调用 cropRegion
     * @param rowCountHint cropRegion 给出的行数提示，仅在徽章/行带不可用时均分
     */
    fun cropRows(
        im: RgbImage,
        region: IntArray? = null,
        rowCountHint: Int = 0,
    ): RowCropResult {
        val box = region ?: Geometry.cropRegion(im)?.first ?: return RowCropResult(emptyList(), 0)
        val x0 = box[0]
        val x1 = box[2]
        if (x1 - x0 < 100) return RowCropResult(emptyList(), 0)

        val panel = Geometry.panelBox(im)
        // 行条带必须完全落在浅色面板内：面板外的深色背景是表格上下边界，条带压到那里就是半行。
        val inner = if (panel == null) {
            box
        } else {
            intArrayOf(
                maxOf(box[0], panel[0]),
                maxOf(box[1], panel[1]),
                minOf(box[2], panel[2]),
                minOf(box[3], panel[3]),
            )
        }
        val badgeRows = panel?.let { Geometry.badgeRows(im, it)?.second }.orEmpty()
        // 有徽章就只按徽章网格切：文本行带会把行内的两行文字当成两行，
        // 产生半行/重复行，与「严格剔除不完整行」相冲突。
        if (badgeRows.isNotEmpty()) return fromBadges(im, box, inner, badgeRows)

        val bands = Geometry.rowBands(im, x0 = x0 + 20, x1 = x1 - 20, minH = 40)
        return if (rowCountHint > 0 && bands.size == rowCountHint) {
            fromBands(im, box, inner, bands)
        } else {
            fromEvenSplit(im, box, inner, rowCountHint)
        }
    }

    private fun fromBadges(im: RgbImage, box: IntArray, inner: IntArray, runs: List<IntArray>): RowCropResult {
        // 与花名册共用同一套严格行网格：拆合并游程、剔除截断行、按行距插值补漏。
        val grid = RowGrid.fromRuns(runs, im.height, inner, HEIGHT)
        val strips = grid.rows.map { row ->
            RowStrip(row.index, row.top, row.bottom, im.crop(box[0], row.top, box[2] - 1, row.bottom - 1))
        }
        return RowCropResult(strips, grid.skippedIncomplete)
    }

    private fun fromBands(im: RgbImage, box: IntArray, inner: IntArray, bands: List<IntArray>): RowCropResult {
        val visible = bands.filter { it[1] > inner[1] && it[0] < inner[3] }
        var skipped = bands.size - visible.size
        val strips = ArrayList<RowStrip>()
        visible.forEachIndexed { index, band ->
            val center = (band[0] + band[1]) / 2.0
            val bounds = boundsOf(im, inner, box[0], box[2], center, HEIGHT)
            if (bounds == null) {
                skipped++
                return@forEachIndexed
            }
            val (top, bottom) = bounds
            strips.add(RowStrip(index, top, bottom, im.crop(box[0], top, box[2] - 1, bottom - 1)))
        }
        return RowCropResult(strips, skipped)
    }

    private fun fromEvenSplit(im: RgbImage, box: IntArray, inner: IntArray, rowCount: Int): RowCropResult {
        if (rowCount <= 0) return RowCropResult(emptyList(), 0)
        val rowHeight = (inner[3] - inner[1] + 1).toDouble() / rowCount
        var skipped = 0
        val strips = ArrayList<RowStrip>()
        for (index in 0 until rowCount) {
            val center = inner[1] + rowHeight * (index + 0.5)
            val bounds = boundsOf(im, inner, box[0], box[2], center, HEIGHT)
            if (bounds == null) {
                skipped++
                continue
            }
            val (top, bottom) = bounds
            strips.add(RowStrip(index, top, bottom, im.crop(box[0], top, box[2] - 1, bottom - 1)))
        }
        return RowCropResult(strips, skipped)
    }

    /** 完整行必须满足：130px 条带完全落在图像内、不越过浅色面板、上下边不是屏幕黑边。 */
    private fun boundsOf(im: RgbImage, inner: IntArray, x0: Int, x1: Int, center: Double, height: Int): Pair<Int, Int>? {
        val top = Geometry.pround(center - height / 2.0)
        val bottom = top + height
        // 边缘留 4px：贴到图像上下边的条带通常是半行（shot_04/07 的最后一行）。
        if (top < 4 || bottom > im.height - 4) return null
        if (top < inner[1] - 2 || bottom > inner[3] + 2) return null
        // 面板检测会把屏幕底部当面板：条带贴到黑边说明这行只露了一半，同样剔除。
        if (edgeClipped(im, x0, x1, top, bottom)) return null
        return top to bottom
    }

    /**
     * 条带上下边是否压在屏幕黑边上。
     *
     * 滚动截屏的最后一行常常只露一半，剩下的部分被系统导航栏的黑底取代；
     * 面板检测把黑边也算进面板，几何上「合法」，只能靠像素判断。
     */
    fun edgeClipped(im: RgbImage, x0: Int, x1: Int, top: Int, bottom: Int): Boolean {
        val left = x0 + (x1 - x0) / 10
        val right = x1 - (x1 - x0) / 10
        if (right - left < 8) return false
        return darkFraction(im, left, right, top, top + BAND) >= CLIP_RATIO ||
            darkFraction(im, left, right, bottom - BAND, bottom) >= CLIP_RATIO
    }

    private fun darkFraction(im: RgbImage, left: Int, right: Int, from: Int, to: Int): Double {
        var dark = 0
        var total = 0
        for (y in from until to) {
            for (x in left until right) {
                val p = im.pixel(x, y)
                val lum = (((p shr 16) and 0xFF) * 299 + ((p shr 8) and 0xFF) * 587 + (p and 0xFF) * 114) / 1000
                if (lum < 110) dark++
                total++
            }
        }
        return if (total == 0) 0.0 else dark.toDouble() / total
    }
}