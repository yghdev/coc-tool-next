package cococr.roster

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class RosterGeometryTest {

    /** 400x1000 白底 + 六个绿色名次徽章（一屏 6 行）。 */
    private fun synthetic(): BufferedRgbImage {
        val width = 400
        val height = 1000
        val pixels = IntArray(width * height) { -0x1 }
        for (range in listOf(100..129, 250..279, 400..429, 550..579, 700..729, 850..879)) {
            for (y in range) {
                for (x in 10..25) pixels[y * width + x] = 0xFF2E9E4F.toInt()
            }
        }
        return BufferedRgbImage(width, height, pixels)
    }

    @Test
    fun `绿色名次徽章定位六行`() {
        val image = synthetic()
        val panel = RosterGeometry.panel(image)
        assertTrue(panel != null)
        val rows = RosterGeometry.rows(image, requireNotNull(panel))
        assertEquals(6, rows.size)
        assertTrue(rows[1].top < rows[1].bottom)
    }

    /** 同一套几何：任意分辨率、任意徽章色相，都应该只按比例定位。 */
    private fun syntheticAt(
        width: Int,
        height: Int,
        colors: List<Int>,
        badgeHeight: Int = 30,
        lastBadgeHeight: Int = badgeHeight,
    ): BufferedRgbImage {
        val pixels = IntArray(width * height) { -0x1 }
        val left = width * 3 / 100
        val right = width * 7 / 100
        val count = colors.size
        for (i in 0 until count) {
            val center = height * (i + 1) / (count + 1)
            val h = if (i == count - 1) lastBadgeHeight else badgeHeight
            for (y in (center - h / 2) until (center + h / 2)) {
                for (x in left until right) pixels[y * width + x] = colors[i]
            }
        }
        return BufferedRgbImage(width, height, pixels)
    }

    @Test
    fun `橙红徽章也能定位行`() {
        val image = syntheticAt(
            400, 1000,
            listOf(0xFF2E9E4F.toInt(), 0xFFE67E22.toInt(), 0xFFC0392B.toInt()),
        )
        val panel = requireNotNull(RosterGeometry.panel(image))
        assertEquals(3, RosterGeometry.rows(image, panel).size)
    }

    @Test
    fun `不同分辨率按比例定位`() {
        val image = syntheticAt(600, 1300, List(6) { 0xFF2E9E4F.toInt() })
        val panel = requireNotNull(RosterGeometry.panel(image))
        assertEquals(6, RosterGeometry.rows(image, panel).size)
    }

    @Test
    fun `半截徽章不生成行`() {
        val image = syntheticAt(
            400, 1000, List(6) { 0xFF2E9E4F.toInt() }, lastBadgeHeight = 10,
        )
        val panel = requireNotNull(RosterGeometry.panel(image))
        assertEquals(5, RosterGeometry.rows(image, panel).size)
    }

    @Test
    fun `一个格子包含名次条与名字条`() {
        val image = synthetic()
        val panel = requireNotNull(RosterGeometry.panel(image))
        val row = RosterGeometry.rows(image, panel).first()
        val cell = RosterGeometry.cell(image, panel, row)
        assertTrue(cell.width > 80)
        assertTrue(cell.height > 10)
    }
}
