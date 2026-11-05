package com.cocwar.next.domain.cloud

import com.cocwar.next.domain.model.Role
import com.cocwar.next.domain.rule.roster.RoleNormalizer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** 云端识别出的一次进攻；[opponentRank] null = 未记录，[rawStars] null = 未提供。 */
data class CloudAttackRow(
    val destruction: Int,
    val opponentRank: Int?,
    val rawStars: Int?,
) {
    init {
        require(destruction == -1 || destruction in 0..100) { "摧毁率必须为 -1 或 0..100：$destruction" }
        require(opponentRank == null || opponentRank in 1..50) { "对手序号必须为 1..50 或 null：$opponentRank" }
        require(rawStars == null || rawStars in 0..3) { "原始星数必须为 0..3 或 null：$rawStars" }
    }
}

/** 云端识别出的一名战报成员；[rank] 是截图行序（1..100），[totalStars] -1 = 看不清。 */
data class CloudWarRow(
    val rank: Int,
    val name: String,
    val totalStars: Int,
    val attacks: List<CloudAttackRow>,
) {
    init {
        require(rank in 1..MAX_WAR_RANK) { "排名必须在 1..$MAX_WAR_RANK：$rank" }
        require(name.isNotBlank()) { "成员名不能为空" }
        require(totalStars == -1 || totalStars in 0..6) { "总星数必须为 -1 或 0..6：$totalStars" }
        require(attacks.size <= 2) { "一名成员最多 2 次进攻：${attacks.size}" }
    }

    companion object {
        const val MAX_WAR_RANK: Int = 100
    }
}

/** 云端识别出的一名花名册成员；[role] 无法识别时按 MEMBER。 */
data class CloudRosterRow(
    val name: String,
    val role: Role,
) {
    init {
        require(name.isNotBlank()) { "成员名不能为空" }
    }
}

/** 云端回复解析结果：不抛异常，失败带可直接展示的中文 message。 */
sealed interface CloudParseResult<out T> {
    data class Success<T>(val value: T) : CloudParseResult<T>
    data class Failure(val message: String) : CloudParseResult<Nothing>
}

/**
 * 云端模型回复 → 结构化行（PRD FR-7.2 / M4 云通道）。
 *
 * 模型输出是 JSON，但实际会混入 Markdown 围栏、前后解释文字，Qwen 还会偶发漏掉
 * 行对象的起始 `{`（例如 `"rows":[ {...}, "rank":2, ...]`）。
 * 本解析器先做「提取 JSON 区域 + 补漏 `{` + 宽松解析」，再按固定契约逐字段校验；
 * 任何行不合法都返回 [CloudParseResult.Failure]，不产出半份数据。
 */
object CloudResponseParser {

    private val json = Json { isLenient = true }

    /** 尾部图标误识别字（PRD 4.6.1 展示名容错思路）：只允许出现在名字末尾时剥离。 */
    private const val TRAILING_ICON_CHARS = "目自信用"

    // ---------------------------------------------------------------------
    // 战报
    // ---------------------------------------------------------------------

    fun parseWar(content: String): CloudParseResult<List<CloudWarRow>> {
        val jsonText = extractJson(content)
            ?: return CloudParseResult.Failure("模型回复里没有找到 JSON：需要 {\"rows\":[...]} 或 JSON 数组")
        val repaired = repairMissingRowBraces(jsonText, firstKey = "rank")
        val root = parseJson(repaired)
            ?: return CloudParseResult.Failure("JSON 解析失败：模型输出不是合法 JSON")

        val rowsElement = when (root) {
            is JsonObject -> root["rows"]
            is JsonArray -> root
            else -> null
        }
        if (rowsElement !is JsonArray) {
            return CloudParseResult.Failure("JSON 缺少 rows 数组：需要 {\"rows\":[...]}")
        }

        val rows = mutableListOf<CloudWarRow>()
        rowsElement.forEachIndexed { index, element ->
            when (val parsed = parseWarRow(element, index + 1)) {
                is Parsed.Ok -> rows += parsed.value
                is Parsed.Err -> return CloudParseResult.Failure(parsed.message)
            }
        }
        if (rows.isEmpty()) return CloudParseResult.Failure("rows 为空：没有识别到任何成员")
        rows.groupBy { it.rank }.values.firstOrNull { it.size > 1 }?.let { duplicated ->
            return CloudParseResult.Failure("rank 重复：${duplicated.first().rank}（同一场排名必须唯一）")
        }
        return CloudParseResult.Success(rows.sortedBy { it.rank })
    }

    /** 行级解析结果（内部用，避免对象级可变状态，保证解析器是纯函数）。 */
    private sealed interface Parsed<out T> {
        data class Ok<T>(val value: T) : Parsed<T>
        data class Err(val message: String) : Parsed<Nothing>
    }

    private fun parseWarRow(element: JsonElement, rowNumber: Int): Parsed<CloudWarRow> {
        fun fail(message: String): Parsed<CloudWarRow> = Parsed.Err("第 $rowNumber 行：$message")

        val obj = element as? JsonObject ?: return fail("不是 JSON 对象")
        val rank = obj.intOrNull("rank") ?: return fail("缺少 rank")
        if (rank !in 1..CloudWarRow.MAX_WAR_RANK) {
            return fail("rank 超出 1..${CloudWarRow.MAX_WAR_RANK}：$rank")
        }
        val rawName = obj.stringOrNull("name") ?: return fail("缺少 name")
        val name = cleanName(rawName)
        if (name.isEmpty()) return fail("name 为空")
        val totalStars = obj.intOrNull("totalStars") ?: return fail("缺少 totalStars")
        if (totalStars != -1 && totalStars !in 0..6) {
            return fail("totalStars 超出 -1..6：$totalStars")
        }

        val attacksElement = obj["attacks"]
        val attacks = mutableListOf<CloudAttackRow>()
        if (attacksElement != null) {
            if (attacksElement !is JsonArray) return fail("attacks 不是数组")
            if (attacksElement.size > 2) return fail("attacks 超过 2 个：${attacksElement.size}")
            attacksElement.forEachIndexed { attackIndex, attackElement ->
                when (val parsed = parseAttack(attackElement, rowNumber, attackIndex + 1)) {
                    is Parsed.Ok -> attacks += parsed.value
                    is Parsed.Err -> return Parsed.Err(parsed.message)
                }
            }
        }
        return Parsed.Ok(
            CloudWarRow(rank = rank, name = name, totalStars = totalStars, attacks = attacks),
        )
    }

    private fun parseAttack(
        element: JsonElement,
        rowNumber: Int,
        attackNumber: Int,
    ): Parsed<CloudAttackRow> {
        fun fail(message: String): Parsed<CloudAttackRow> =
            Parsed.Err("第 $rowNumber 行第 $attackNumber 次进攻：$message")

        val obj = element as? JsonObject ?: return fail("不是 JSON 对象")
        val destruction = obj.intOrNull("destruction") ?: return fail("缺少 destruction")
        if (destruction != -1 && destruction !in 0..100) {
            return fail("destruction 超出 -1..100：$destruction")
        }
        val opponentRank = obj.optionalInt("opponentRank")
        if (opponentRank != null && opponentRank !in 1..50) {
            return fail("opponentRank 必须为 1..50 或 null：$opponentRank")
        }
        val rawStars = obj.optionalInt("rawStars")
        if (rawStars != null && rawStars !in 0..3) {
            return fail("rawStars 必须为 0..3 或 null：$rawStars")
        }
        return Parsed.Ok(
            CloudAttackRow(destruction = destruction, opponentRank = opponentRank, rawStars = rawStars),
        )
    }

    // ---------------------------------------------------------------------
    // 花名册
    // ---------------------------------------------------------------------

    fun parseRoster(content: String): CloudParseResult<List<CloudRosterRow>> {
        val jsonText = extractJson(content)
            ?: return CloudParseResult.Failure("模型回复里没有找到 JSON：需要 {\"members\":[...]} 或 JSON 数组")
        val repaired = repairMissingRowBraces(jsonText, firstKey = "name")
        val root = parseJson(repaired)
            ?: return CloudParseResult.Failure("JSON 解析失败：模型输出不是合法 JSON")

        val rowsElement = when (root) {
            is JsonObject -> root["members"]
            is JsonArray -> root
            else -> null
        }
        if (rowsElement !is JsonArray) {
            return CloudParseResult.Failure("JSON 缺少 members 数组：需要 {\"members\":[...]}")
        }

        val rows = mutableListOf<CloudRosterRow>()
        rowsElement.forEachIndexed { index, element ->
            val rowNumber = index + 1
            val obj = element as? JsonObject
                ?: return CloudParseResult.Failure("第 $rowNumber 行：不是 JSON 对象")
            val rawName = obj.stringOrNull("name")
                ?: return CloudParseResult.Failure("第 $rowNumber 行：缺少 name")
            val name = cleanName(rawName)
            if (name.isEmpty()) return CloudParseResult.Failure("第 $rowNumber 行：name 为空")
            val role = RoleNormalizer.normalize(obj.stringOrNull("role")) ?: Role.MEMBER
            rows += CloudRosterRow(name = name, role = role)
        }
        if (rows.isEmpty()) return CloudParseResult.Failure("members 为空：没有识别到任何成员")
        return CloudParseResult.Success(rows)
    }

    // ---------------------------------------------------------------------
    // JSON 提取 / 修补 / 宽松读取
    // ---------------------------------------------------------------------

    /** 剥 Markdown 围栏后截取首个 `{`/`[` 到最后一个 `}`/`]`，容忍前后解释文字。 */
    private fun extractJson(content: String): String? {
        val stripped = content
            .replace("\uFEFF", "")
            // 去掉 Markdown 围栏标记（同时也处理单行内联围栏），内容本身保留。
            .replace("```json", "")
            .replace("```", "")
            .replace("~~~", "")
        val start = stripped.indexOfFirst { it == '{' || it == '[' }
        if (start < 0) return null
        val end = maxOf(stripped.lastIndexOf('}'), stripped.lastIndexOf(']'))
        if (end <= start) return null
        return stripped.substring(start, end + 1)
    }

    /**
     * 修复 Qwen 偶发的「行对象漏 `{`」：仅当当前位于数组的值位置（前一个有效字符是 `[` 或 `,`）
     * 且下一个 token 是 `"rank"`/`"name"` 键时，补一个 `{`。其它位置不动，避免破坏合法 JSON。
     */
    private fun repairMissingRowBraces(jsonText: String, firstKey: String): String {
        val out = StringBuilder(jsonText.length + 16)
        val stack = ArrayDeque<Char>()
        var inString = false
        var escaped = false
        var index = 0
        while (index < jsonText.length) {
            val ch = jsonText[index]
            if (inString) {
                out.append(ch)
                when {
                    escaped -> escaped = false
                    ch == '\\' -> escaped = true
                    ch == '"' -> inString = false
                }
                index++
                continue
            }
            when (ch) {
                '"' -> {
                    if (stack.lastOrNull() == '[' &&
                        isArrayValuePosition(out) &&
                        startsWithKey(jsonText, index, firstKey)
                    ) {
                        out.append('{')
                        stack.addLast('{')
                    }
                    out.append(ch)
                    inString = true
                }
                '{' -> {
                    stack.addLast('{')
                    out.append(ch)
                }
                '[' -> {
                    stack.addLast('[')
                    out.append(ch)
                }
                '}', ']' -> {
                    if (stack.isNotEmpty() && matches(stack.last(), ch)) stack.removeLast()
                    out.append(ch)
                }
                else -> out.append(ch)
            }
            index++
        }
        return out.toString()
    }

    private fun isArrayValuePosition(out: StringBuilder): Boolean {
        for (position in out.indices.reversed()) {
            val ch = out[position]
            if (ch.isWhitespace()) continue
            return ch == '[' || ch == ','
        }
        return false
    }

    private fun startsWithKey(jsonText: String, quoteIndex: Int, key: String): Boolean {
        val prefix = "\"$key\""
        if (!jsonText.startsWith(prefix, quoteIndex)) return false
        var position = quoteIndex + prefix.length
        while (position < jsonText.length && jsonText[position].isWhitespace()) position++
        return position < jsonText.length && jsonText[position] == ':'
    }

    private fun matches(open: Char, close: Char): Boolean =
        (open == '{' && close == '}') || (open == '[' && close == ']')

    private fun parseJson(text: String): JsonElement? = try {
        json.parseToJsonElement(text)
    } catch (error: Exception) {
        null
    }

    /**
     * 名字容错：trim 后**只在末尾**剥离图标误识别字（目/自/信/用）。
     * 名字中间的这些字保留（可能是真实名字的一部分）。
     */
    private fun cleanName(raw: String): String {
        var name = raw.trim()
        while (name.isNotEmpty() && name.last() in TRAILING_ICON_CHARS) {
            name = name.dropLast(1).trimEnd()
        }
        return name
    }

    private fun JsonObject.intOrNull(key: String): Int? = this[key].intOrNull()

    private fun JsonObject.optionalInt(key: String): Int? {
        val element = this[key] ?: return null
        if (element is kotlinx.serialization.json.JsonNull) return null
        return element.intOrNull()
    }

    private fun JsonObject.stringOrNull(key: String): String? = this[key].stringOrNull()

    private fun JsonElement?.intOrNull(): Int? =
        (this as? JsonPrimitive)?.contentOrNull?.toIntOrNull()

    private fun JsonElement?.stringOrNull(): String? =
        (this as? JsonPrimitive)?.contentOrNull
}
