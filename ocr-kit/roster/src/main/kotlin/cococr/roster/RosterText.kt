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

    /** 名次未知。绝不回退成行号：行号在缺行时会整体偏移。 */
    const val UNKNOWN_RANK: Int = -1

    data class Cell(
        val rank: Int?,
        val name: String,
        val role: String,
        val donated: Int? = null,
        val received: Int? = null,
    )

    /** 带标签的行（新提示词格式）：名次：12 / 名字：落霞 / 职位：长老 / 近期增援：41 / 近期收到：4669。 */
    private val LABELED = Regex("^\\s*(名次|排名|名字|职位|近期增援|增援|近期收到|收到)\\s*[:：]\\s*(.*)$")

    private fun labeledKey(raw: String): String? = LABELED.find(raw)?.groupValues?.get(1)?.let { key ->
        when (key) {
            "名次", "排名" -> "rank"
            "名字" -> "name"
            "职位" -> "role"
            "近期增援", "增援" -> "donated"
            "近期收到", "收到" -> "received"
            else -> null
        }
    }

    private fun labeledValue(raw: String): String = LABELED.find(raw)?.groupValues?.get(2)?.trim().orEmpty()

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

    /** 单格：名字与职位可能分两行。优先按「标签：值」格式解析（新提示词），否则退回旧的三行格式。 */
    fun parseCellText(text: String): Cell {
        val lines = text.split(Regex("\\r\\n|\\r|\\n")).map { it.trim() }.filter { it.isNotEmpty() }
        parseLabeledCell(lines)?.let { return it }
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

    /**
     * 「标签：值」格式解析。
     *
     * 至少要认出一个标签才走这条路：模型偶尔仍按旧格式输出，那时交给旧解析。
     * 名字缺失返回 null，与旧路径一致——没有名字的行不能进花名册。
     */
    private fun parseLabeledCell(lines: List<String>): Cell? {
        val values = LinkedHashMap<String, String>()
        for (line in lines) {
            val key = labeledKey(line) ?: continue
            values[key] = labeledValue(line)
        }
        if (values.isEmpty()) return null
        val name = cleanName(values["name"].orEmpty())
        if (name.isEmpty()) return null
        val rank = parseCount(values["rank"])?.takeIf { it in 1..50 }
        val role = values["role"]?.let { normalizeRole(it) } ?: ""
        return Cell(rank, name, role, parseCount(values["donated"]), parseCount(values["received"]))
    }

    /** 提取数字（容忍「4 340」「4,340」这类千位分隔）；没有数字返回 null。 */
    fun parseCount(raw: String?): Int? {
        if (raw.isNullOrBlank()) return null
        val digits = raw.replace(",", "").replace("，", "").replace(" ", "").replace("\u00A0", "")
        return Regex("\\d{1,7}").find(digits)?.value?.toIntOrNull()
    }

    /** A 路线：整段面板。优先 HTML 表格，其次按行块。 */
    fun parseFullPanel(text: String): List<RosterLine> {
        if (text.contains("<table", ignoreCase = true)) {
            val out = ArrayList<RosterLine>()
            for (cells in RosterHtml.tableRows(text)) {
                val parsed = rowFromCells(cells) ?: continue
                out += RosterLine(
                    // 名次未知就留 -1，不拿「第几个格子」冒充名次（缺格会让后续名次整体偏移）。
                    rank = parsed.rank ?: UNKNOWN_RANK,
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
            if (name.isNotEmpty()) out += RosterLine(rank ?: UNKNOWN_RANK, name, role, rankFromOcr = rank != null)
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
                rank = cell.rank ?: UNKNOWN_RANK,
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
