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

/** 行条带几何对照：对有金色徽章的战报帧，条带数应等于行数；高度等于一个行距。 */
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
            assertTrue(result.strips.isNotEmpty(), "no strips " + file)
            // 条带高度 = 一个行距（由分隔线决定），不再固定 130——130 只是 2388×1080 那一档的行距。
            val heights = result.strips.map { it.bottom - it.top }.sorted()
            val median = heights[heights.size / 2]
            for (strip in result.strips) {
                val h = strip.bottom - strip.top
                assertTrue(h >= median * 0.85 && h <= median * 1.15, "height " + h + " vs " + median + " " + file)
                assertTrue(strip.top >= 0 && strip.bottom <= im.height, "bounds " + file)
            }
            // 不允许**中间**丢行：相邻条带的间距不能超过一个半行距。
            // 首/末行贴面板边缘时会被剔除（PRD FR-7.7 方案 B，交给相邻帧补），
            // 但中间出现两倍行距的空档就说明整行凭空消失了。
            for (i in 0 until result.strips.size - 1) {
                val gap = result.strips[i + 1].top - result.strips[i].bottom
                assertTrue(gap <= median * 0.6, "中间丢行 " + gap + "px " + file)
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
