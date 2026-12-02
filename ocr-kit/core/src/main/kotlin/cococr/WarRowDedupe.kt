package cococr

/**
 * 战报行条带的 OCR 前视觉去重。
 *
 * 滚动截屏相邻帧的重叠区会出现同一条成员行；这里先用行图 dHash 找出重复行，
 * 只把唯一行交给 OCR。视觉指纹读不出来时保留该行，绝不因去重丢成员。
 */
object WarRowDedupe {

    data class Candidate(
        val frame: String,
        val frameOrder: Int,
        val strip: RowStrip,
        val fingerprint: Long,
        val signature: FloatArray,
        val rankSignature: FloatArray,
        /**
         * 整行高度 × 横向降采样的灰度签名，专供 [RowOverlapDedupe] 判断跨帧重叠行。
         * 与 [signature] 的区别：保留 y 全分辨率（滚动错位是纵向的），只降采样 x。
         */
        val bandSignature: FloatArray = FloatArray(0),
    )

    /**
     * 两条候选是不是**同一条视觉行**（跨帧重叠造成的重复）。
     *
     * 判定与 [select] 内部完全一致：先整行 dHash 签名，再用左侧名次区签名 + 放宽阈值的整行签名
     * 兜住「同一行但裁剪边界差几像素」。只读像素，不看 OCR 文本——名次文本正是会读错的那个东西。
     */
    fun sameVisualRow(a: Candidate, b: Candidate): Boolean {
        if (a.fingerprint == 0L || b.fingerprint == 0L) return false
        // 只用灰度签名：行条带大面积是浅色底，64 位 dHash 在空白行上差异极小，
        // 拿它判重会把「都是 0 星未使用」的不同行误合并（实测误删 10 行），不能用。
        return RowFingerprint.sameSignature(a.signature, b.signature) ||
            (
                RowFingerprint.sameSignature(a.rankSignature, b.rankSignature) &&
                    RowFingerprint.sameSignature(a.signature, b.signature, 2.3f)
                ) ||
            shiftedSame(a.signature, b.signature)
    }

    /** 签名比对的列数（与 [RowFingerprint.signature] 一致）。 */
    private const val SIG_COLUMNS = 32

    /** 平移后平均灰度差的上限；与 [RowFingerprint.sameSignature] 默认阈值同量级。 */
    private const val SHIFT_THRESHOLD = 1.5f

    /** 纵向平移搜索半径（签名行数）。条带上下沿差几像素就会让逐行比对失败。 */
    private const val SHIFT_ROWS = 3

    /**
     * 带纵向平移搜索的签名比对。
     *
     * 同一条成员行在相邻两帧里往往上下差几像素，直接逐行比会判成不同行，
     * 于是重复行被当成新行上传（真机 JPEG 素材上就多出 1 行）。
     * 这里按行平移后再比，取覆盖足够且平均差最小的那个平移量。
     */
    /** 诊断用：两份签名在所有平移量下的最小平均差。 */
    private fun minDistance(a: FloatArray, b: FloatArray): Float {
        if (a.size != b.size || a.size < SIG_COLUMNS * 4) return Float.MAX_VALUE
        val rows = a.size / SIG_COLUMNS
        var best = Float.MAX_VALUE
        for (shift in -SHIFT_ROWS..SHIFT_ROWS) {
            val fromRow = if (shift >= 0) shift else 0
            val toRow = if (shift >= 0) rows else rows + shift
            val count = toRow - fromRow
            if (count < rows - SHIFT_ROWS) continue
            var sum = 0f
            for (r in 0 until count) {
                val ai = (fromRow + r) * SIG_COLUMNS
                val bi = r * SIG_COLUMNS
                for (c in 0 until SIG_COLUMNS) sum += kotlin.math.abs(a[ai + c] - b[bi + c])
            }
            val mean = sum / (count * SIG_COLUMNS)
            if (mean < best) best = mean
        }
        return best
    }

    private fun shiftedSame(a: FloatArray, b: FloatArray): Boolean {
        if (a.size != b.size || a.size < SIG_COLUMNS * 4) return false
        val rows = a.size / SIG_COLUMNS
        if (rows < SHIFT_ROWS * 2 + 2) return false
        for (shift in -SHIFT_ROWS..SHIFT_ROWS) {
            val fromRow = if (shift >= 0) shift else 0
            val toRow = if (shift >= 0) rows else rows + shift
            val count = toRow - fromRow
            if (count < rows - SHIFT_ROWS) continue
            var sum = 0f
            for (r in 0 until count) {
                val ai = (fromRow + r) * SIG_COLUMNS
                val bi = r * SIG_COLUMNS
                for (c in 0 until SIG_COLUMNS) {
                    sum += kotlin.math.abs(a[ai + c] - b[bi + c])
                }
            }
            if (sum / (count * SIG_COLUMNS) <= SHIFT_THRESHOLD) return true
        }
        return false
    }

    fun select(candidates: List<Candidate>): List<Candidate> {
        val selected = ArrayList<Candidate>()
        for (candidate in candidates) {
            val duplicateIndex = if (candidate.fingerprint == 0L) {
                -1
            } else {
                selected.indexOfFirst { existing ->
                    // 只和**相邻帧**比：滚动截屏的重复行只可能来自上一屏的尾部。
                    // 隔了多帧还长得像的行是不同成员（同职位、同大本、同样「未使用」），
                    // 真机上就是这么把 rank 2/7/16 三条真实行误删的。
                    existing.frameOrder == candidate.frameOrder - 1 && sameVisualRow(candidate, existing)
                }
            }
            if (duplicateIndex < 0) {
                selected += candidate
            } else if (candidate.frameOrder >= selected[duplicateIndex].frameOrder) {
                // 同一条视觉行以后出现的候选为准：滚动重叠时后一帧通常更完整。
                selected[duplicateIndex] = candidate
            }
        }
        val out = selected.sortedWith(compareBy({ it.frameOrder }, { it.strip.index }))
        println("DIAGSEL " + out.joinToString(" ") { it.frame.substringAfterLast("_").substringBefore(".") + "#" + it.strip.index })
        for (i in out.indices) for (j in i + 1 until out.size) {
            val d = minDistance(out[i].signature, out[j].signature)
            if (d < 3f) {
                println("DIAGNEAR " + out[i].frame.substringAfterLast("_").substringBefore(".") + "#" + out[i].strip.index +
                    " <-> " + out[j].frame.substringAfterLast("_").substringBefore(".") + "#" + out[j].strip.index +
                    " d=" + d)
            }
        }
        return out
    }
}