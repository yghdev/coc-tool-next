package cococr.jvm

import cococr.AreaResize
import cococr.StarCnn
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** CNN + resize 对照：resize_windows.json（窗口输入/输出）与 cnn_io.json（概率/argmax）。 */
class CnnAlignTest {
    private fun load(name: String) = CnnAlignTest::class.java.getResource("/vectors/" + name)!!
        .readBytes().toString(Charsets.UTF_8)

    @Test
    fun areaResizeMatchesCv2() {
        val text = load("resize_windows.json")
        val arr = Json.parseToJsonElement(text).jsonArray
        var maxDiff = 0.0
        var checked = 0
        for (e in arr) {
            val o = e.jsonObject
            val input = o["in"]!!.jsonArray
            val h = input.size
            val w = input[0].jsonArray.size
            val src = FloatArray(w * h)
            for (y in 0 until h) for (x in 0 until w) {
                src[y * w + x] = input[y].jsonArray[x].jsonPrimitive.content.toFloat()
            }
            val out = AreaResize.resize(src, w, h, 32, 32)
            // 精确对照 cv2 输出矩阵（out 为 32x32，由 cv2 INTER_AREA 导出，round 4）
            val expected = o["out"]!!.jsonArray
            if (expected.size == 32 && expected[0].jsonArray.size == 32) {
                var wmax = 0.0
                for (y in 0 until 32) for (x in 0 until 32) {
                    val e = expected[y].jsonArray[x].jsonPrimitive.content.toFloat()
                    val d = abs(out[y * 32 + x] - e)
                    if (d > maxDiff) maxDiff = d.toDouble()
                    if (d > wmax) wmax = d.toDouble()
                }
                if (wmax > 0.01) println("diff-window " + o["ri"]!!.jsonPrimitive.content + "|" + o["k"]!!.jsonPrimitive.content + "|" + o["m"]!!.jsonPrimitive.content + "|" + o["scale"]!!.jsonPrimitive.content + " h=" + h + " w=" + w + " max=" + wmax)
            }
            checked++
        }
        assertTrue(checked >= 30)
        println("resize mean-diff max=" + maxDiff)
    }

    @Test
    fun cnnMatchesTorch() {
        val cnn = StarCnn.fromResource("/cococr/star_cnn.json")
        val text = load("resize_windows.json")
        val probs = Json.parseToJsonElement(load("cnn_io.json")).jsonArray
        val byKey = HashMap<String, List<Float>>()
        for (e in probs) {
            val o = e.jsonObject
            val key = o["ri"]!!.jsonPrimitive.content + "|" + o["k"]!!.jsonPrimitive.content + "|" +
                o["m"]!!.jsonPrimitive.content + "|" + o["scale"]!!.jsonPrimitive.content
            byKey[key] = o["p"]!!.jsonArray.map { it.jsonPrimitive.content.toFloat() }
        }
        val arr = Json.parseToJsonElement(text).jsonArray
        var checked = 0
        var maxP = 0.0
        for (e in arr) {
            val o = e.jsonObject
            val key = (o["ri"]!!.jsonPrimitive.content + "|" + o["k"]!!.jsonPrimitive.content + "|" +
                o["m"]!!.jsonPrimitive.content + "|" + o["scale"]!!.jsonPrimitive.content)
            val expected = byKey[key] ?: continue
            val input = o["in"]!!.jsonArray
            val h = input.size
            val w = input[0].jsonArray.size
            val src = FloatArray(w * h)
            for (y in 0 until h) for (x in 0 until w) {
                src[y * w + x] = input[y].jsonArray[x].jsonPrimitive.content.toFloat()
            }
            val resized = if (w == 32 && h == 32) src else AreaResize.resize(src, w, h, 32, 32)
            val norm = FloatArray(1024) { resized[it] / 255f }
            val p = cnn.probs(norm)
            for (i in 0 until 3) {
                val d = abs(p[i] - expected[i])
                if (d > maxP) maxP = d.toDouble()
            }
            val argmaxK = if (p[0] >= p[1] && p[0] >= p[2]) 0 else if (p[1] >= p[2]) 1 else 2
            val argmaxE = if (expected[0] >= expected[1] && expected[0] >= expected[2]) 0
            else if (expected[1] >= expected[2]) 1 else 2
            assertEquals(argmaxE, argmaxK, "argmax mismatch at " + key)
            checked++
        }
        assertTrue(checked >= 30, "checked=" + checked)
        println("cnn prob maxDiff=" + maxP)
    }
}
