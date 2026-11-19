package cococr.jvm

import cococr.Geometry
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** 裁剪几何对照：geometry_reference.json（real 9 帧 + war-1 7 帧）。 */
class GeometryAlignTest {
    private val root = System.getenv("OCR_TEST_ROOT") ?: "E:/projects/OCR"

    private fun realPath(name: String) = File(root, "real_shots/" + name).let {
        if (it.exists()) it else File(root, "Material/war-1/shots/" + name)
    }

    @Test
    fun cropRegionMatchesPython() {
        val text = GeometryAlignTest::class.java.getResource("/vectors/geometry_reference.json")!!
            .readBytes().toString(Charsets.UTF_8)
        val arr = Json.parseToJsonElement(text).jsonArray
        assertTrue(arr.size >= 16)
        for (e in arr) {
            val o = e.jsonObject
            val file = o["file"]!!.jsonPrimitive.content
            val expectedBox = o["box"]!!.jsonArray.map { it.jsonPrimitive.content.toInt() }
            val path = realPath(file)
            if (!path.exists()) continue
            val im = JvmImage.load(path.absolutePath)
            val (box, info) = Geometry.cropRegion(im) ?: run {
                throw AssertionError("cropRegion returned null for " + file)
            }
            assertEquals(expectedBox[0], box[0], "x0 " + file)
            assertEquals(expectedBox[1], box[1], "top " + file)
            assertEquals(expectedBox[2], box[2], "x1 " + file)
            assertEquals(expectedBox[3], box[3], "bot " + file)
            val crop = im.crop(box[0], box[1], box[2] - 1, box[3] - 1)
            // Python crop 是 [x0,x1) 开区间；RgbImage.crop 闭区间，故 x1-1/y1-1
            val ok = Geometry.checkCrop(crop, info.badgeRows, info)
            assertTrue(ok, "checkCrop failed " + file + ": " + info.cropErr)
        }
    }
}
