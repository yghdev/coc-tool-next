package cococr

/** 一行在整帧中的纵向范围（bottom 开区间）与帧内序号。 */
data class GridRow(val index: Int, val top: Int, val bottom: Int)

/** 行网格结果：rows 只含完整行；skippedIncomplete 为被严格剔除的行数。 */
data class GridResult(val rows: List<GridRow>, val skippedIncomplete: Int)

/**
 * 花名册与战报共用的行网格：给定「行锚点」游程，铺出固定高度的完整行条带。
 *
 * 锚点由调用方提供（战报是右侧金色总星徽章，花名册是左侧彩色名次徽章），
 * **游程坐标必须与原图一致（绝对 y）**，这里只做几何与完整性：
 * - 行距只取「高度接近中位数」的干净游程计算，两行合并的游程不参与，避免把行距拉偏；
 * - 只有干净游程能支撑网格位；被截断的半截游程、两行合并的游程一律不支撑；
 * - 网格位取「首个到末个被支撑位」之间，中间偶尔漏检的锚点按行距补齐；
 * - 条带必须完全落在图像与整表区域内，且锚点要完整落在条带内（留安全边距），否则算不完整并严格剔除。
 */
object RowGrid {
    const val HEIGHT: Int = 130
    private const val EDGE_MARGIN = 4
    private const val CLEAN_MIN = 0.9
    private const val CLEAN_MAX = 1.1

    fun fromRuns(
        anchorRuns: List<IntArray>,
        imageHeight: Int,
        box: IntArray,
        height: Int = HEIGHT,
        minCleanRuns: Int = 3,
    ): GridResult {
        if (anchorRuns.isEmpty()) return GridResult(emptyList(), 0)
        val minHeight = (height / 6).coerceAtLeast(5)
        val runs = anchorRuns.filter { it[1] - it[0] >= minHeight }
        if (runs.isEmpty()) return GridResult(emptyList(), anchorRuns.size)
        val median = Geometry.median(runs.map { (it[1] - it[0]).toDouble() })
        if (median <= 0.0) return GridResult(emptyList(), anchorRuns.size)
        val clean = runs.filter {
            val h = (it[1] - it[0]).toDouble()
            h >= median * CLEAN_MIN && h <= median * CLEAN_MAX
        }
        // 干净锚点太少说明这一帧根本不是成员列表（介绍页/详情页），不铺网格。
        if (clean.size < minCleanRuns) return GridResult(emptyList(), anchorRuns.size)
        val centers = clean.map { (it[0] + it[1]) / 2.0 }
        val pitch = if (centers.size > 1) {
            Geometry.median(centers.zipWithNext { a, b -> b - a })
        } else {
            height.toDouble()
        }
        if (pitch < height * 0.8) return GridResult(emptyList(), anchorRuns.size)
        val base = centers.first()
        val kMin = Math.floor((box[1] - base) / pitch).toInt() - 1
        val kMax = Math.ceil((box[3] - base) / pitch).toInt() + 1
        val supported = ArrayList<Boolean>()
        val slotCenters = ArrayList<Double>()
        for (k in kMin..kMax) {
            val center = base + k * pitch
            if (center < box[1] || center > box[3]) continue
            slotCenters.add(center)
            supported.add(supports(clean, center, median))
        }
        val first = supported.indexOfFirst { it }
        val last = supported.indexOfLast { it }
        if (first < 0 || last < 0) return GridResult(emptyList(), anchorRuns.size)
        val rows = ArrayList<GridRow>()
        var skipped = 0
        for (i in first..last) {
            val center = slotCenters[i]
            val top = Geometry.pround(center - height / 2.0)
            val bottom = top + height
            if (top < EDGE_MARGIN || bottom > imageHeight - EDGE_MARGIN) {
                skipped++
                continue
            }
            if (top < box[1] - 2 || bottom > box[3] + 2) {
                skipped++
                continue
            }
            rows.add(GridRow(rows.size, top, bottom))
        }
        return GridResult(rows, maxOf(skipped, anchorRuns.size - rows.size))
    }

    /** 该网格位是否有干净锚点支撑（被截断/两行合并的游程都不算）。 */
    private fun supports(clean: List<IntArray>, center: Double, median: Double): Boolean =
        clean.any { run ->
            run[1] > center - median * 0.5 && run[0] < center + median * 0.5
        }
}