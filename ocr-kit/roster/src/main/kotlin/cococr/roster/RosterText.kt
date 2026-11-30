package cococr.roster

/**
 * 花名册 OCR 文本解析：三种输入形态。
 *
 * - [parseFullPanel]：A 路线，一整段面板的 OCR（HTML 表格或纯文本按行块）；
 * - [parseCellText]：B 路线，单个「名次 + 名字 + 职位」格子的 OCR；
 * - [parseSheet]：C 路线，拼接网格的 OCR（按格顺序回填到 [RosterCellSlot]）。
 *
 * 名字只做清洗，不做模糊替换；可疑名提示由 App 的 domain 层负责。
 */
object RosterText {

    data class Cell(val rank: Int?, val name: String, val role: String)

    private val ROLE_REGEX = Regex("(?i)(副首领|首领|长老|长者|成员|coleader|leader|elder|member)")
    private val RANK_PREFIX = Regex("^\\s*(\\d{1,2})(?:[.、]\\s*|\\s+)")
    private val RANK_START = Regex("^\\s*\\d{1,2}(?:[.、]|\\s)")
    private val JUNK = Regex("^[\\d\\s%★☆.,，。:：-]+$")

    fun normalizeRole(raw: String): String? = when (raw.trim().lowercase()) {
        "首领", "leader" -> "首领"
        "副首领", "coleader" -> "副首领"
        "长老", "长者", "elder" -> "长老"
        "成员", "member" -> "成员"
        else -> null
    }

    fun cleanName(raw: String): String {
        var s = raw.replace('\u00A0', ' ').trim()
        s = s.replace(Regex("[ \\t]+"), " ")
        // 名字里的「.」「。」「，」可能是名字本身（夯. / 牛。 / 小样，我就这样），不能当句末标点删掉。
        return s
    }

    /** 解析一行：提取名次、职位、名字。只有职位/名次的行返回 name 为空。 */
    fun parseLine(line: String): Cell? {
        val raw = line.replace('\u00A0', ' ').trim()
        if (raw.isEmpty()) return null
        if (raw.contains("近期增援") || raw.contains("近期收到")) return null
        if (raw.contains("最近登") || raw.contains("天前登") || raw.contains("周前登") || raw.contains("月前登") || raw.contains("新成员")) return null
        // 表格里名次常单独占一格，只有「1」「14.」这种纯数字（1..50）。
        val rankOnly = Regex("^\\s*(\\d{1,2})\\s*[.、]?\\s*$").matchEntire(raw)
        if (rankOnly != null) {
            val value = rankOnly.groupValues[1].toIntOrNull()
            if (value != null && value in 1..50) return Cell(value, "", "")
        }
        val roleMatch = ROLE_REGEX.find(raw)
        val role = roleMatch?.value?.let(::normalizeRole) ?: ""
        var rest = if (roleMatch != null) raw.removeRange(roleMatch.range).trim() else raw
        val rankMatch = RANK_PREFIX.find(rest)
        val rank = rankMatch?.groupValues?.get(1)?.toIntOrNull()
        if (rankMatch != null && rank != null) rest = rest.substring(rankMatch.range.last + 1).trim()
        val name = cleanName(rest)
        if (name.isEmpty() || JUNK.matches(name)) {
            return if (role.isNotEmpty() || rank != null) Cell(rank, "", role) else null
        }
        return Cell(rank, name, role)
    }

    /** 单格：名字与职位可能分两行。 */
    fun parseCellText(text: String): Cell {
        val lines = text.split(Regex("\\r\\n|\\r|\\n")).map { it.trim() }.filter { it.isNotEmpty() }
        var rank: Int? = null
        var role = ""
        val names = ArrayList<String>()
        for (line in lines) {
            val cell = parseLine(line) ?: continue
            if (cell.rank != null && rank == null) rank = cell.rank
            if (cell.role.isNotEmpty()) role = cell.role
            if (cell.name.isNotEmpty()) names += cell.name
        }
        return Cell(rank, names.firstOrNull() ?: "", role)
    }

    /** A 路线：整段面板。优先 HTML 表格，其次按行块。 */
    fun parseFullPanel(text: String): List<RosterLine> {
        if (text.contains("<table", ignoreCase = true)) {
            val out = ArrayList<RosterLine>()
            for (cells in RosterHtml.tableRows(text)) {
                val parsed = rowFromCells(cells) ?: continue
                out += RosterLine(
                    rank = parsed.rank ?: (out.size + 1),
                    name = parsed.name,
                    role = parsed.role,
                    rankFromOcr = parsed.rank != null,
                )
            }
            if (out.isNotEmpty()) return out
        }
        return parsePlainBlocks(text)
    }

    private fun rowFromCells(cells: List<String>): Cell? {
        var rank: Int? = null
        var role = ""
        val names = ArrayList<String>()
        for (cell in cells) {
            for (line in cell.split('\n')) {
                val parsed = parseLine(line) ?: continue
                if (parsed.rank != null && rank == null) rank = parsed.rank
                if (parsed.role.isNotEmpty()) role = parsed.role
                if (parsed.name.isNotEmpty()) names += parsed.name
            }
        }
        val name = names.firstOrNull() ?: return null
        return Cell(rank, name, role)
    }

    private fun parsePlainBlocks(text: String): List<RosterLine> {
        val out = ArrayList<RosterLine>()
        var rank: Int? = null
        var name = ""
        var role = ""
        fun flush() {
            if (name.isNotEmpty()) out += RosterLine(rank ?: (out.size + 1), name, role, rankFromOcr = rank != null)
            rank = null; name = ""; role = ""
        }
        for (raw in text.split(Regex("\\r\\n|\\r|\\n"))) {
            val line = raw.trim()
            if (line.isEmpty()) { flush(); continue }
            val cell = parseLine(line) ?: continue
            if (cell.rank != null) { flush(); rank = cell.rank }
            if (cell.name.isNotEmpty() && name.isEmpty()) name = cell.name
            if (cell.role.isNotEmpty()) role = cell.role
        }
        flush()
        return out
    }

    /** C 路线：网格文本按顺序回填。 */
    fun parseSheet(text: String, slots: List<RosterCellSlot>): List<RosterLine> {
        val cells: List<String> = if (text.contains("<table", ignoreCase = true)) {
            RosterHtml.tableRows(text).flatten()
        } else {
            splitPlainCells(text)
        }
        val out = ArrayList<RosterLine>()
        cells.forEachIndexed { index, cellText ->
            val slot = slots.getOrNull(index) ?: return@forEachIndexed
            val cell = parseCellText(cellText)
            if (cell.name.isEmpty()) return@forEachIndexed
            out += RosterLine(
                rank = cell.rank ?: (slot.frameRow + 1),
                name = cell.name,
                role = cell.role,
                source = "${slot.frame}#${slot.frameRow}",
                rankFromOcr = cell.rank != null,
            )
        }
        return out
    }

    /** 纯文本按「名次行」切格：每个名次行开启一个新格子。 */
    private fun splitPlainCells(text: String): List<String> {
        val cells = ArrayList<String>()
        val current = StringBuilder()
        fun flush() {
            if (current.isNotEmpty()) {
                cells += current.toString().trim()
                current.clear()
            }
        }
        for (raw in text.split(Regex("\\r\\n|\\r|\\n"))) {
            val line = raw.trim()
            if (line.isEmpty()) continue
            if (RANK_START.containsMatchIn(line)) {
                flush()
                current.appendLine(line)
            } else {
                current.appendLine(line)
            }
        }
        flush()
        return cells
    }
}

/** 极简 HTML 表格读取：只处理 tr/td/th/br，足够 Qwen table_parsing 的输出。 */
object RosterHtml {
    fun tableRows(html: String): List<List<String>> {
        val rows = ArrayList<List<String>>()
        for (rowMatch in Regex("(?is)<tr[^>]*>(.*?)</tr>").findAll(html)) {
            val cells = Regex("(?is)<t[dh][^>]*>(.*?)</t[dh]>")
                .findAll(rowMatch.groupValues[1])
                .map { cleanCell(it.groupValues[1]) }
                .toList()
            if (cells.isNotEmpty()) rows += cells
        }
        return rows
    }

    private fun cleanCell(raw: String): String {
        var s = raw.replace(Regex("(?i)<br\\s*/?>"), "\n")
        s = s.replace(Regex("(?is)<[^>]+>"), "")
        s = s.replace("&nbsp;", " ").replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">")
            .replace("&quot;", "\u0022").replace("&#39;", "'")
        s = s.replace(Regex("[ \\t]+"), " ")
        return s.split('\n').map { it.trim() }.filter { it.isNotEmpty() }.joinToString("\n").trim()
    }
}
