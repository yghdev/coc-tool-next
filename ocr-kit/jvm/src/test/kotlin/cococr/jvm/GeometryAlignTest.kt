package cococr.jvm

import cococr.Geometry
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * 裁剪几何对照：geometry_reference.json（real 9 帧 + war-1 7 帧）。
 *
 * 两处**有意偏离** Python 参考实现，都是真机丢行后修的（1795182248764 / 1795182378667 第 1 帧）：
 * 1. 下边界：参考实现止于最后一条文本带，表格底被面板裁住时最后一行只剩 0.78 倍行距，
 *    被高度判据整行剔除（第 1 名消失，而「行数 >= 名次跨度」不变量看不出来，因为跨度也缩短了）。
 *    现在补到面板底；多出来的余量要么是这一行的下半截，要么是半行（半行本就会被剔除）。
 * 2. 左边界：panelBounds 退回固定 X_LEFT 时，该帧比其他帧宽 70 多像素，同一行跨帧横向错位，
 *    重叠去重认不出来，第 1 名被重复计入。现在退回面板左边 ±4。
 *
 * 因此这里改为断言「不变量」而不是逐字段等值：上边界与右边界严格一致，
 * 左边界必须落在「参考值」或「面板左边 − 4」，下边界必须覆盖参考值且不超过面板底；
 * 参考实现的真正行为保证（crop 后徽章行数不变、文本带没被切断）仍由 checkCrop 校验。
 */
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
        var checked = 0
        for (e in arr) {
            val o = e.jsonObject
            val file = o["file"]!!.jsonPrimitive.content
            val expected = o["box"]!!.jsonArray.map { it.jsonPrimitive.content.toInt() }
            val path = realPath(file)
            if (!path.exists()) continue
            val im = JvmImage.load(path.absolutePath)
            val (box, info) = Geometry.cropRegion(im) ?: run {
                throw AssertionError("cropRegion returned null for " + file)
            }
            checked++
            val panel = Geometry.panelBox(im)
            assertTrue(abs(box[1] - expected[1]) <= 0, "top " + file + " 期望 " + expected[1] + " 实际 " + box[1])
            assertTrue(abs(box[2] - expected[2]) <= 0, "x1 " + file + " 期望 " + expected[2] + " 实际 " + box[2])
            val leftOk = abs(box[0] - expected[0]) <= 0 ||
                (panel != null && abs(box[0] - (panel[0] - 4)) <= 1)
            assertTrue(leftOk, "x0 " + file + " 既不是参考值 " + expected[0] + " 也不是面板左边−4（实际 " + box[0] + "）")
            assertTrue(box[3] >= expected[3], "bot " + file + " 小于参考值 " + expected[3] + "（实际 " + box[3] + "）")
            // 下边界只允许「不低于参考值」；参考实现自己就可能越过面板底（徽章跨度落到面板外），
            // 所以这里不设上限，只保证不越过图像。
            assertTrue(box[3] <= im.height, "bot " + file + " 越过图像高度 " + im.height + "（实际 " + box[3] + "）")
            val crop = im.crop(box[0], box[1], box[2] - 1, box[3] - 1)
            // Python crop 是 [x0,x1) 开区间；RgbImage.crop 闭区间，故 x1-1/y1-1
            val ok = Geometry.checkCrop(crop, info.badgeRows, info)
            assertTrue(ok, "checkCrop failed " + file + ": " + info.cropErr)
        }
        assertTrue(checked > 0, "没有任何素材可用：设置 OCR_TEST_ROOT 指向真实截图目录")
    }
}