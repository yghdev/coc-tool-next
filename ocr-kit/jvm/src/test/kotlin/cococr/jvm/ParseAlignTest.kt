package cococr.jvm

import cococr.Parse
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

/** 对照 export_vectors 生成的 parse_expect.json（Python local_parse_text 结果）。 */
class ParseAlignTest {
    private fun jint(e: JsonObject, key: String): Int? {
        val v = e[key]
        return if (v == null || v is kotlinx.serialization.json.JsonNull) null else v.jsonPrimitive.int
    }
    private fun json(name: String) = Json.parseToJsonElement(
        javaClass.getResourceAsStream("/vectors/" + name)!!.readBytes().decodeToString())

    @Test
    fun textParseMatchesPython() {
        val frames = json("parse_expect.json").jsonArray
        var rowsTotal = 0
        for (f in frames) {
            val obj = f.jsonObject
            val text = obj["text"]!!.jsonPrimitive.content
            val expect = obj["rows"]!!.jsonArray
            val expRows = expect[0].jsonArray
            val expExcluded = expect[1].jsonArray
            val expIssues = expect[2].jsonArray
            val p = Parse.parseText(text)
            assertEquals(expRows.size, p.rows.size, obj["file"].toString() + " row count")
            assertEquals(expIssues.map { it.jsonPrimitive.content }, p.issues, obj["file"].toString() + " issues")
            for ((i, er) in expRows.withIndex()) {
                val e = er.jsonObject
                val a = p.rows[i]
                val tag = obj["file"].toString() + " row " + i
                assertEquals(e["rank"]!!.jsonPrimitive.int, a.rank, tag)
                assertEquals(e["name"]!!.jsonPrimitive.content, a.name, tag)
                assertEquals(jint(e, "a1p"), a.a1p, tag)
                assertEquals(jint(e, "a2p"), a.a2p, tag)
                assertEquals(e["a1t"]!!.jsonPrimitive.content, a.a1t, tag)
                assertEquals(e["a2t"]!!.jsonPrimitive.content, a.a2t, tag)
                assertEquals(e["a1u"]!!.jsonPrimitive.boolean, a.a1u, tag)
                assertEquals(e["a2u"]!!.jsonPrimitive.boolean, a.a2u, tag)
                assertEquals(e["labels"]!!.jsonPrimitive.int, a.labels, tag)
                assertEquals(e["layout"]!!.jsonPrimitive.content, a.layout, tag)
                assertEquals(e["issues"]!!.jsonArray.map { it.jsonPrimitive.content }, a.issues, tag)
            }
            assertEquals(expExcluded.map { it.jsonPrimitive.int }, p.excluded, obj["file"].toString() + " excluded")
            rowsTotal += p.rows.size
        }
        println("parse align: " + frames.size + " frames, " + rowsTotal + " rows")
    }
}
