package cococr

/** 一帧的成员行：帧名 + 自上而下的行签名（顺序必须与截图一致）。 */
data class FrameRowSignatures(val frame: String, val rows: List<FloatArray>)

/** 一行在批次里的位置：帧名 + 帧内序号。 */
data class RowKey(val frame: String, val index: Int)

/**
 * 滚动截图相邻帧的重叠行去重：只比「上一帧末尾」与「下一帧开头」。
 *
 * 为什么限定这种形态：滚动截屏的重复行一定是上一帧滚走前露出的尾部 = 下一帧顶部的行；
 * 放开成任意对角线会把不同成员里长得像的行（同职位、同大本、同联赛）误合并 —— 那是会丢
 * 真人的错误方向。判不准就一行都不删。
 *
 * 判定用两个条件同时成立：
 * - 整块平均灰度差 ≤ [DEFAULT_THRESHOLD]：重叠区整体要对得上；
 * - 重叠里最差的那一行 ≤ [WORST_LIMIT]：光靠平均会把「一行真重复 + 一行碰巧相似」也放过，
 *   实测误合并都出现在这里（04->05 的 4 行重叠最差 6.5，真重复最差 4.8）。
 *
 * 签名比对时先做纵向平移搜索，抵消两帧裁剪边界差几十像素带来的错位；平移后覆盖不足
 * [MIN_COVERAGE] 的平移量直接不算，避免「只对上一条边」也算重叠。
 */
object RowOverlapDedupe {

    /** 最多回看/前看几行：一屏滚动的重叠不会超过这个数。 */
    private const val MAX_OVERLAP = 5

    /**
     * 判为同一块重叠的默认平均灰度差上限（0-255 尺度）。
     *
     * 实测（去掉上下 [EDGE_TRIM] 行后）：真重复 0.5–4.0，不同行 8.2 起。取 5 两边都留余量。
     */
    const val DEFAULT_THRESHOLD: Float = 5f

    /** 重叠里任何一行的灰度差上限；比平均值更严，挡住「一行真 + 一行像」。 */
    private const val WORST_LIMIT: Float = 5f

    /**
     * 比较时丢掉的上下边行数。
     *
     * 条带上下沿正好压在行卡片边框或屏幕黑边上，这两处最不稳定：同一行在两帧里的
     * 边框像素差可达十几，会把真重复拉到 9 以上。实测 24 行是拐点：真重复全部落进 4 以内，
     * 不同行全部升到 8 以上，两侧都不再互相逼近。
     */
    private const val EDGE_TRIM = 24

    /** 纵向平移搜索半径（像素）；签名按 [COLUMNS] 列展平。 */
    private const val SHIFT_RADIUS = 60

    /** 平移后至少要对上这么大比例的行，否则这个平移量不算数。 */
    private const val MIN_COVERAGE = 0.85

    /** 签名每行保留的列数，必须与 [RowFingerprint.bandSignature] 的 cols 一致。 */
    private const val COLUMNS = 64

    /**
     * @param frames 按截图顺序排列的每帧行签名
     * @param threshold 判为同一块重叠的平均灰度差上限
     * @return 应丢弃的行。重叠区保留**后一帧**那份：滚动到后一帧时该行离上下边界更远，
     *   裁切更完整，与既有视觉去重「以后出现的候选为准」一致。
     */
    fun duplicates(frames: List<FrameRowSignatures>, threshold: Float): Set<RowKey> {
        if (frames.size < 2 || threshold <= 0f) return emptySet()
        val dropped = LinkedHashSet<RowKey>()
        for (k in 1 until frames.size) {
            val previous = frames[k - 1]
            val current = frames[k]
            if (previous.rows.isEmpty() || current.rows.isEmpty()) continue
            val limit = minOf(MAX_OVERLAP, previous.rows.size, current.rows.size)
            var bestOverlap = 0
            var bestScore = Float.MAX_VALUE
            for (overlap in 1..limit) {
                var sum = 0f
                var worst = 0f
                for (i in 0 until overlap) {
                    val d = distance(previous.rows[previous.rows.size - overlap + i], current.rows[i])
                    sum += d
                    if (d > worst) worst = d
                }
                val mean = sum / overlap
                // 平均与最差同时达标才算，且只在达标的里挑平均最小的那个重叠量。
                if (mean > threshold || worst > WORST_LIMIT) continue
                if (mean < bestScore) {
                    bestScore = mean
                    bestOverlap = overlap
                }
            }
            if (bestOverlap == 0) continue
            for (i in 0 until bestOverlap) {
                dropped.add(RowKey(previous.frame, previous.rows.size - bestOverlap + i))
            }
        }
        return dropped
    }

    /**
     * 两张行签名的平均灰度差：签名是「逐行 × 列」展平的一维数组。
     *
     * 纵向平移后逐像素比，取所有「覆盖足够」的平移量里最小的那个平均差。
     * 太短的签名、覆盖不足的平移量都返回 [Float.MAX_VALUE]，即判为不同行。
     */
    private fun distance(a: FloatArray, b: FloatArray): Float {
        val n = minOf(a.size, b.size)
        if (n < 64) return Float.MAX_VALUE
        val cols = COLUMNS
        val rows = n / cols
        if (rows < 4) return Float.MAX_VALUE
        val maxShift = (SHIFT_RADIUS * rows / 130).coerceAtLeast(1)
        val minRows = (rows * MIN_COVERAGE).toInt().coerceAtLeast(4)
        var best = Float.MAX_VALUE
        for (shift in -maxShift..maxShift) {
            val fromRow = if (shift >= 0) shift else 0
            val toRow = if (shift >= 0) rows else rows + shift
            val count = toRow - fromRow
            if (count < minRows) continue
            // 只比中间的扫描线：上下沿是行卡片边框/黑边，同一行在两帧里也会差很多。
            val firstRow = if (count > EDGE_TRIM * 2 + 10) EDGE_TRIM else 0
            val lastRow = if (firstRow > 0) count - EDGE_TRIM else count
            var sum = 0f
            for (r in firstRow until lastRow) {
                val ai = (fromRow + r) * cols
                val bi = r * cols
                for (c in 0 until cols) {
                    sum += kotlin.math.abs(a[ai + c] - b[bi + c])
                }
            }
            val mean = sum / ((lastRow - firstRow) * cols)
            if (mean < best) best = mean
        }
        return best
    }
}