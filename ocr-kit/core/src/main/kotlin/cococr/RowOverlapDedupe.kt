package cococr

/** 一帧的成员行：帧名 + 自上而下的行签名（顺序必须与截图一致）。 */
data class FrameRowSignatures(val frame: String, val rows: List<FloatArray>)

/** 一行在批次里的位置：帧名 + 帧内序号。 */
data class RowKey(val frame: String, val index: Int)

/**
 * 滚动截图相邻帧的重叠行去重：**每一行都与相邻帧的所有行比对**。
 *
 * 为什么不再只比「上一帧尾部 ↔ 下一帧头部」：裁剪边界会随帧抖动，重叠区不一定正好
 * 从尾部开始；只试有限的尾部窗口时，真实重复会落在窗口之外而漏检（实测两帧 6 行
 * 全重叠时，尾部窗口模型直接漏掉）。
 *
 * 做法：
 * 1. 相邻两帧之间建完整距离矩阵 `D[i][j]`（上一帧第 i 行 × 下一帧第 j 行）；
 * 2. 按距离升序做**一对一贪心配对**：一行只能被配一次，避免「一个模板吃掉多行」；
 * 3. 只接受 `D <= threshold` 的配对，丢弃**上一帧**那一行（重叠区保留后一帧那份：
 *    滚动到后一帧时该行离上下边界更远，裁切更完整）。
 *
 * 只比**物理相邻**的两帧：跨过空帧不算相邻（空帧是介绍页/菜单页，不参与比对）。
 */
object RowOverlapDedupe {

    /**
     * 判为同一行的默认「显著不同像素占比」上限。
     *
     * 不用平均灰度差：同一行跨帧重裁后整体亮度会漂（高亮行底色、斑马纹、抗锯齿），
     * 平均差被大面积平坦区域摊薄，真重复能到 12，而长得像的不同行只有 5，两者重叠。
     * 改用「差超过 [PIXEL_TOLERANCE] 的像素占多大比例」后，真重复只剩边缘噪点（≤2.2%），
     * 不同行在名字/名次数字上成片不同（≥4.5%），中间有干净的间隔。
     */
    const val DEFAULT_THRESHOLD: Float = 0.022f

    /** 单像素算「显著不同」的灰度差。低于它的差异属压缩噪点与抗锯齿。 */
    private const val PIXEL_TOLERANCE = 70f

    /**
     * 比较时丢掉的上下边比例。
     *
     * 条带上下沿正好压在行卡片边框或屏幕黑边上，这两处最不稳定。按比例而不是绝对
     * 像素，换分辨率不用重调。
     */
    private const val EDGE_TRIM_RATIO = 0.18f

    /**
     * 纵向平移搜索半径（像素）。
     *
     * 比的是**单行**条带，而条带本身已按行边界裁好；但两帧的裁切起点会差十几像素
     * （同一行在 A 帧偏高、在 B 帧偏低），所以要留够搜索范围。上限再被 rows/4 兜住，
     * 免得滑掉半行把上下相邻的两行对成同一行。
     */
    private const val SHIFT_RADIUS = 24

    /** 平移后至少要对上这么大比例的行，否则这个平移量不算数。 */
    private const val MIN_COVERAGE = 0.75f

    /** 重采样对齐时的平移搜索半径（重采样后的行单位，很小）。 */
    private const val RESAMPLED_SHIFT = 8

    /** 签名每行保留的列数，必须与 [RowFingerprint.bandSignature] 的 cols 一致。 */
    private const val COLUMNS = 256

    /**
     * 重采样后再比时的目标行数。
     *
     * 同一行在两帧里被裁成不同高度（实测 115–132px），直接逐像素对齐会整体错开；
     * 先把条带纵向拉伸到固定行数，行高差异就被吸收掉了。
     */
    private const val RESAMPLED_ROWS = 128

    /**
     * 两条条带图是不是**同一条物理行**（滚动重叠区的两次裁剪）。
     *
     * 供识别后的聚类在「名字都读到、但两个名字不同、数字字段又对得上」时复核：
     * 名次可能被读错（5 读成 6、19 读成 20），此时数字票会指向「同一条行」，
     * 但真身是两条不同成员。像素是最后一道独立证据。
     */
    fun sameRowImage(a: RgbImage, b: RgbImage): Boolean {
        val sa = RowFingerprint.bandSignature(a, cols = COLUMNS)
        val sb = RowFingerprint.bandSignature(b, cols = COLUMNS)
        return distance(sa, sb) <= DEFAULT_THRESHOLD
    }

    /**
     * @param frames 按截图顺序排列的每帧行签名
     * @param threshold 判为同一行的「显著不同像素占比」上限
     * @return 应丢弃的行（上一帧那一份）
     */
    fun duplicates(frames: List<FrameRowSignatures>, threshold: Float): Set<RowKey> {
        if (frames.size < 2 || threshold <= 0f) return emptySet()
        val dropped = LinkedHashSet<RowKey>()
        for (k in 1 until frames.size) {
            val previous = frames[k - 1]
            val current = frames[k]
            if (previous.rows.isEmpty() || current.rows.isEmpty()) continue
            dropped.addAll(matchOneToOne(previous, current, threshold))
        }
        return dropped
    }

    /**
     * 两帧之间的配对：**同一对角线**上的一批行（配对不交叉、不错位）。
     *
     * 为什么必须是同一条对角线：帧内行序就是名次序，滚动时两帧的重叠区是一段连续
     * 的行整体下移/上移，所以「上一帧第 i 行 ↔ 下一帧第 i+d 行」里的 d 对整段重叠
     * 都相同。允许任意配对时，实测会把两对互不相容的配对同时收下
     * （ocr-train 组 1795182287747：上一帧第 12 名「晚风」≈ 下一帧第 16 名「晚风」，
     * 距离 0.0155 竟然过关，于是第 12 名整行被当成重复行删掉，35 行只剩 34 行）。
     * 两条 0 星·未使用的同名行在像素上本来就极像，只有「位置必须整体错开」这条
     * 结构约束能把它们分开。
     *
     * 选法：枚举每个错位 d，数该对角线上有多少对距离 ≤ threshold；
     * 取配对数最多的一条，并列时取平均距离更小的（真重复近乎逐像素相同）。
     *
     * 代价方向：认不出来只是多留一行（预览页看得见，行数不变量要求「不少于」跨度），
     * 认错却会删掉真人——所以宁可少删。
     */
    private fun matchOneToOne(
        previous: FrameRowSignatures,
        current: FrameRowSignatures,
        threshold: Float,
    ): Set<RowKey> {
        val n = previous.rows.size
        val m = current.rows.size
        var bestDropped: List<Int> = emptyList()
        var bestCount = 0
        var bestMean = Float.MAX_VALUE
        // 错位 d = 当前帧下标 − 上一帧下标，范围由两帧行数决定。
        for (d in -(n - 1)..(m - 1)) {
            var count = 0
            var sum = 0f
            val rows = ArrayList<Int>()
            var i = maxOf(0, -d)
            while (i < n && i + d < m) {
                val score = distance(previous.rows[i], current.rows[i + d])
                if (score <= threshold) {
                    count++
                    sum += score
                    rows += i
                }
                i++
            }
            if (count == 0) continue
            val mean = sum / count
            if (count > bestCount || (count == bestCount && mean < bestMean)) {
                bestCount = count
                bestMean = mean
                bestDropped = rows
            }
        }
        return bestDropped.mapTo(LinkedHashSet()) { RowKey(previous.frame, it) }
    }

    /**
     * 两张行签名的差异度：对齐后「显著不同的像素」占多大比例。
     *
     * 两种对齐各算一次，取较小值：
     * - 原分辨率 + 平移搜索：裁切边界相近时最准；
     * - 重采样到固定行数 + 小范围平移：两帧条带高度差十几像素时靠它对齐。
     *
     * 只取一种都会漏：原分辨率对高度差敏感，重采样会把细笔画抹掉一点。
     * 太短的签名、覆盖不足的平移量返回 [Float.MAX_VALUE]。
     */
    private fun distance(a: FloatArray, b: FloatArray): Float {
        val raw = alignedFraction(a, b, SHIFT_RADIUS, MIN_COVERAGE)
        val resampled = resampledFraction(a, b)
        return minOf(raw, resampled)
    }

    /** 把签名纵向重采样到 [RESAMPLED_ROWS] 行（列不变）。 */
    private fun resample(flat: FloatArray): FloatArray {
        val cols = COLUMNS
        val rows = flat.size / cols
        if (rows < 2) return flat
        val out = FloatArray(RESAMPLED_ROWS * cols)
        for (r in 0 until RESAMPLED_ROWS) {
            val src = r.toFloat() * (rows - 1) / (RESAMPLED_ROWS - 1)
            val lo = src.toInt().coerceIn(0, rows - 1)
            val hi = (lo + 1).coerceAtMost(rows - 1)
            val f = src - lo
            val loBase = lo * cols
            val hiBase = hi * cols
            val outBase = r * cols
            for (c in 0 until cols) {
                out[outBase + c] = flat[loBase + c] * (1f - f) + flat[hiBase + c] * f
            }
        }
        return out
    }

    /** 重采样后的差异度：行高差异已被吸收，只需要很小的平移搜索。 */
    private fun resampledFraction(a: FloatArray, b: FloatArray): Float {
        val rowsA = a.size / COLUMNS
        val rowsB = b.size / COLUMNS
        if (rowsA < 4 || rowsB < 4) return Float.MAX_VALUE
        return alignedFraction(resample(a), resample(b), RESAMPLED_SHIFT, 0.85f, EDGE_TRIM_RATIO)
    }

    /** 原分辨率下的差异度。 */
    private fun alignedFraction(
        a: FloatArray,
        b: FloatArray,
        shiftRadius: Int,
        minCoverage: Float,
        trimRatio: Float = EDGE_TRIM_RATIO,
    ): Float {
        val n = minOf(a.size, b.size)
        if (n < 64) return Float.MAX_VALUE
        val cols = COLUMNS
        val rows = n / cols
        if (rows < 4) return Float.MAX_VALUE
        // 行高 115–132px，两帧条带最多差二十来像素；上限取 rows/4 免得滑掉整行。
        val maxShift = minOf(shiftRadius, rows / 4).coerceAtLeast(1)
        val minRows = (rows * minCoverage).toInt().coerceAtLeast(4)
        val trim = (rows * trimRatio).toInt()
        var best = Float.MAX_VALUE
        for (shift in -maxShift..maxShift) {
            val fromRow = if (shift >= 0) shift else 0
            val toRow = if (shift >= 0) rows else rows + shift
            val count = toRow - fromRow
            if (count < minRows) continue
            // 只比条带中部：上下沿是行卡片边框/黑边，同一行在两帧里也会差很多。
            val firstRow = if (count > trim * 2 + 6) trim else 0
            val lastRow = if (firstRow > 0) count - trim else count
            var different = 0
            var total = 0
            for (r in firstRow until lastRow) {
                val ai = (fromRow + r) * cols
                val bi = r * cols
                for (c in 0 until cols) {
                    if (kotlin.math.abs(a[ai + c] - b[bi + c]) > PIXEL_TOLERANCE) different++
                    total++
                }
            }
            if (total == 0) continue
            val fraction = different.toFloat() / total
            if (fraction < best) best = fraction
        }
        return best
    }
}
