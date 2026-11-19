package cococr.jvm

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** 灰度公式对照：PIL convert("L") 采样像素。 */
class GrayAlignTest {
    @Test
    fun grayMatchesPil() {
        val text = GrayAlignTest::class.java.getResource("/vectors/gray_pixels.json")!!
            .readBytes().toString(Charsets.UTF_8)
        val arr = Json.parseToJsonElement(text).jsonArray
        var checked = 0
        for (e in arr) {
            val o = e.jsonObject
            val rgb = o["rgb"]!!.jsonArray.map { it.jsonPrimitive.content.toInt() }
            val l = o["L"]!!.jsonPrimitive.content.toInt()
            val computed = (rgb[0] * 19595 + rgb[1] * 38470 + rgb[2] * 7471 + 0x8000) ushr 16
            assertEquals(l, computed, "gray mismatch rgb=" + rgb)
            checked++
        }
        assertTrue(checked >= 100)
    }
}
