package cococr.jvm

import cococr.RgbImage
import cococr.TraceMontage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** 上传行溯源长图：纵向拼接的尺寸、顺序与分隔线。 */
class TraceMontageTest {

    /** 纯色测试图；[color] 用不同值区分行的顺序。 */
    private fun solid(width: Int, height: Int, color: Int): RgbImage =
        object : RgbImage {
            override val width = width
            override val height = height
            override fun pixel(x: Int, y: Int): Int = color
            override fun crop(x0: Int, y0: Int, x1: Int, y1: Int): RgbImage =
                solid((x1 - x0).coerceAtLeast(1), (y1 - y0).coerceAtLeast(1), color)
        }

    @Test
    fun 空列表不产生长图() {
        assertNull(TraceMontage.compose(emptyList()))
    }

    @Test
    fun 单行时高度就是行高() {
        val one = TraceMontage.compose(listOf(solid(100, 130, 0xFF112233.toInt())))!!
        assertEquals(100, one.width)
        assertEquals(130, one.height)
        assertEquals(0xFF112233.toInt(), one.pixel(50, 65))
    }

    @Test
    fun 多行按顺序纵向排列且行间有分隔线() {
        val rows = listOf(
            solid(100, 130, 0xFFAA0000.toInt()),
            solid(100, 130, 0xFF00BB00.toInt()),
            solid(100, 130, 0xFF0000CC.toInt()),
        )
        val out = TraceMontage.compose(rows)!!
        assertEquals(100, out.width)
        // 3 行 + 2 条分隔线
        assertEquals(130 * 3 + TraceMontage.GAP * 2, out.height)
        // 第一行顶部、第二行顶部、第三行顶部各取一点，颜色必须是各自的
        assertEquals(0xFFAA0000.toInt(), out.pixel(10, 0))
        assertEquals(0xFF00BB00.toInt(), out.pixel(10, 130 + TraceMontage.GAP))
        assertEquals(0xFF0000CC.toInt(), out.pixel(10, (130 + TraceMontage.GAP) * 2))
    }

    @Test
    fun 行宽不一致时按最大宽补齐() {
        val out = TraceMontage.compose(
            listOf(solid(80, 130, 0xFFFFFFFF.toInt()), solid(120, 130, 0xFF000000.toInt())),
        )!!
        assertEquals(120, out.width)
        // 第一行只到 80 宽，右侧补分隔色（不是黑色）
        assertEquals(0xFFFFFFFF.toInt(), out.pixel(79, 10))
        assertEquals(TraceMontage.GAP, TraceMontage.GAP)
        // 第二行整宽都是自己的颜色
        assertEquals(0xFF000000.toInt(), out.pixel(119, 130 + TraceMontage.GAP))
    }
}
