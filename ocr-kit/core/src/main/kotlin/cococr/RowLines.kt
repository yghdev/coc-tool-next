package cococr

import kotlin.math.max
import kotlin.math.min

/**
 * 一帧的行分隔线扫描结果。
 *
 * [separators] 为原图绝对 y；[selfPitch] 为本帧自算行距，分隔线不足
 * [RowLines.MIN_LINES_FOR_SELF_PITCH] 条时为 0（此时不可信，要用批次共识行距）。
 */
data class FrameLines(val separators: List<Int>, val selfPitch: Double)

/** 一条按线条切出的行：top/bottom 为原图绝对 y（bottom 开区间）。 */
data class LineRow(val top: Int, val bottom: Int)

/**
 * 一帧的切行结果。
 *
 * 三种结局各自记数，保证「区间总数 = 行数 + 剔除数」，任何一行都不会无声消失：
 * - [rows]：完整成员行，会上传；
 * - [rejectedByHeight]：高度不像一整行（表头带、半行、按钮条）；
 * - [rejectedByGold]：右侧没有金色总星底板，不是成员行。
 */
data class LineCropResult(
    val rows: List<LineRow>,
    val rejectedByHeight: Int,
    val rejectedByGold: Int,
    val usedPitch: Double,
    val separators: List<Int>,
) {
    /** 参与判定的相邻分隔线区间总数。 */
    val intervals: Int get() = rows.size + rejectedByHeight + rejectedByGold
}

/**
 * 按**行分隔线**定位成员行（PRD FR-7.7 修订）。
 *
 * 为什么换掉金色徽章锚点：徽章是「0 星 · 未使用」行没有的元素，用徽章定裁剪区上下边界时，
 * 首/末行没有徽章就整行落在裁剪区外，连条带都不会生成；徽章游程粘连时还会被判成「不干净」
 * 而不支撑任何网格位。真机上「35 行只剩 34 行、溯源图第 6 行缺失」就是这么来的。
 *
 * 线条判据只看「这一行是不是横向均匀、且比上下邻域暗」——成员卡片之间的缝隙天然满足，
 * 与星数、名次、颜色都无关，所以 0 星行、未使用行、名字很长的行都不会漏。
 *
 * 所有阈值都按面板高度或行距归一化，不含绝对像素常量，换分辨率不用改参数。
 */
object RowLines {

    /** 自算行距至少需要这么多条分隔线，否则用批次共识行距。 */
    const val MIN_LINES_FOR_SELF_PITCH = 4

    /**
     * 一整行的高度范围（相对行距）。
     *
     * 实测真机一整行在 0.86–1.03 之间（首行常因顶部留白略矮），表头带与「成员 50/50」
     * 分隔带在 0.63–0.70，两行合并的区间在 1.8 以上。取 0.80–1.10 把两侧都挡在外面。
     */
    const val MIN_PITCH_RATIO = 0.80
    const val MAX_PITCH_RATIO = 1.10

    /** 成员行右侧金色总星底板的最低占比；假行为 0。 */
    const val GOLD_MIN_FRACTION = 0.05

    /** 缝隙判据：行内横向标准差上限（文字行远高于此值）。 */
    private const val UNIFORM_STD = 20.0

    /**
     * 「像一条缝」的横向标准差上限。
     *
     * 实测真缝 4–7，行内文字区 38–50，两侧相差一个量级；取 12 两边都留足余量。
     */
    private const val GAP_STD_LIMIT = 12.0

    /** 缝隙判据：比上下邻域暗多少才算一条缝。 */
    private const val SCORE_MIN = 8.0

    /** 列方向抽样上限：只看这些列就足以判断「整行是否均匀」，避免逐像素扫全宽。 */
    private const val SAMPLE_COLUMNS = 400

    /** 归一化基准：真机 2388×1080 素材上面板高 1009，其余阈值按比例缩放。 */
    private const val REFERENCE_PANEL_HEIGHT = 1009

    /** 金色总星底板的取样区间（面板宽度比例）。 */
    private const val GOLD_LEFT_RATIO = 0.93
    private const val GOLD_RIGHT_RATIO = 0.99

    /** 扫描一帧的行分隔线。box 为浅色面板（[Geometry.panelBox] 的结果）。 */
    fun scan(im: RgbImage, box: IntArray): FrameLines {
        val x0 = box[0]
        val y0 = box[1]
        val x1 = box[2]
        val y1 = box[3]
        val width = x1 - x0 + 1
        val height = y1 - y0 + 1
        if (width < 100 || height < 40) return FrameLines(emptyList(), 0.0)

        val step = max(1, width / SAMPLE_COLUMNS)
        val columns = ((width - 16) / step).coerceAtLeast(1)
        val mean = DoubleArray(height)
        val std = DoubleArray(height)
        val values = DoubleArray(columns)
        for (row in 0 until height) {
            val y = y0 + row
            var sum = 0.0
            for (c in 0 until columns) {
                val v = im.gray(x0 + 8 + c * step, y).toDouble()
                values[c] = v
                sum += v
            }
            val m = sum / columns
            var acc = 0.0
            for (c in 0 until columns) {
                val d = values[c] - m
                acc += d * d
            }
            mean[row] = m
            std[row] = kotlin.math.sqrt(acc / columns)
        }

        // 缝隙 = 横向极均匀 + 比上下邻域暗。滑动均值窗口按面板高度归一化。
        val window = max(11, (51 * height / REFERENCE_PANEL_HEIGHT) or 1)
        val local = DoubleArray(height)
        for (row in 0 until height) {
            var sum = 0.0
            var count = 0
            for (k in -window / 2..window / 2) {
                val y = row + k
                if (y < 0 || y >= height) continue
                sum += mean[y]
                count++
            }
            local[row] = if (count == 0) 0.0 else sum / count
        }
        val score = DoubleArray(height) { row ->
            if (std[row] < UNIFORM_STD) max(0.0, local[row] - mean[row]) else 0.0
        }

        val tolerance = max(3, 5 * height / REFERENCE_PANEL_HEIGHT)
        val minGap = max(40, 80 * height / REFERENCE_PANEL_HEIGHT)
        val candidates = ArrayList<Int>()
        for (row in 0 until height) if (score[row] > SCORE_MIN) candidates.add(row)
        if (candidates.isEmpty()) return FrameLines(emptyList(), 0.0)

        // 同一道缝的连续行合成一个峰，取分数最高的那一行。
        val peaks = ArrayList<Int>()
        var groupStart = candidates[0]
        var groupEnd = candidates[0]
        fun flush() {
            var best = groupStart
            for (row in groupStart..groupEnd) if (score[row] > score[best]) best = row
            peaks.add(best)
        }
        for (i in 1 until candidates.size) {
            val row = candidates[i]
            if (row - groupEnd <= tolerance) {
                groupEnd = row
            } else {
                flush()
                groupStart = row
                groupEnd = row
            }
        }
        flush()

        // 距离过近的两条线只保留更强的一条。
        val separators = ArrayList<Int>()
        for (peak in peaks) {
            if (separators.isNotEmpty() && peak - separators.last() < minGap) {
                if (score[peak] > score[separators.last()]) separators[separators.size - 1] = peak
            } else {
                separators.add(peak)
            }
        }
        return FrameLines(separators.map { it + y0 }, selfPitch(separators))
    }

    /** 本帧自算行距：相邻分隔线间距的中位数；线太少时返回 0 表示不可信。 */
    fun selfPitch(separators: List<Int>): Double {
        if (separators.size < MIN_LINES_FOR_SELF_PITCH) return 0.0
        val gaps = separators.zipWithNext { a, b -> (b - a).toDouble() }.sorted()
        return Geometry.median(gaps)
    }

    /**
     * 批次共识行距：优先取各帧自算行距的中位数，不足时退回全部间距的中位数。
     *
     * 为什么需要共识：列表顶部那一帧常被部落信息面板、按钮条、「成员 50/50」分隔带干扰，
     * 自算行距会偏小（实测 71 vs 真实 87），据此切行会把按钮条和分隔带当成成员行。
     */
    fun consensusPitch(scans: List<FrameLines>): Double {
        val trusted = scans.map { it.selfPitch }.filter { it > 0.0 }.sorted()
        if (trusted.isNotEmpty()) return Geometry.median(trusted)
        val gaps = scans.flatMap { scan ->
            scan.separators.zipWithNext { a, b -> (b - a).toDouble() }
        }.sorted()
        return if (gaps.isEmpty()) 0.0 else Geometry.median(gaps)
    }

    /** 右侧金色总星底板在 [top, bottom) 内的占比；成员行恒 ≥0.11，非成员行是 0。 */
    fun goldFraction(im: RgbImage, box: IntArray, top: Int, bottom: Int, pitch: Double): Double {
        val x0 = box[0]
        val x1 = box[2]
        val width = x1 - x0 + 1
        val left = x0 + (width * GOLD_LEFT_RATIO).toInt()
        val right = min(x1, x0 + (width * GOLD_RIGHT_RATIO).toInt())
        val inset = max(2, (pitch * 0.05).toInt())
        val from = max(top + inset, 0)
        val to = min(bottom - inset, im.height)
        if (right <= left || to <= from) return 0.0
        var gold = 0
        var total = 0
        for (y in from until to) {
            for (x in left until right) {
                val p = im.pixel(x, y)
                val r = (p shr 16) and 0xFF
                val g = (p shr 8) and 0xFF
                val b = p and 0xFF
                if (r > 175 && g > 140 && b < 150) gold++
                total++
            }
        }
        return if (total == 0) 0.0 else gold.toDouble() / total
    }

    /**
     * 按相邻分隔线切行。
     *
     * 高度不像一整行 → 记 [LineCropResult.rejectedByHeight]；右侧没有金色底板 →
     * 记 [LineCropResult.rejectedByGold]。两者都不静默丢弃，供上层对账。
     *
     * @param pitch 批次共识行距；≤0 时无法判定，返回空结果由调用方退回旧路径
     * @param gate 成员行门控（战报 = 右侧金色总星底板，花名册 = 左侧名次徽章）；
     *   null 时用战报的金色底板判据
     */
    fun crop(
        im: RgbImage,
        box: IntArray,
        lines: FrameLines,
        pitch: Double,
        gate: ((Int, Int) -> Boolean)? = null,
    ): LineCropResult {
        if (pitch <= 0.0 || lines.separators.size < 2) {
            return LineCropResult(emptyList(), 0, 0, pitch, lines.separators)
        }
        val separators = withPanelEdges(im, lines.separators, box, pitch)
        val rows = ArrayList<LineRow>()
        var byHeight = 0
        var byGold = 0
        for (i in 0 until separators.size - 1) {
            val top = separators[i]
            val bottom = separators[i + 1]
            val height = bottom - top
            val ratio = height / pitch
            if (ratio < MIN_PITCH_RATIO || ratio > MAX_PITCH_RATIO) {
                byHeight++
                continue
            }
            val keep = gate?.invoke(top, bottom)
                ?: (goldFraction(im, box, top, bottom, pitch) >= GOLD_MIN_FRACTION)
            if (!keep) {
                byGold++
                continue
            }
            rows.add(LineRow(top, bottom))
        }
        return LineCropResult(rows, byHeight, byGold, pitch, separators)
    }

    /**
     * 首/末行的外边界常常不是「缝」，而是列表区域的上下边缘本身。
     *
     * 面板边缘到最近一条分隔线的距离落在 0.80–1.10 倍行距时，说明那里正好是一整行
     * （真机实测 117px / 131px = 0.89），把边缘也算作一条线，这一行才切得出来；
     * 距离更近是只露一半的残缺行（不补，交给相邻帧），更远则是表头 / 按钮区（不是成员行）。
     */
    private fun withPanelEdges(im: RgbImage, separators: List<Int>, box: IntArray, pitch: Double): List<Int> {
        val lines = separators.toMutableList()
        val top = box[1]
        val bottom = box[3]
        val last = lines.last()
        if (last < bottom) {
            val gap = bottom - last
            if (gap >= MIN_PITCH_RATIO * pitch && gap <= MAX_PITCH_RATIO * pitch) lines.add(bottom)
        }
        val first = lines.first()
        if (first > top) {
            val edge = snapToGap(im, box, top, first)
            val gap = first - edge
            if (gap >= MIN_PITCH_RATIO * pitch && gap <= MAX_PITCH_RATIO * pitch) lines.add(0, edge)
        }
        return lines
    }

    /**
     * 把「面板顶」这条候选边界吸附到真正的缝上。
     *
     * 为什么需要：面板顶不一定是行上沿。游戏在列表上盖了一条吸顶的「进攻/防守」切换条
     * （真机实测 y≈157..236），面板顶却落在它内部（实测 206）。于是首行区间只有
     * 329−206 = 123px ≈ 0.95× 行距，恰好落在 0.80–1.10 的容差里被当成「一整行」，
     * 而它的名字上半截与第 1 次进攻整行都被切换条遮着——上传出去就是缺字段的残行。
     *
     * 判据复用分隔线那套：真缝横向极均匀（实测 std 4–7），行内文字区 std 38–50。
     * 边界本身不像缝时向下找第一条像缝的行；找不到就返回 [first]，让调用方算出 0 间距、
     * 不把这条边界当成行边界（宁可少切一行，也不上传残行）。
     */
    private fun snapToGap(im: RgbImage, box: IntArray, top: Int, first: Int): Int {
        if (gapLike(im, box, top)) return top
        for (y in top + 1 until first) {
            if (gapLike(im, box, y)) return y
        }
        return first
    }

    /** 该行是否「像一条缝」：横向采样标准差足够小。 */
    private fun gapLike(im: RgbImage, box: IntArray, y: Int): Boolean {
        val x0 = box[0]
        val x1 = box[2]
        val width = x1 - x0 + 1
        if (width < 100) return false
        val step = max(1, width / SAMPLE_COLUMNS)
        val columns = ((width - 16) / step).coerceAtLeast(1)
        var total = 0.0
        var rows = 0
        for (yy in y - 2..y + 2) {
            if (yy < 0 || yy >= im.height) continue
            var sum = 0.0
            for (c in 0 until columns) sum += im.gray(x0 + 8 + c * step, yy).toDouble()
            val mean = sum / columns
            var acc = 0.0
            for (c in 0 until columns) {
                val d = im.gray(x0 + 8 + c * step, yy).toDouble() - mean
                acc += d * d
            }
            total += kotlin.math.sqrt(acc / columns)
            rows++
        }
        if (rows == 0) return false
        return total / rows < GAP_STD_LIMIT
    }
}
