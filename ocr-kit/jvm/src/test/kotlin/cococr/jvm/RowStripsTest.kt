package cococr.jvm

import cococr.Geometry
import cococr.RowStrips
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** 行条带几何对照：对有金色徽章的战报帧，条带数应等于行数，且高度固定 130。 */
class RowStripsTest {
    private val root = System.getenv("OCR_TEST_ROOT") ?: "E:/projects/OCR"

    private fun realPath(name: String) = File(root, "real_shots/" + name).let {
        if (it.exists()) it else File(root, "Material/war-1/shots/" + name)
    }

    @Test
    fun badgeFramesProduceOneStripPerRow() {
        val text = RowStripsTest::class.java.getResource("/vectors/geometry_reference.json")!!
            .readBytes().toString(Charsets.UTF_8)
        val arr = Json.parseToJsonElement(text).jsonArray
        var checked = 0
        for (e in arr) {
            val o = e.jsonObject
            val info = o["info"]!!.jsonObject
            val badgeRows = info["badge_rows"]
            if (badgeRows == null || badgeRows.toString() == "null") continue
            val rowCount = info["row_count"]!!.jsonPrimitive.content.toInt()
            val file = o["file"]!!.jsonPrimitive.content
            val path = realPath(file)
            if (!path.exists()) continue
            val im = JvmImage.load(path.absolutePath)
            val (box, cropInfo) = Geometry.cropRegion(im) ?: continue
            val result = RowStrips.cropRows(im, box, cropInfo.rowCount)
            // 被屏幕底边截断的末行允许剔除；保留行 + 剔除行必须等于参考行数。
            assertEquals(rowCount, result.strips.size + result.skippedIncomplete, "row accounting " + file)
            assertTrue(result.strips.isNotEmpty(), "no strips " + file)
            for (strip in result.strips) {
                assertEquals(RowStrips.HEIGHT, strip.bottom - strip.top, "height " + file)
                assertTrue(strip.top >= 0 && strip.bottom <= im.height, "bounds " + file)
            }
            checked++
        }
        assertTrue(checked >= 7, "expected at least 7 badge frames, checked " + checked)
    }

    @Test
    fun onlyTruncatedTopRowIsDropped() {
        val path = realPath("Screenshot_20261104_212559_com.tencent.tmgp.supercell.clashofclans.jpg")
        if (!path.exists()) return
        val im = JvmImage.load(path.absolutePath)
        val (box, info) = Geometry.cropRegion(im) ?: return
        // 把裁剪区域上边界向下压 70px，模拟首行被截断：应只丢掉首行，其余行保留。
        val truncated = RowStrips.cropRows(
            im,
            intArrayOf(box[0], box[1] + 70, box[2], box[3]),
            info.rowCount,
        )
        assertEquals(1, truncated.skippedIncomplete, "only first row should be dropped")
        assertEquals(info.rowCount - 1, truncated.strips.size, "remaining rows must be kept")
    }
}
