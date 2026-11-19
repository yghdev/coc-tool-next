package cococr

/**
 * OCR 返回的 HTML 表格还原成逻辑成员行（ocr_table.py 逐行移植）。
 * 只依赖单元格内容和 rowspan，不依赖文本顺序、点号或固定布局。
 * 非表格输入返回空列表，由调用方回退到文本解析。
 */
object Table {
    private val RANK_RE = Regex("""^\s*(\d{1,2})\s*[.、]?\s*$""")
    private val TROPHY_RE = Regex("""^\s*(\d{1,4})\s*$""")
    private val LABEL_RE = Regex("""^第\s*[12]\s*次进攻$""")
    private val UNUSED_RE = Regex("""^未使用$""")
    private val PCT_RE = Regex("""^\s*(\d{1,3})\s*%\s*[★☆]*\s*$""")
    private val TARGET_FULL_RE = Regex("""^\s*(\d{1,2})\s*[.、]\s*(.+?)\s*(\d{1,3})\s*%(?:\s*[★☆]+)?\s*$""")
    private val TARGET_HEAD_RE = Regex("""^\s*(\d{1,2})\s*[.、]\s*(.+?)\s*$""")
    private val STAR_RE = Regex("""^\s*\d+\s*[★☆]+\s*$""")
    private val ROLE_RE = Regex("""副首领|首领|长老|成员""")

    class Cell internal constructor(val cid: Int) {
        var text: String = ""
        var rowspan: Int = 1
        var colspan: Int = 1
    }

    private class GridRow {
        val cells = arrayOfNulls<Cell?>(0)
    }

    // ---------- 简易 HTML 表格扫描（对应 _TableHTMLParser，convert_charrefs=True） ----------

    private fun decodeEntities(s: String): String {
        if ('&' !in s) return s
        val named = mapOf(
            "nbsp" to "\u00a0", "amp" to "&", "lt" to "<", "gt" to ">",
            "quot" to "\"", "apos" to "'", "mdash" to "\u2014", "ndash" to "\u2013",
        )
        val sb = StringBuilder()
        var i = 0
        while (i < s.length) {
            val c = s[i]
            if (c != '&') { sb.append(c); i++; continue }
            val semi = s.indexOf(';', i)
            if (semi == -1 || semi - i > 10) { sb.append(c); i++; continue }
            val body = s.substring(i + 1, semi)
            if (body.isEmpty()) { sb.append(c); i++; continue }
            val rep: String? = when {
                body[0] == '#' && body.length >= 2 -> {
                    val n = if (body[1] == 'x' || body[1] == 'X')
                        body.substring(2).toIntOrNull(16) else body.substring(1).toIntOrNull()
                    n?.let { if (it in 1..0x10FFFF) String(Character.toChars(it)) else null }
                }
                else -> named[body.lowercase()]
            }
            if (rep == null) { sb.append(c); i++; continue }
            sb.append(rep); i = semi + 1
        }
        return sb.toString()
    }

    private fun attrsOf(tag: String): Map<String, String?> {
        val out = mutableMapOf<String, String?>()
        var i = 0
        // 跳过 tag 名
        while (i < tag.length && !tag[i].isWhitespace()) i++
        while (i < tag.length) {
            while (i < tag.length && tag[i].isWhitespace()) i++
            if (i >= tag.length) break
            val start = i
            while (i < tag.length && tag[i] != '=' && !tag[i].isWhitespace()) i++
            val name = tag.substring(start, i).lowercase()
            while (i < tag.length && tag[i].isWhitespace()) i++
            var value: String? = null
            if (i < tag.length && tag[i] == '=') {
                i++
                while (i < tag.length && tag[i].isWhitespace()) i++
                if (i < tag.length && (tag[i] == '"' || tag[i] == '\'')) {
                    val q = tag[i]; i++
                    val vs = i
                    while (i < tag.length && tag[i] != q) i++
                    value = tag.substring(vs, i); i++
                } else {
                    val vs = i
                    while (i < tag.length && !tag[i].isWhitespace()) i++
                    value = tag.substring(vs, i)
                }
            }
            if (name.isNotEmpty()) out[name] = value
        }
        return out
    }

    private fun cellNum(kv: Map<String, String?>, name: String): Int =
        (kv[name] ?: "1").trim().toIntOrNull()?.coerceIn(1, 20) ?: 1

    private class Scanner {
        val rows = mutableListOf<MutableList<Cell>>()
        var row = mutableListOf<Cell>()
        var cell: Cell? = null
        var nextId = 0

        fun newCell(attrs: Map<String, String?>) {
            cell = Cell(nextId++).apply {
                rowspan = cellNum(attrs, "rowspan")
                colspan = cellNum(attrs, "colspan")
            }
        }

        fun finishCell() {
            val c = cell ?: return
            cell = null
            var text = c.text.replace("\u00a0", " ")
            text = text.replace(Regex("[ \t]+"), " ")
            text = text.split("\n").filter { it.trim { ch -> ch.isWhitespace() }.isNotEmpty() }
                .joinToString("\n") { it.trim { ch -> ch.isWhitespace() } }
            c.text = text.trim { ch -> ch.isWhitespace() }
            row.add(c)
        }

        fun finishRow() {
            finishCell()
            if (row.isNotEmpty()) { rows.add(row); row = mutableListOf() }
        }
    }

    private fun scanTables(text: String): List<List<Cell>> {
        val sc = Scanner()
        var i = 0
        val n = text.length
        while (i < n) {
            val lt = text.indexOf('<', i)
            if (lt == -1) {
                if (sc.cell != null) sc.cell!!.text += decodeEntities(text.substring(i))
                break
            }
            if (lt > i && sc.cell != null) sc.cell!!.text += decodeEntities(text.substring(i, lt))
            val gt = text.indexOf('>', lt)
            if (gt == -1) {
                if (sc.cell != null) sc.cell!!.text += decodeEntities(text.substring(lt))
                break
            }
            val rawTag = text.substring(lt + 1, gt)
            val selfClose = rawTag.endsWith("/")
            val body = if (selfClose) rawTag.dropLast(1) else rawTag
            var k = 0
            while (k < body.length && !body[k].isWhitespace() && body[k] != '=') k++
            val tag = body.substring(0, k).lowercase()
            when (tag) {
                "tr" -> sc.finishRow()
                "td", "th" -> { sc.finishCell(); sc.newCell(attrsOf(body)) }
                "br" -> { sc.cell?.let { it.text += "\n" } }
                else -> {}
            }
            if (selfClose && (tag == "td" || tag == "th")) sc.finishCell()
            i = gt + 1
        }
        sc.finishRow()
        return sc.rows
    }

    // ---------- rowspan 展开 ----------
    internal fun expandRows(rows: List<List<Cell>>): List<Array<Cell?>> {
        val grid = mutableListOf<Array<Cell?>>()
        for ((r, row) in rows.withIndex()) {
            while (grid.size <= r) grid.add(arrayOfNulls(0))
            var c = 0
            for (cell in row) {
                while (c < grid[r].size && grid[r][c] != null) c++
                for (dr in 0 until cell.rowspan) {
                    val rr = r + dr
                    while (grid.size <= rr) grid.add(arrayOfNulls(0))
                    val target = grid[rr]
                    val need = c + cell.colspan
                    if (target.size < need) {
                        grid[rr] = target + arrayOfNulls<Cell?>(need - target.size)
                    }
                    val tr = grid[rr]
                    for (dc in 0 until cell.colspan) {
                        if (tr[c + dc] == null) tr[c + dc] = cell
                    }
                }
                c += cell.colspan
            }
        }
        return grid
    }

    private fun rankOf(row: Array<Cell?>): Pair<Int, Cell>? {
        val first = row.firstOrNull { it != null && it.text.trim { ch -> ch.isWhitespace() }.isNotEmpty() } ?: return null
        val m = RANK_RE.matchEntire(first.text) ?: return null
        val rank = m.groupValues[1].toIntOrNull() ?: return null
        return if (rank in 1..50) rank to first else null
    }

    private fun groupRows(grid: List<Array<Cell?>>): List<List<Array<Cell?>>> {
        val groups = mutableListOf<List<Array<Cell?>>>()
        var current = mutableListOf<Array<Cell?>>()
        var prevRank = -1
        var prevCell: Cell? = null
        for (row in grid) {
            val found = rankOf(row)
            if (found != null) {
                val (rank, cell) = found
                val same = current.isNotEmpty() && (rank == prevRank || cell === prevCell)
                if (same) current.add(row)
                else {
                    if (current.isNotEmpty()) groups.add(current)
                    current = mutableListOf(row)
                }
                prevRank = rank
                prevCell = cell
            } else if (current.isNotEmpty()) current.add(row)
        }
        if (current.isNotEmpty()) groups.add(current)
        return groups
    }

    private fun uniqueCells(group: List<Array<Cell?>>): List<Cell> {
        val seen = mutableSetOf<Int>()
        val out = mutableListOf<Cell>()
        for (row in group) for (cell in row) {
            if (cell != null && seen.add(cell.cid)) out.add(cell)
        }
        return out
    }

    private fun cleanName(text: String): String {
        var s = text.trim { ch -> isUnicodeSpace(ch) }
        s = stripLeadingTrophy(s)
        s = ROLE_RE.split(s).first()
        s = collapseSpaces(s).trim { ch -> isUnicodeSpace(ch) }
        s = s.trim { ch -> " .,，。、;；".contains(ch) }
        return s
    }

    private class Marker(val kind: String, val target: Int, var pct: Int?)

    private fun parseGroup(group: List<Array<Cell?>>): OcrRow? {
        val cells = uniqueCells(group)
        val parts = mutableListOf<String>()
        for (cell in cells) for (line in cell.text.split("\n")) {
            val l = line.trim { ch -> ch.isWhitespace() }
            if (l.isNotEmpty()) parts.add(l)
        }
        if (parts.isEmpty()) return null

        var rankText: String? = null
        var rank = -1
        for (p in parts) {
            val m = RANK_RE.matchEntire(p) ?: continue
            val v = m.groupValues[1].toIntOrNull() ?: continue
            if (v in 1..50) { rank = v; rankText = p; break }
        }
        if (rank == -1) return null

        // 总星数单元格：首物理行中 rowspan>=2、纯数字 0..6（可带★☆）的最后一格。
        // 排除:rank(带点或>6)、奖杯(3位)、每次进攻星数(非 rowspan 格)。
        var starsText: Int? = null
        run {
            val row0 = group[0]
            var labelIdx = -1
            for ((ci, c) in row0.withIndex()) {
                if (c != null && c.text.contains("第1次进攻")) { labelIdx = ci; break }
            }
            for (ci in row0.indices.reversed()) {
                if (ci <= labelIdx) break
                val c = row0[ci] ?: continue
                if (c.rowspan < 2) continue
                val m = Regex("""^(\d{1,2})\s*[★☆]*$""").matchEntire(c.text.trim { it.isWhitespace() }) ?: continue
                val v = m.groupValues[1].toIntOrNull() ?: continue
                if (v in 0..6) { starsText = v; break }
            }
        }

        var trophyIdx = -1
        for ((i, p) in parts.withIndex()) {
            if (p == rankText) continue
            if (TROPHY_RE.matchEntire(p) != null) { trophyIdx = i; break }
        }

        var name = ""
        for ((i, p) in parts.withIndex()) {
            if (i == trophyIdx || p == rankText) continue
            if (LABEL_RE.matchEntire(p) != null || UNUSED_RE.matchEntire(p) != null ||
                PCT_RE.matchEntire(p) != null || STAR_RE.matchEntire(p) != null) continue
            if (TARGET_FULL_RE.matchEntire(p) != null || TARGET_HEAD_RE.matchEntire(p) != null) continue
            val cand = cleanName(p)
            if (cand.isNotEmpty()) { name = cand; break }
        }
        if (name.isEmpty()) {
            for (p in parts) {
                if (p == rankText || TROPHY_RE.matchEntire(p) != null) continue
                if (LABEL_RE.matchEntire(p) != null || UNUSED_RE.matchEntire(p) != null ||
                    PCT_RE.matchEntire(p) != null || STAR_RE.matchEntire(p) != null ||
                    TARGET_FULL_RE.matchEntire(p) != null || TARGET_HEAD_RE.matchEntire(p) != null) continue
                name = cleanName(p)
                if (name.isNotEmpty()) break
            }
        }

        val markers = mutableListOf<Marker>()
        val pcts = mutableListOf<Int>()
        for (p in parts) {
            if (UNUSED_RE.matchEntire(p) != null) { markers.add(Marker("unused", 0, 0)); continue }
            val tf = TARGET_FULL_RE.matchEntire(p)
            if (tf != null) { markers.add(Marker("target", tf.groupValues[1].toInt(), tf.groupValues[3].toInt())); continue }
            val th = TARGET_HEAD_RE.matchEntire(p)
            if (th != null) { markers.add(Marker("target", th.groupValues[1].toInt(), null)); continue }
            val pc = PCT_RE.matchEntire(p)
            if (pc != null) pcts.add(pc.groupValues[1].toInt())
        }
        var pi = 0
        for (mk in markers) {
            if (mk.kind == "target" && mk.pct == null && pi < pcts.size) {
                mk.pct = pcts[pi]; pi++
            }
        }
        if (markers.size == 1 && markers[0].kind == "unused") markers.add(Marker("unused", 0, 0))

        var a1p: Int? = null; var a2p: Int? = null
        var a1t = ""; var a2t = ""
        var a1u = false; var a2u = false
        val issues = mutableListOf<String>()
        if (name.isEmpty()) issues.add("NAME_EMPTY")
        if (name.isNotEmpty() && Regex("""\d{1,5}""").matchEntire(name) != null) {
            name = ""; issues.add("NAME_NUMERIC")
        }
        for ((idx0, mk) in markers.take(2).withIndex()) {
            val idx = idx0 + 1
            if (mk.kind == "unused") {
                if (idx == 1) { a1u = true; a1p = 0; a1t = "" } else { a2u = true; a2p = 0; a2t = "" }
            } else {
                if (idx == 1) { a1p = mk.pct; a1t = mk.target.toString() }
                else { a2p = mk.pct; a2t = mk.target.toString() }
                if (mk.pct == null) issues.add("MISSING_PCT_A" + idx)
            }
        }
        if (markers.size < 2) issues.add("MISSING_A2")

        return OcrRow(
            rank = rank, name = name, a1p = a1p, a2p = a2p, a1t = a1t, a2t = a2t,
            a1u = a1u, a2u = a2u,
            labels = if (markers.size >= 2) 2 else if (markers.size == 1) 1 else 0,
            layout = "T", issues = issues, starsText = starsText,
        )
    }

    /** 从 OCR 文本中的 HTML 表格还原逻辑行；非表格输入返回空列表。 */
    fun parseTableRows(text: String): List<OcrRow> {
        if (!text.lowercase().contains("<table")) return emptyList()
        val rows = mutableListOf<OcrRow>()
        for (group in groupRows(expandRows(scanTables(text)))) {
            parseGroup(group)?.let { rows.add(it) }
        }
        return rows.sortedBy { it.rank }
    }
}
