package cococr.jvm

import cococr.Geometry
import java.io.File
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * 真机素材回归：裁剪区域的上下/左右边界必须覆盖整张成员表。
 *
 * 两个真实缺陷（1795182248764 / 1795182378667 第 1 帧）：
 * 1. 下边界止于最后一条文本带，最后一行只剩 100px（0.78 倍行距）被高度判据整行剔除，
 *    第 1 名在整批里消失，而「行数 >= 名次跨度」的不变量看不出来（跨度也跟着缩短）；
 * 2. 面板左右边界退回固定 X_LEFT/X_RIGHT 时，该帧裁剪图比其他帧宽 70 多像素，
 *    同一行跨帧横向错位，重叠去重认不出来，第 1 名被重复计入。
 */
class CropRegionRealShotsTest {

    private val root = System.getenv("OCR_TEST_ROOT") ?: "E:/projects/OCR"

    private fun load(dirName: String): JvmImage? {
        val bundled = File("src/test/fixtures/war")
        val dir = if (bundled.isDirectory) bundled else File(root, "ocr-train/dataset/war/" + dirName)
        if (!dir.isDirectory) return null
        val f = dir.listFiles { x -> x.name.endsWith(".png") && x.name.contains("_01") }
            ?.minByOrNull { it.name } ?: return null
        return JvmImage.load(f.absolutePath)
    }

    @Test
    fun bottomBoundReachesPanelEdge() {
        val im = load("1795182248764") ?: return
        val panel = Geometry.panelBox(im)
        assertTrue(panel != null, "第一帧应能定位浅色面板")
        val region = Geometry.cropRegion(im) ?: return
        val bot = region.first[3]
        assertTrue(
            bot >= panel!![3],
            "裁剪下边界 " + bot + " 未覆盖面板底 " + panel[3] + "：最后一行会被当成半行剔除",
        )
    }

    @Test
    fun leftBoundMatchesPanelNotFixedConstant() {
        val im = load("1795182378667") ?: return
        val panel = Geometry.panelBox(im) ?: return
        val region = Geometry.cropRegion(im) ?: return
        val left = region.first[0]
        assertTrue(
            abs(left - (panel[0] - 4)) <= 8,
            "裁剪左边界 " + left + " 偏离面板左边 " + panel[0] + "：与其他帧横向错位会让重叠去重失效",
        )
    }

    @Test
    fun everyFrameCropsTheSameWidth() {
        val bundled = File("src/test/fixtures/war")
        val dir = if (bundled.isDirectory) bundled else File(root, "ocr-train/dataset/war/1795182378667")
        if (!dir.isDirectory) return
        val widths = dir.listFiles { f -> f.name.endsWith(".png") }!!.sortedBy { it.name }
            .mapNotNull { f ->
                val im = JvmImage.load(f.absolutePath)
                Geometry.cropRegion(im)?.first?.let { it[2] - it[0] }
            }
        if (widths.size < 3) return
        val spread = widths.max() - widths.min()
        assertTrue(spread <= 8, "各帧裁剪宽度差异 " + spread + " px（" + widths + "）：条带横向错位会导致重叠行认不出来")
    }
}