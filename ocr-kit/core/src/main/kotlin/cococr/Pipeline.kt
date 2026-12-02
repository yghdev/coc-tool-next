package cococr

/**
 * 主流程移植（对应 verify_full.py run() 的纯数据部分）：
 * validate -> 星数对齐 -> interior -> 可疑判定 -> applyFallback -> mergeRank -> 名单匹配。
 * OCR 文本与星数由调用方提供（provider/几何层），本层不触网。
 */
object Pipeline {
    val SUSPECT = listOf("MISSING_", "NAME_EMPTY", "NAME_NUMERIC", "RANK_GAP",
        "NO_LABEL", "PCT_RANGE", "TGT_RANGE", "DUP_RANK")

    /** Python validate()（verify_full.py:461-474）。 */
    fun validate(rows: List<OcrRow>, nMembers: Int): List<OcrRow> {
        for (r in rows) {
            if (r.a1u && r.a2u) r.issues.add("BOTH_UNUSED")
            if (r.labels !in intArrayOf(0, 2) && r.labels != 1) r.issues.add("LABEL_COUNT")
            for ((idx, t) in listOf(1 to r.a1t, 2 to r.a2t)) {
                if (t.isNotEmpty() && !(1 <= t.toInt() && t.toInt() <= nMembers)) {
                    r.issues.add("TGT_OUT_OF_RANGE_A" + idx)
                }
            }
        }
        val ranks = rows.map { it.rank }
        for (i in 0 until ranks.size - 1) {
            val a = ranks[i]
            val b = ranks[i + 1]
            if (b != a + 1) rows[ranks.indexOf(b)].issues.add("RANK_GAP")
        }
        return rows
    }

    /** isSuspect：任一 issue 以 SUSPECT 前缀开头。 */
    fun isSuspect(r: OcrRow): Boolean = r.issues.any { issue -> SUSPECT.any { issue.startsWith(it) } }

    /** 记录帧来源与 interior（首末行不算 interior）。星数不再由本地计算，全部来自模型读数。 */
    fun attachFrame(rows: List<OcrRow>, frameId: String) {
        for (r in rows) r.source = frameId
        val sorted = rows.sortedBy { it.rank }
        for (i in sorted.indices) sorted[i].interior = 0 < i && i < sorted.size - 1
    }

    /** apply_fallback（verify_full.py:479-514）。返回 changed 字段列表。 */
    fun applyFallback(primary: OcrRow, fb: OcrRow, frame: String): List<String> {
        val changed = mutableListOf<String>()
        if (primary.name.isEmpty() || "NAME_NUMERIC" in primary.issues) {
            if (fb.name.isNotEmpty()) {
                primary.name = fb.name
                changed.add("name")
            }
        }
        val miss1 = primary.issues.any { it.startsWith("MISSING") && "A1" in it }
        val miss2 = primary.issues.any { it.startsWith("MISSING") && "A2" in it }
        if ((miss1 || miss2) && fb.a1t.isNotEmpty() && fb.a2t.isNotEmpty()
            && fb.a1p != null && fb.a2p != null
        ) {
            primary.a1p = fb.a1p; primary.a1t = fb.a1t
            primary.a2p = fb.a2p; primary.a2t = fb.a2t
            primary.a1u = fb.a1u; primary.a2u = fb.a2u
            changed.add("attacks")
        } else {
            for (idx in 1..2) {
                val miss = primary.issues.any { it.endsWith("A" + idx) }
                if (!miss) continue
                val ft = if (idx == 1) fb.a1t else fb.a2t
                val fp = if (idx == 1) fb.a1p else fb.a2p
                val fu = if (idx == 1) fb.a1u else fb.a2u
                if (ft.isNotEmpty() && fp != null) {
                    if (idx == 1) { primary.a1t = ft; primary.a1p = fp } else { primary.a2t = ft; primary.a2p = fp }
                    if (idx == 1) primary.a1u = false else primary.a2u = false
                    changed.add("a" + idx)
                } else if (fu) {
                    if (idx == 1) { primary.a1t = ""; primary.a1p = 0; primary.a1u = true }
                    else { primary.a2t = ""; primary.a2p = 0; primary.a2u = true }
                    changed.add("a" + idx + "u")
                }
            }
        }
        if (changed.isNotEmpty()) {
            val drop = setOf("MISSING_A1", "MISSING_A2", "MISSING_PCT_A1", "MISSING_PCT_A2",
                "MISSING_TARGET_A1", "MISSING_TARGET_A2", "NAME_EMPTY", "NAME_NUMERIC")
            primary.issues.removeAll(drop)
            primary.reocr.add(frame + ":" + changed.joinToString(","))
        }
        return changed
    }

    /** Python Counter.most_common 语义：计数降序，平局取首次插入序。 */
    private class Counter<T>(items: List<T>) {
        private val order = LinkedHashMap<T, Int>()
        init { for (x in items) order.merge(x, 1, Int::plus) }
        fun mostCommon(): List<Pair<T, Int>> = order.entries.sortedByDescending { it.value }.map { it.key to it.value }

        /** 与 Python most_common(1)[0] 一致：首个达到最大计数的插入项。 */
        fun mostCommonOne(): T? {
            var bestCount = -1
            var best: T? = null
            for ((k, v) in order) if (v > bestCount) { bestCount = v; best = k }
            return best
        }
        val sizeDistinct: Int get() = order.size
        fun distribution(): Map<T, Int> = order.toMap()
    }

    data class Conflict(val rank: Int, val field: String, val chosen: String,
                        val chosenSrc: String?, val others: List<String>, val dist: Map<*, *>?)

    data class Merged(val row: OcrRow, val conflicts: List<Conflict>)

    /**
     * 「更完整」候选在 [cands] 里的下标，与 [mergeRank] 用同一个比较器。
     *
     * 溯源图要按**实际保留的那一行**出图：合并后字段可能来自别的候选，但条带必须是被选中的
     * 那一条，否则长图上的图和库里那行对不上。
     */
    fun bestIndex(cands: List<OcrRow>, preference: ((OcrRow) -> Int)? = null): Int {
        if (cands.size <= 1) return 0
        val comparator = comparatorFor(preference)
        var best = 0
        for (i in 1 until cands.size) if (comparator.compare(cands[i], cands[best]) < 0) best = i
        return best
    }

    private fun comparatorFor(preference: ((OcrRow) -> Int)?): Comparator<OcrRow> =
        if (preference == null) {
            compareBy<OcrRow>({ it.issues.size }, { if (it.interior) 0 else 1 }, { it.source })
        } else {
            compareBy<OcrRow>(
                { -preference(it) },
                { it.issues.size },
                { if (it.interior) 0 else 1 },
                { it.source },
            )
        }

    /** field_choice（verify_full.py:519-531）。 */
    private fun fieldChoice(cands: List<OcrRow>, field: (OcrRow) -> Any?): Pair<Any?, Boolean> {
        val vals = cands.map(field).filter { it != null && it != "" }
        if (vals.isEmpty()) return null to false
        val cnt = Counter(vals)
        val best = cnt.mostCommonOne()
        return best to (cnt.sizeDistinct > 1)
    }

    /**
     * merge_rank（verify_full.py:534-560）。
     *
     * [preference] 非空时先按它降序选“更完整”的候选（大值优先），再按 issue 数 / interior / source
     * 决胜；默认 null 完全保持旧行为（整帧链路与对齐测试不变）。按行切块用它优先保留字段更全、
     * 或来自更后一帧的重复行。
     */
    fun mergeRank(cands: List<OcrRow>, preference: ((OcrRow) -> Int)? = null): Merged {
        val best = cands[bestIndex(cands, preference)]
        val out = best.copy()
        out.issues = best.issues.toMutableList()
        out.reocr = best.reocr.toMutableList()
        out.nameRaw = best.name
        val nameBest = fieldChoice(cands) { it.name }.first
        if (nameBest is String && nameBest.isNotEmpty()) out.name = nameBest
        val conflicts = mutableListOf<Conflict>()
        for (idx in 1..2) {
            val pairs = cands.filter { (if (idx == 1) it.a1t else it.a2t).isNotEmpty() || (if (idx == 1) it.a1u else it.a2u) }
                .map { c -> Triple(if (idx == 1) c.a1p else c.a2p, if (idx == 1) c.a1t else c.a2t, if (idx == 1) c.a1u else c.a2u) to c }
            if (pairs.isNotEmpty()) {
                val cnt = Counter(pairs.map { it.first })
                val (p, t, u) = cnt.mostCommonOne()!!
                val src = pairs.first { it.first == Triple(p, t, u) }.second.source
                if (idx == 1) { out.a1p = p; out.a1t = t; out.a1u = u } else { out.a2p = p; out.a2t = t; out.a2u = u }
                if (cnt.sizeDistinct > 1) {
                    conflicts.add(Conflict(out.rank, "a" + idx, (p ?: "None").toString() + "/" + t, src,
                        pairs.filter { it.first.first != p || it.first.second != t }
                            .map { (it.first.first ?: "None").toString() + "/" + it.first.second + "@" + it.second.source },
                        null))
                }
            } else {
                if (idx == 1) { out.a1p = null; out.a1t = ""; out.a1u = false }
                else { out.a2p = null; out.a2t = ""; out.a2u = false }
            }
        }
        val textStars = cands.mapNotNull { it.starsText }
        if (textStars.isNotEmpty()) {
            // OCR 文本自带总星数列（qwen 表格），是星数的唯一来源。
            val cnt = Counter(textStars)
            out.stars = cnt.mostCommonOne()!!
            if (cnt.sizeDistinct > 1) {
                conflicts.add(Conflict(out.rank, "stars", out.stars.toString(), null,
                    emptyList(), cnt.distribution()))
            }
        } else {
            val stars = cands.map { it.stars }.filter { it >= 0 }
            if (stars.isNotEmpty()) {
                val cnt = Counter(stars)
                out.stars = cnt.mostCommonOne()!!
                if (cnt.sizeDistinct > 1) {
                    conflicts.add(Conflict(out.rank, "stars", out.stars.toString(), null,
                        emptyList(), cnt.distribution()))
                }
            } else {
                out.stars = -1
            }
        }
        out.sources = cands.map { it.source }.distinct().sorted().toMutableList()
        return Merged(out, conflicts)
    }

    data class Correction(val rank: Int, val from: String, val to: String, val d: Int?)

    /** 名单匹配应用到合并结果（verify_full.py [17]）。 */
    fun applyNameMatch(merged: List<OcrRow>, roster: List<String>): List<Correction> {
        val corrections = mutableListOf<Correction>()
        for (r in merged) {
            val raw = r.name
            if (raw.isNotEmpty() && roster.isNotEmpty()) {
                val m = NameMatch.match(raw, roster)
                r.nameRaw = raw
                r.name = m.name.ifEmpty { raw }
                r.nameDist = m.dist
            } else {
                r.nameRaw = raw
            }
            if (r.name != raw) corrections.add(Correction(r.rank, raw, r.name, r.nameDist))
        }
        return corrections
    }
}
