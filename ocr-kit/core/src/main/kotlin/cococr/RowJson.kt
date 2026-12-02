package cococr

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * 行条带 JSON 解析：只提取字段，不做跨字段业务校验（守护规则不在本层）。
 * qwen 的字段值经常是字符串（"100"、"1."），这里统一按内容宽松解析。
 */
object RowJson {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val intRegex = Regex("""-?\d{1,3}""")

    /** 解析一条条带的 JSON；无法提取对象时返回 rank=fallbackRank 的空行并标记 ROW_JSON_FAIL。 */
    fun parse(text: String, fallbackRank: Int): OcrRow {
        val obj = objectOf(text)
            ?: return OcrRow(rank = fallbackRank, issues = mutableListOf("ROW_JSON_FAIL"))

        val rank = intOf(obj["rank"])?.takeIf { it in 1..50 } ?: fallbackRank
        val name = textOf(obj["name"]).trim()
        val a1p = intOf(obj["a1_pct"])
        val a2p = intOf(obj["a2_pct"])
        val a1t = intOf(obj["a1_target"])?.toString().orEmpty()
        val a2t = intOf(obj["a2_target"])?.toString().orEmpty()
        val a1u = boolOf(obj["a1_used"]) == false
        val a2u = boolOf(obj["a2_used"]) == false
        // 总星数只认模型读数：以前用本地 CNN 数右侧金星，行与星按序号对齐，
        // 一旦某行没被切出来就会整段错位（把别人的星数安到这个人头上）。
        val total = intOf(obj["total"])?.takeIf { it in 0..6 }
        val issues = mutableListOf<String>()
        if (name.isEmpty()) issues.add("NAME_EMPTY")
        if (!a1u && a1p == null) issues.add("MISSING_PCT_A1")
        if (!a2u && a2p == null) issues.add("MISSING_PCT_A2")
        if (total == null) issues.add("MISSING_STARS")

        return OcrRow(
            rank = rank,
            name = name,
            a1p = if (a1u) 0 else a1p,
            a2p = if (a2u) 0 else a2p,
            a1t = a1t,
            a2t = a2t,
            a1u = a1u,
            a2u = a2u,
            labels = listOf(a1u, a2u).count { !it },
            layout = "ROW",
            issues = issues,
            // 单条观测不会再走 mergeRank 的字段投票，星数在这里就落到 stars 上，
            // 否则只有被跨帧合并过的行才有星数，其余全是 -1。
            stars = total ?: -1,
            starsText = total,
        )
    }

    private fun objectOf(text: String): JsonObject? {
        val start = text.indexOf('{')
        val end = text.lastIndexOf('}')
        if (start < 0 || end <= start) return null
        return try {
            json.parseToJsonElement(text.substring(start, end + 1)) as? JsonObject
        } catch (_: Exception) {
            null
        }
    }

    private fun textOf(element: JsonElement?): String = when (element) {
        null, is JsonNull -> ""
        is JsonPrimitive -> element.content
        else -> ""
    }

    private fun intOf(element: JsonElement?): Int? =
        intRegex.find(textOf(element))?.value?.toIntOrNull()

    private fun boolOf(element: JsonElement?): Boolean? = when (textOf(element).trim().lowercase()) {
        "true", "1", "yes", "是" -> true
        "false", "0", "no", "否" -> false
        else -> null
    }
}
