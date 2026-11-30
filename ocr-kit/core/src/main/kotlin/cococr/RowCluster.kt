package cococr

/**
 * 识别结果的一行观测：某帧里的某条行条带，以及它 OCR 出来的逻辑行。
 *
 * [signature] 是整行灰度签名（只看像素，不看 OCR 文本），仅在结构化字段不足以判断时作辅助。
 */
data class RowObservation(
    val frame: String,
    val frameOrder: Int,
    val stripIndex: Int,
    val signature: FloatArray,
    val row: OcrRow,
    /** 该行在帧里裁出来的条带图；溯源长图直接用它。 */
    val strip: RgbImage,
)

/**
 * 识别**之后**的行聚类（PRD FR-7.7）。
 *
 * 为什么去重放在识别之后：
 * - 识别前只能看像素。滚动截屏里「0 星 · 未使用」的行长得极像，按像素删会把不同成员合成一行
 *   （真机曾因此丢掉 rank 2/7/16 三条真实行，长图只剩 32 行）；
 * - 识别后每一行都带着名字与名次，用**结构化字段**判重才靠得住；判错的代价也从
 *   「丢一整行」变成「多出一行」——用户能在预览页看见并纠正。
 *
 * 聚类规则（按可靠性从高到低）：
 * 1. **名字相同且非空** → 同一条成员行（同一场战报里同名极少，且花名册匹配本就在处理同名）；
 * 2. **名字都为空** 时，只有「名次相同 且 像素几乎一致」才算同一条（名次 OCR 读错则各自独立）；
 * 3. 其余一律独立——宁可多一行，不可少一行。
 *
 * 同帧内的两条**永远不合并**：一帧里同一行只会出现一次。
 */
object RowCluster {

    /** 一份签名在所有纵向平移量下的最小平均灰度差；判不出来返回 [Float.MAX_VALUE]。 */
    fun visualDistance(a: FloatArray, b: FloatArray): Float {
        val cols = SIGNATURE_COLUMNS
        if (a.size != b.size || a.size < cols * 4) return Float.MAX_VALUE
        val rows = a.size / cols
        if (rows < SHIFT_ROWS * 2 + 2) return Float.MAX_VALUE
        var best = Float.MAX_VALUE
        for (shift in -SHIFT_ROWS..SHIFT_ROWS) {
            val fromRow = if (shift >= 0) shift else 0
            val toRow = if (shift >= 0) rows else rows + shift
            val count = toRow - fromRow
            if (count < rows - SHIFT_ROWS) continue
            var sum = 0f
            for (r in 0 until count) {
                val ai = (fromRow + r) * cols
                val bi = r * cols
                for (c in 0 until cols) sum += kotlin.math.abs(a[ai + c] - b[bi + c])
            }
            val mean = sum / (count * cols)
            if (mean < best) best = mean
        }
        return best
    }

    /** 两条观测是不是同一条成员行。 */
    fun sameRow(a: RowObservation, b: RowObservation): Boolean {
        // 同一帧里同一行只出现一次，同帧两条必是不同成员。
        if (a.frame == b.frame) return false
        val nameA = normalizeName(a.row.name)
        val nameB = normalizeName(b.row.name)
        if (nameA.isNotEmpty() && nameB.isNotEmpty()) {
            // 结构化判据：名字一致就是同一条成员行（名次读错也不影响）。
            // 比较前统一大小写与空白：同一行在不同帧被读成 "zzzz" / "ZZZZ" 时也要合并。
            if (nameA == nameB) return true
            // 名字不同绝不合并，哪怕像素再像。
            return false
        }
        // 名字缺失时才退回「名次 + 像素」：两个条件都成立才算，避免把空名的不同行合成一行。
        val sameRank = a.row.rank > 0 && a.row.rank == b.row.rank
        if (!sameRank) return false
        return visualDistance(a.signature, b.signature) <= SAME_THRESHOLD
    }

    /**
     * 聚类：把同一条成员行的多次观测归到一组。
     *
     * @return 每组的观测列表，组内以后出现的帧优先（滚动到后面时该行裁切更完整）
     */
    fun group(observations: List<RowObservation>): List<List<RowObservation>> {
        val groups = ArrayList<MutableList<RowObservation>>()
        for (observation in observations) {
            val hit = groups.firstOrNull { existing -> existing.any { sameRow(observation, it) } }
            if (hit == null) groups += mutableListOf(observation) else hit += observation
        }
        return groups.map { group -> group.sortedWith(compareByDescending { it.frameOrder }) }
    }

    /** 名字归一化：去首尾空白、内部空白折叠、统一小写。 */
    fun normalizeName(raw: String): String =
        raw.trim().replace(Regex("\\s+"), " ").lowercase()

    /** 签名每行保留的列数，必须与 [RowFingerprint.signature] 一致。 */
    private const val SIGNATURE_COLUMNS = 32

    /** 纵向平移搜索半径（签名行数）。 */
    private const val SHIFT_ROWS = 3

    /**
     * 名字缺失时判为同一行的平均灰度差上限。
     *
     * 实测同一条成员行跨帧在 0.5–1.5；不同行（哪怕都是 0 星未使用）在 2.4 以上。
     */
    private const val SAME_THRESHOLD = 1.8f
}
