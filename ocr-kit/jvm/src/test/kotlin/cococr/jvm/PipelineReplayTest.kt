package cococr.jvm

import cococr.OcrRow
import cococr.Parse
import cococr.Pipeline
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

/**
 * 端到端回放：parse_expect.json 的 OCR 文本 -> parse/validate/星对齐/fallback/merge/名单匹配，
 * 对照两个 run 的 report.json（result/corrections/conflicts）。
 */
class PipelineReplayTest {
    private fun json(name: String) = Json.parseToJsonElement(
        javaClass.getResourceAsStream("/vectors/" + name)!!.readBytes().decodeToString())

    private fun jint(e: JsonObject, key: String): Int? {
        val v = e[key]
        return if (v == null || v is JsonNull) null else v.jsonPrimitive.int
    }

    @Test
    fun replayMatchesReport() {
        val parseFrames = json("parse_expect.json").jsonArray
        val geo = json("geometry_reference.json").jsonArray
        val pl = json("pipeline_expect.json").jsonObject
        val roster = pl["roster_rowid"]!!.jsonArray.map { it.jsonPrimitive.content }

        // geometry_reference: file -> stars
        val geoByFile = mutableMapOf<String, List<Int>>()
        for (g in geo) {
            val o = g.jsonObject
            geoByFile[o["file"]!!.jsonPrimitive.content] = o["stars"]!!.jsonArray.map { it.jsonPrimitive.int }
        }

        // parse_expect: ocr 文本文件名 -> text
        val textByOcrFile = mutableMapOf<String, String>()
        for (f in parseFrames) {
            val o = f.jsonObject
            textByOcrFile[o["file"]!!.jsonPrimitive.content] = o["text"]!!.jsonPrimitive.content
        }

        for (run in pl["runs"]!!.jsonArray) {
            val tag = run.jsonObject["tag"]!!.jsonPrimitive.content
            val nMembers = 40
            val fallbackTexts = run.jsonObject["fallback"]!!.jsonObject
                .mapValues { it.value.jsonPrimitive.content }
            val reportResult = run.jsonObject["result"]!!.jsonObject
            val reportCorr = run.jsonObject["corrections"]!!.jsonArray
            val reportConf = run.jsonObject["conflicts"]!!.jsonArray
            val frameDefs = run.jsonObject["frames"]!!.jsonArray

            // 构建帧行：manifest 顺序即 Python 处理顺序
            data class Frame(val id: String, val rows: List<OcrRow>)
            val built = mutableListOf<Frame>()
            for (fd in frameDefs) {
                val o = fd.jsonObject
                val id = o["id"]!!.jsonPrimitive.content
                val stem = o["file"]!!.jsonPrimitive.content.substringBeforeLast('.')
                val text = textByOcrFile[stem + ".txt"] ?: error("no ocr text for " + stem)
                val rows = Parse.parseText(text).rows
                Pipeline.validate(rows, nMembers)
                // 星数已改由模型读数产出；回放对照的是 Python 参考结果，
                // 这里直接按 geometry_reference 的期望值注入，只校验合并与纠错链路。
                val stars = geoByFile[o["file"]!!.jsonPrimitive.content]
                    ?: error("no stars for " + o["file"])
                val sorted = rows.sortedBy { it.rank }
                for (i in sorted.indices) if (i < stars.size) sorted[i].stars = stars[i]
                Pipeline.attachFrame(rows, id)
                built.add(Frame(id, rows))
            }
            assertEquals(frameDefs.size, built.size, tag + " frame count")

            // 可疑行 -> 本帧 fallback（Python：fallback[f["id"]] 按 rank 取）
            for (f in built) {
                val fbRows = fallbackTexts[f.id]?.let {
                    Pipeline.validate(Parse.parseText(it).rows, nMembers).associateBy { r -> r.rank }
                }
                for (r in f.rows.filter { Pipeline.isSuspect(it) }) {
                    val fb = fbRows?.get(r.rank) ?: continue
                    Pipeline.applyFallback(r, fb, f.id)
                }
            }

            // merge（按 rank 分组）
            val byRank = LinkedHashMap<Int, MutableList<OcrRow>>()
            for (f in built) for (r in f.rows) byRank.getOrPut(r.rank) { mutableListOf() }.add(r)
            val merged = mutableListOf<OcrRow>()
            val conflicts = mutableListOf<Pipeline.Conflict>()
            for (rank in byRank.keys.sorted()) {
                val m = Pipeline.mergeRank(byRank[rank]!!)
                merged.add(m.row)
                conflicts.addAll(m.conflicts)
            }
            val corrections = Pipeline.applyNameMatch(merged, roster)

            // 对照 corrections
            assertEquals(reportCorr.size, corrections.size, tag + " corrections count")
            for ((i, c) in reportCorr.withIndex()) {
                val e = c.jsonObject
                val t3 = tag + " corr " + i
                assertEquals(e["rank"]!!.jsonPrimitive.int, corrections[i].rank, t3)
                assertEquals(e["from"]!!.jsonPrimitive.content, corrections[i].from, t3)
                assertEquals(e["to"]!!.jsonPrimitive.content, corrections[i].to, t3)
                assertEquals(if (e["d"] is JsonNull) null else e["d"]?.jsonPrimitive?.int, corrections[i].d, t3 + " d")
            }
            // 对照 conflicts（数量 + chosen 字段）
            assertEquals(reportConf.size, conflicts.size, tag + " conflicts count")
            for ((i, c) in reportConf.withIndex()) {
                val e = c.jsonObject
                val t3 = tag + " conf " + i
                assertEquals(e["rank"]!!.jsonPrimitive.int, conflicts[i].rank, t3)
                assertEquals(e["field"]!!.jsonPrimitive.content, conflicts[i].field, t3)
                assertEquals(e["chosen"]!!.jsonPrimitive.content, conflicts[i].chosen, t3)
            }
            // 对照 result（40 行）
            assertEquals(reportResult.size, merged.size, tag + " result size")
            for ((rankStr, ro) in reportResult) {
                val e = ro.jsonObject
                val got = merged.firstOrNull { it.rank == rankStr.toInt() }
                    ?: error(tag + " missing rank " + rankStr)
                val t3 = tag + " rank " + rankStr
                assertEquals(e["name"]!!.jsonPrimitive.content, got.name, t3 + " name")
                assertEquals(e["name_raw"]!!.jsonPrimitive.content, got.nameRaw, t3 + " name_raw")
                assertEquals(jint(e, "name_dist"), got.nameDist, t3 + " name_dist")
                assertEquals(jint(e, "a1p"), got.a1p, t3 + " a1p")
                assertEquals(jint(e, "a2p"), got.a2p, t3 + " a2p")
                assertEquals(e["a1t"]!!.jsonPrimitive.content, got.a1t, t3 + " a1t")
                assertEquals(e["a2t"]!!.jsonPrimitive.content, got.a2t, t3 + " a2t")
                assertEquals(e["a1u"]!!.jsonPrimitive.boolean, got.a1u, t3 + " a1u")
                assertEquals(e["a2u"]!!.jsonPrimitive.boolean, got.a2u, t3 + " a2u")
                assertEquals(e["labels"]!!.jsonPrimitive.int, got.labels, t3 + " labels")
                assertEquals(e["layout"]!!.jsonPrimitive.content, got.layout, t3 + " layout")
                // stars 不再由本地链路产出（改为模型读数），回放只校验解析/合并/纠错/冲突。
                assertEquals(e["issues"]!!.jsonArray.map { it.jsonPrimitive.content }, got.issues, t3 + " issues")
                assertEquals(e["sources"]!!.jsonArray.map { it.jsonPrimitive.content }, got.sources, t3 + " sources")
            }
            println(tag + " replay OK: " + merged.size + " ranks, " + corrections.size + " corrections, " + conflicts.size + " conflicts")
        }
    }
}
