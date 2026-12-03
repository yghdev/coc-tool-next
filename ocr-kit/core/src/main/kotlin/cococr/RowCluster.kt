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

    /**
     * 名次、总星数、两次进攻的（对手序号 + 摧毁率 + 星）里有两项及以上一致 → 同一条成员行。
     *
     * 为什么需要它：名字会被读错（同一行在两帧里读成 GuoAn / QuoAn），而这两个名字
     * 一个字符都不同，按名字判重就会多出一行。战报行的可核对字段比名字多得多：
     * 名次、星数、每次进攻的对手与摧毁率都是数字，读错的概率远低于名字。
     *
     * 只要求两票，不要求全对：名次可能读错、某次进攻可能没读到，全对等于放弃这条判据。
     */
    fun sameByFields(a: OcrRow, b: OcrRow): Boolean {
        // 名次是两个都读到时**最强的身份信号**：一场战报里每个成员的名次唯一。
        // 两边名次都有效却不同，就不可能是同一条成员行 —— 数字票再像也不行。
        //
        // 为什么必须在这里拦住：真机实测（ocr-train 9 组素材）里，两条不同成员
        // 只要「都是 0 星」+「打过同一个对手、摧毁率也相同」就凑齐两票被合并，
        // 于是 35 行只剩 33 行、整批被行数不变量判失败。0 星行没有星数区分度，
        // 而多人打同一个对手打出同样摧毁率在同一场战报里很常见。
        // 判不准就多留一行（用户在预览页能看见），绝不少一行。
        if (a.rank > 0 && b.rank > 0 && a.rank != b.rank) return false
        val sameRank = a.rank > 0 && a.rank == b.rank
        val sameStars = a.stars >= 0 && a.stars == b.stars
        var votes = 0
        if (sameRank) votes++
        if (sameStars) votes++
        if (sameAttack(a.a1t, a.a1p, a.a1u, b.a1t, b.a1p, b.a1u)) votes++
        if (sameAttack(a.a2t, a.a2p, a.a2u, b.a2t, b.a2p, b.a2u)) votes++
        // 必须有「名次或星数」这一票：只靠两次进攻一致不足以判定。
        // 同一场战报里多人打同一个对手、打出同样的摧毁率并不罕见，
        // 光凭进攻字段合并会把不同成员并成一条——那是丢真人。
        return votes >= 2 && (sameRank || sameStars)
    }

    /**
     * 一次进攻是否一致：两边都用了，且对手序号 + 摧毁率都相同。
     *
     * 「两边都没用」**不算一致**：一场战报里十几行都是「未使用」，
     * 把它当成一票会让这些行两两合并——那是丢真人，比多一行严重得多。
     */
    private fun sameAttack(
        aTarget: String,
        aPct: Int?,
        aUnused: Boolean,
        bTarget: String,
        bPct: Int?,
        bUnused: Boolean,
    ): Boolean {
        if (aUnused || bUnused) return false
        return aTarget.isNotEmpty() && aTarget == bTarget && aPct != null && aPct == bPct
    }

    /** 两条观测是不是同一条成员行。 */
    fun sameRow(a: RowObservation, b: RowObservation): Boolean {
        // 同一帧里同一行只出现一次，同帧两条必是不同成员。
        if (a.frame == b.frame) return false
        val nameA = normalizeName(a.row.name)
        val nameB = normalizeName(b.row.name)
        // 数字字段先判：名字读错时靠它兜住（GuoAn / QuoAn 是同一个人）。
        // 但**两个名字都读到且不同**时，数字票可能是「名次读错」凑出来的：
        // 真机实测 1795182378667 组，rank 5 被读成 6、rank 19 被读成 20，
        // 两条 0 星成员于是靠「名次 + 星数」两票被并成一条，整批判「识别缺行」。
        // 这种情形必须再用像素复核：同一物理行跨帧重裁的像素差极小，不同行差得多。
        if (sameByFields(a.row, b.row)) {
            if (nameA.isNotEmpty() && nameB.isNotEmpty() && nameA != nameB) {
                return RowOverlapDedupe.sameRowImage(a.strip, b.strip)
            }
            return true
        }
        if (nameA.isNotEmpty() && nameB.isNotEmpty()) {
            // 结构化判据：名字一致通常是同一条成员行（名次读错也不影响）。
            // 比较前统一大小写与空白：同一行在不同帧被读成 "zzzz" / "ZZZZ" 时也要合并。
            //
            // 但 v3.7 起允许**同名成员**：真机实测 1795182287747 组里「晚风」在
            // 第 12 名和第 16 名各有一位，两条都是 0 星·未使用，名字一模一样。
            // 只按名字合并会把两个真人并成一个（35 行 → 34 行，整批判缺行）。
            // 名次都读到却不同时，再用像素复核：同一条物理行跨帧重裁几乎逐像素相同。
            if (nameA == nameB) {
                // 名字一致通常是同一条成员行，但 v3.7 起允许**同名成员**：
                // 真机实测 1795182287747 组第 12 名与第 16 名都叫「晚风」，
                // 两条都是 0 星·未使用，只按名字合并会把两个真人并成一个（35 → 34 行）。
                // 名次都读到却不同时用像素复核：同一条物理行跨帧重裁几乎逐像素相同，
                // 两位同名成员的条带（名次数字、等级、职位）一定不同。
                // 名次都读到却不同 → 判为两位同名成员，不合并。
                // 为什么不再用像素兜底：实测「晚风」第 12 名与第 16 名两条 0 星·未使用行，
                // 条带差只有 1.55%（名次与等级数字占的像素太少），像素分不开；
                // 而真正同一条行跨帧的**名次读数是相同的**（名次徽章单独识别，很稳）。
                // 代价方向：万一是名次读错，这里多留一行——预览页看得见、可手动删；
                // 反过来把两位同名成员并成一位，就是少一行、整批失败。
                if (a.row.rank > 0 && b.row.rank > 0 && a.row.rank != b.row.rank) return false
                return true
            }
            // 名字不同且数字字段也对不上，才判为两条不同的行。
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
