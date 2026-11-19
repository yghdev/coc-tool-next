package cococr

/**
 * 文本路径解析（verify_full.py local_parse_* / verify_ocr.py helpers 逐行移植）：
 * 归一化 -> 名次锚点过滤 -> DP 最长链 -> 布局 A/B/C/D 字段解析。
 */
object Parse {
    private val RANK_RE = Regex("""(?m)^[ \t]*(\d{1,2})[.、][ \t]*""")
    private val LABEL_RE = Regex("""第\s*([12])\s*次进攻""")
    private val PCT_RE = Regex("""(\d{1,3})\s*%""")
    private val TGT_RE = Regex("""(?<![\d.])(\d{1,2})\s*\.\s*(?=[^\s%\u2605])""")
    private val ROLE_RE = Regex("""副首领|首领|长老|成员""")
    private val NUMERIC_NAME_RE = Regex("""\d{1,5}""")
    private val TRAIL_PUNCT_RE = Regex("""[,、。？？！]+$""")
    private val LEAD_PUNCT_RE = Regex("""^[\s.、。]+""")
    // 空白/奖杯数前缀处理改用 UnicodeChars.kt 的显式 Unicode helper：
    // Regex("(?U)") 是 JVM 专用标志，Android ICU 正则不支持（PatternSyntaxException）。
    private val TAIL_TROPHY_NUM_RE = Regex("""\d{1,5}(?:\s|$)""")

    /** HTML 残留转文本（verify_ocr.normalise）。 */
    fun normalise(text: String): String {
        var t = text.replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), " ")
        t = t.replace(Regex("</tr>", RegexOption.IGNORE_CASE), "\n")
        t = t.replace(Regex("</t[dh]>", RegexOption.IGNORE_CASE), "\t")
        t = t.replace(Regex("<t[dhr][^>]*>", RegexOption.IGNORE_CASE), "\t")
        t = t.replace(Regex("<[^>]+>"), "")
        return t.replace("&nbsp;", " ")
    }

    fun cleanName(prefix: String): String {
        var s = prefix.trim { ch -> isUnicodeSpace(ch) }
        s = stripLeadingTrophy(s)      // 奖杯数
        s = stripGluedTrophy(s)        // OCR 有时把奖杯数与名字并成一格
        s = ROLE_RE.split(s).first()
        s = collapseSpaces(s).trim { ch -> isUnicodeSpace(ch) }
        s = s.replace(LEAD_PUNCT_RE, "")
        s = s.replace(TRAIL_PUNCT_RE, "")
        return s
    }

    /** 返回 (used|unused|missing, pct, target)。 */
    fun attack(seg: String): Triple<String, Int?, String> {
        if (seg.contains("未使用")) return Triple("unused", 0, "")
        val p = PCT_RE.find(seg)
        val t = TGT_RE.find(seg)
        if (p == null && t == null) return Triple("missing", null, "")
        return Triple("used", p?.groupValues?.get(1)?.toIntOrNull(), t?.groupValues?.get(1) ?: "")
    }

    /** 真名次行：行尾为空，或只有奖杯数，或仍带进攻标签（verify_ocr.rank_anchor_ok）。 */
    fun rankAnchorOk(text: String, start: Int, end: Int): Boolean {
        val eol = text.indexOf('\n', end)
        val tail = text.substring(end, if (eol >= 0) eol else text.length).trim { ch -> ch == ' ' || ch == '\t' || ch == '\r' }
        if (tail.isEmpty()) return true
        if (TAIL_TROPHY_NUM_RE.matchAt(tail, 0) != null) return true
        return tail.contains(Regex("""第[12]次进攻|未使用"""))
    }

    data class TextParse(val rows: List<OcrRow>, val excluded: List<Int>, val issues: List<String>)

    /** 表格路径失败后的文本解析（verify_full.local_parse_text）。 */
    fun parseText(text: String): TextParse {
        val tableRows = Table.parseTableRows(text)
        if (tableRows.isNotEmpty()) return TextParse(tableRows, emptyList(), emptyList())
        val t = normalise(text)
        val cands = RANK_RE.findAll(t).filter { rankAnchorOk(t, it.range.first, it.range.last + 1) }.toList()
        if (cands.isEmpty()) return TextParse(emptyList(), emptyList(), listOf("NO_RANK"))
        val n = cands.size
        val best = IntArray(n) { 1 }
        val prev = IntArray(n) { -1 }
        for (i in 0 until n) {
            val ri = cands[i].groupValues[1].toInt()
            for (j in 0 until i) {
                if (cands[j].groupValues[1].toInt() + 1 == ri && best[j] + 1 > best[i]) {
                    best[i] = best[j] + 1
                    prev[i] = j
                }
            }
        }
        var end = (0 until n).maxByOrNull { best[it] } ?: return TextParse(emptyList(), emptyList(), listOf("NO_RANK"))
        val chain = mutableListOf<Int>()
        while (end != -1) { chain.add(end); end = prev[end] }
        chain.reverse()
        val keep = chain.toSet()
        val rows = mutableListOf<OcrRow>()
        for ((k, i) in chain.withIndex()) {
            val stop = if (k + 1 < chain.size) cands[chain[k + 1]].range.first else t.length
            rows.add(parseBlock(cands[i].groupValues[1].toInt(), t.substring(cands[i].range.last + 1, stop)))
        }
        val excluded = (0 until n).filter { it !in keep }.map { cands[it].groupValues[1].toInt() }
        val counts = rows.groupingBy { it.rank }.eachCount()
        for (r in rows) if ((counts[r.rank] ?: 0) > 1) r.issues.add("DUP_RANK")
        return TextParse(rows, excluded, emptyList())
    }

    /** 单个名次块解析（verify_full.local_parse_block，含布局 C 与 D 变体）。 */
    fun parseBlock(rank: Int, block: String): OcrRow {
        val issues = mutableListOf<String>()
        val first = LABEL_RE.find(block)
        var stop = first?.range?.first ?: block.indexOf("未使用")
        // OCR 偶尔把对手目标格排到进攻标签之前；目标格一定带百分比，
        // 只在"数字. 名字 ... %"同时出现时截断，避免误伤名字中的点号。
        val upto = if (stop >= 0) stop else block.length
        for (tgt in TGT_RE.findAll(block.substring(0, upto))) {
            val seg = block.substring(tgt.range.last + 1, minOf(tgt.range.last + 61, block.length))
            if (PCT_RE.containsMatchIn(seg)) { stop = tgt.range.first; break }
        }
        val prefix = if (stop >= 0) block.substring(0, stop) else block
        var name = cleanName(prefix)
        if (name.isNotEmpty() && NUMERIC_NAME_RE.matchEntire(name) != null) {
            name = ""; issues.add("NAME_NUMERIC")
        } else if (name.isEmpty()) issues.add("NAME_EMPTY")

        val labels = LABEL_RE.findAll(block).toList()
        var a1p: Int? = null; var a2p: Int? = null
        var a1t = ""; var a2t = ""
        var a1u = false; var a2u = false
        var layout = "A"
        var k1 = "missing"; var k2 = "missing"
        var p1: Int? = null; var p2: Int? = null
        var t1 = ""; var t2 = ""

        val pcts = { PCT_RE.findAll(block).map { it.groupValues[1].toInt() }.toList() }
        val tgts = { TGT_RE.findAll(block).map { it.groupValues[1] }.toList() }

        if (labels.size >= 2) {
            val s1 = block.substring(labels[0].range.last + 1, labels[1].range.first)
            val s2 = block.substring(labels[1].range.last + 1)
            val r1 = attack(s1); k1 = r1.first; p1 = r1.second; t1 = r1.third
            val r2 = attack(s2); k2 = r2.first; p2 = r2.second; t2 = r2.third
            val ps = pcts(); val ts = tgts()
            if (k1 == "missing" && block.contains("未使用") && ts.size == 1 && ps.isNotEmpty()) {
                // 布局 C：两个标签相邻，一个目标 + 未使用，另一条是 OCR 串行噪声。
                val posU = block.indexOf("未使用")
                val posT = block.indexOf(ts[0])
                if (posT < posU) { k1 = "used"; p1 = ps[0]; t1 = ts[0]; k2 = "unused"; p2 = 0; t2 = "" }
                else { k2 = "used"; p2 = ps[0]; t2 = ts[0]; k1 = "unused"; p1 = 0; t1 = "" }
                layout = "C"
            } else if (k1 == "missing" && block.contains("未使用") && ps.isEmpty() && ts.isEmpty()) {
                k1 = "unused"; k2 = "unused"; p1 = 0; p2 = 0; t1 = ""; t2 = ""
            } else if (k1 == "missing" && ps.size >= 2 && ts.size >= 2) {
                layout = "B"; a1p = ps[0]; a2p = ps[1]; a1t = ts[0]; a2t = ts[1]; k1 = "used"; k2 = "used"
            } else if (k2 == "missing" && block.contains("未使用")) {
                k2 = "unused"; p2 = 0; t2 = ""
            }
            if (layout == "A" && k1 == "used" && k2 == "used" &&
                (p1 == null || p2 == null) && !block.contains("未使用") && ps.size >= 2) {
                // 布局 D：两标签/目标在一格、两百分比在另一格，按顺序配对。
                layout = "B"; a1p = ps[ps.size - 2]; a2p = ps[ps.size - 1]
                a1t = t1.ifEmpty { ts.getOrElse(0) { "" } }
                a2t = t2.ifEmpty { ts.getOrElse(1) { "" } }
            }
        } else if (labels.size == 1) {
            val no = labels[0].groupValues[1].toInt()
            val r = attack(block.substring(labels[0].range.last + 1))
            if (no == 1) { k1 = r.first; p1 = r.second; t1 = r.third } else { k2 = r.first; p2 = r.second; t2 = r.third }
            val other = if (block.contains("未使用")) "unused" else "missing"
            if (no == 1) k2 = other else k1 = other
            val ps = pcts(); val ts = tgts()
            if (k1 == "used" && p1 == null && ps.isNotEmpty() && ts.isNotEmpty() && !block.contains("未使用")) {
                p1 = ps[0]
                if (t1.isEmpty()) t1 = ts[0]
            }
            if (!block.contains("未使用") && ps.size >= 2 && ts.size >= 2 &&
                ((k1 == "used" && k2 == "missing") || (k2 == "used" && k1 == "missing"))) {
                layout = "B"; a1p = ps[0]; a2p = ps[1]; a1t = ts[0]; a2t = ts[1]; k1 = "used"; k2 = "used"
            }
        } else {
            if (block.contains("未使用")) {
                k1 = "unused"; k2 = "unused"; p1 = 0; p2 = 0; t1 = ""; t2 = ""
            } else {
                val ps = pcts(); val ts = tgts()
                if (ps.size >= 2 && ts.size >= 2) {
                    layout = "B"; a1p = ps[0]; a2p = ps[1]; a1t = ts[0]; a2t = ts[1]; k1 = "used"; k2 = "used"
                } else issues.add("NO_LABEL")
            }
        }

        if (layout == "A") {
            val fields = listOf(Triple(k1, p1, t1), Triple(k2, p2, t2))
            for ((idx0, f) in fields.withIndex()) {
                val idx = idx0 + 1
                val (k, p, t) = f
                when (k) {
                    "unused" -> if (idx == 1) { a1u = true; a1p = 0; a1t = "" } else { a2u = true; a2p = 0; a2t = "" }
                    "missing" -> issues.add("MISSING_A" + idx)
                    else -> {
                        if (p == null) issues.add("MISSING_PCT_A" + idx)
                        if (t.isEmpty()) issues.add("MISSING_TARGET_A" + idx)
                        if (idx == 1) { a1p = p; a1t = t } else { a2p = p; a2t = t }
                    }
                }
            }
        }
        if (layout == "C") {
            val fields = listOf(Triple(k1, p1, t1), Triple(k2, p2, t2))
            for ((idx0, f) in fields.withIndex()) {
                val idx = idx0 + 1
                val (k, p, t) = f
                if (k == "used") {
                    if (idx == 1) { a1p = p; a1t = t } else { a2p = p; a2t = t }
                } else if (k == "unused") {
                    if (idx == 1) { a1u = true; a1p = 0; a1t = "" } else { a2u = true; a2p = 0; a2t = "" }
                }
            }
        }

        a1p?.let { if (it !in 0..100) issues.add("PCT_RANGE_A1") }
        a2p?.let { if (it !in 0..100) issues.add("PCT_RANGE_A2") }
        if (a1t.isNotEmpty() && (a1t.toIntOrNull() !in 1..50)) issues.add("TGT_RANGE_A1")
        if (a2t.isNotEmpty() && (a2t.toIntOrNull() !in 1..50)) issues.add("TGT_RANGE_A2")

        return OcrRow(rank = rank, name = name, a1p = a1p, a2p = a2p, a1t = a1t, a2t = a2t,
            a1u = a1u, a2u = a2u, labels = labels.size, layout = layout, issues = issues)
    }

    /** 结构校验（verify_full.validate 逐行移植）。 */
    fun validate(rows: MutableList<OcrRow>, nMembers: Int) {
        for (r in rows) {
            if (r.a1u && r.a2u) r.issues.add("BOTH_UNUSED")
            // Python 原判断为恒假（labels ∈ (0,2) 或 labels==1 时永不触发），保真移植。
            if (r.labels != 0 && r.labels != 2 && r.labels != 1) r.issues.add("LABEL_COUNT")
            if (r.a1t.isNotEmpty() && (r.a1t.toIntOrNull() !in 1..nMembers)) r.issues.add("TGT_OUT_OF_RANGE_A1")
            if (r.a2t.isNotEmpty() && (r.a2t.toIntOrNull() !in 1..nMembers)) r.issues.add("TGT_OUT_OF_RANGE_A2")
        }
        val ranks = rows.map { it.rank }
        for (i in 0 until ranks.size - 1) {
            val a = ranks[i]; val b = ranks[i + 1]
            if (b != a + 1) rows[ranks.indexOf(b)].issues.add("RANK_GAP")
        }
    }
}
