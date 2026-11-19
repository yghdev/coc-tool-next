package cococr.jvm

import cococr.Table
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals

/** 对照 table_expect.json（Python ocr_table.parse_table_rows 对 qwen 原始 HTML 的结果）。 */
class TableAlignTest {
    private fun jint(e: JsonObject, key: String): Int? {
        val v = e[key]
        return if (v == null || v is kotlinx.serialization.json.JsonNull) null else v.jsonPrimitive.int
    }
    private fun json(name: String) = Json.parseToJsonElement(
        javaClass.getResourceAsStream("/vectors/" + name)!!.readBytes().decodeToString())

    @Test
    fun tableParseMatchesPython() {
        val frames = json("table_expect.json").jsonArray
        for (f in frames) {
            val obj = f.jsonObject
            val text = obj["text"]!!.jsonPrimitive.content
            val expRows = obj["rows"]!!.jsonArray
            val got = Table.parseTableRows(text)
            val tag = obj["file"].toString()
            assertEquals(expRows.size, got.size, tag + " row count")
            for ((i, er) in expRows.withIndex()) {
                val e = er.jsonObject
                val a = got[i]
                val t2 = tag + " row " + i
                assertEquals(e["rank"]!!.jsonPrimitive.int, a.rank, t2)
                assertEquals(e["name"]!!.jsonPrimitive.content, a.name, t2)
                assertEquals(jint(e, "a1p"), a.a1p, t2)
                assertEquals(jint(e, "a2p"), a.a2p, t2)
                assertEquals(e["a1t"]!!.jsonPrimitive.content, a.a1t, t2)
                assertEquals(e["a2t"]!!.jsonPrimitive.content, a.a2t, t2)
                assertEquals(e["a1u"]!!.jsonPrimitive.boolean, a.a1u, t2)
                assertEquals(e["a2u"]!!.jsonPrimitive.boolean, a.a2u, t2)
                assertEquals(e["labels"]!!.jsonPrimitive.int, a.labels, t2)
                assertEquals(e["layout"]!!.jsonPrimitive.content, a.layout, t2)
                assertEquals(e["issues"]!!.jsonArray.map { it.jsonPrimitive.content }, a.issues, t2)
            }
        }
        println("table align: " + frames.size + " frames")
    }
}
