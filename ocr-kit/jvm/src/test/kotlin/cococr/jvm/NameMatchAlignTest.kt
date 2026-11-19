package cococr.jvm

import cococr.NameMatch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals

/** 对照 nm_expect.json（Python namematch.canon/match，roster 取自 app_db members.canonical_name）。 */
class NameMatchAlignTest {
    private fun json(name: String) = Json.parseToJsonElement(
        javaClass.getResourceAsStream("/vectors/" + name)!!.readBytes().decodeToString())

    @Test
    fun canonAndMatchMatchPython() {
        val obj = json("nm_expect.json").jsonObject
        val roster = obj["roster"]!!.jsonArray.map { it.jsonPrimitive.content }
        val cases = obj["cases"]!!.jsonArray
        for ((i, c) in cases.withIndex()) {
            val e = c.jsonObject
            val name = e["name"]!!.jsonPrimitive.content
            val tag = "case " + i + " '" + name + "'"
            assertEquals(e["canon"]!!.jsonPrimitive.content, NameMatch.canon(name), tag + " canon")
            val m = NameMatch.match(name, roster)
            assertEquals(e["matched"]!!.jsonPrimitive.content, m.name, tag + " matched")
            assertEquals(if (e["dist"] is kotlinx.serialization.json.JsonNull) null else e["dist"]?.jsonPrimitive?.int, m.dist, tag + " dist")
        }
        println("namematch align: " + cases.size + " cases")
    }
}
