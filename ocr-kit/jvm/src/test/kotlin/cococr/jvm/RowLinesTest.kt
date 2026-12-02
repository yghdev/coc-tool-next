package cococr.jvm

import cococr.LineCropResult
import cococr.RgbImage
import cococr.RowLines
import java.awt.image.BufferedImage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * 行分隔线切行（PRD FR-7.7 修订）回归锁。
 *
 * 真机现象：35 行只导入 34 行、溯源图第 6 行缺失。根因是用金色总星徽章当行锚点——
 * 0 星行没有金星，首/末行无徽章就整行落在裁剪区外，连条带都不生成。
 * 这里用合成图锁住「只看缝隙也能切出整行」以及「非成员行必须被剔除并计数」。
 */
class RowLinesTest {

    /** 造一帧：浅色面板 + 若干等高行，行与行之间是一条横向均匀的暗缝。 */
    private fun frame(
        rows: Int,
        pitch: Int,
        withGold: Boolean = true,
        panelTop: Int = 20,
        /** 面板底部再往下延伸多少像素：模拟列表边缘处多出的一整行 / 半行。 */
        extraBottom: Int = 0,
    ): RgbImage {
        val width = 600
        // 面板要盖住首尾两条分隔线（最后一条是面板下边界），否则末行切不出来。
        val panelBottom = panelTop + rows * pitch + extraBottom
        val height = panelBottom + 21
        val img = BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB)
        for (y in 0 until height) for (x in 0 until width) img.setRGB(x, y, 0xFF202020.toInt())
        // 浅色面板
        for (y in panelTop..panelBottom) for (x in 10 until width - 10) {
            img.setRGB(x, y, 0xFFF0F0F0.toInt())
        }
        for (r in 0..rows) {
            val y = panelTop + r * pitch
            if (y >= height) break
            for (x in 10 until width - 10) img.setRGB(x, y, 0xFFB0B0B0.toInt())
        }
        if (withGold) {
            // 每个完整行距都画一块金色总星底板（含面板边缘多出来的那一整行）
            for (r in 0 until (panelBottom - panelTop) / pitch) {
                val top = panelTop + r * pitch + pitch / 6
                val bottom = panelTop + (r + 1) * pitch - pitch / 6
                for (y in top until bottom) for (x in (width * 0.94).toInt() until (width * 0.98).toInt()) {
                    img.setRGB(x, y, 0xFFF5C542.toInt())
                }
            }
        }
        return JvmImage(img)
    }

    @Test
    fun detectsOneSeparatorPerRowBoundary() {
        val im = frame(rows = 5, pitch = 100)
        val lines = RowLines.scan(im, intArrayOf(10, 20, 589, 20 + 5 * 100))
        assertEquals(6, lines.separators.size, "5 行应有 6 条分隔线：" + lines.separators)
        assertEquals(100.0, lines.selfPitch, 1.0)
    }

    @Test
    fun cropsEveryFullRowWhenGoldPlatePresent() {
        val im = frame(rows = 5, pitch = 100)
        val box = intArrayOf(10, 20, 589, 20 + 5 * 100)
        val lines = RowLines.scan(im, box)
        val result = RowLines.crop(im, box, lines, lines.selfPitch)
        assertEquals(5, result.rows.size, "每一整行都要切出来")
        assertEquals(0, result.rejectedByGold)
        assertEquals(0, result.rejectedByHeight)
        assertEquals(5, result.intervals, "区间总数必须与行数对得上")
    }

    /**
     * 造一帧「顶部被吸顶条盖住」的截图：面板顶下面先画一条横向有文字的条
     * （模拟游戏盖在列表上的「进攻/防守」切换条），再往下才是完整行。
     */
    private fun occludedFrame(rows: Int = 5, pitch: Int = 100, barHeight: Int = 40): RgbImage {
        val width = 600
        val panelTop = 20
        val panelBottom = panelTop + barHeight + rows * pitch
        val height = panelBottom + 21
        val img = BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB)
        for (y in 0 until height) for (x in 0 until width) img.setRGB(x, y, 0xFF202020.toInt())
        for (y in panelTop..panelBottom) for (x in 10 until width - 10) img.setRGB(x, y, 0xFFF0F0F0.toInt())
        // 吸顶条：底色比卡片暗，且横向有字（标准差大），因此「不像缝」
        for (y in panelTop until panelTop + barHeight) for (x in 10 until width - 10) {
            img.setRGB(x, y, 0xFFC8C8C8.toInt())
        }
        for (y in panelTop + 12 until panelTop + barHeight - 12) {
            for (x in 200 until 400 step 2) img.setRGB(x, y, 0xFF303030.toInt())
        }
        // 吸顶条与首行之间留一条真正的缝
        val firstRowTop = panelTop + barHeight
        for (x in 10 until width - 10) img.setRGB(x, firstRowTop, 0xFFB0B0B0.toInt())
        for (r in 1..rows) {
            val y = firstRowTop + r * pitch
            if (y >= height) break
            for (x in 10 until width - 10) img.setRGB(x, y, 0xFFB0B0B0.toInt())
        }
        for (r in 0 until rows) {
            val top = firstRowTop + r * pitch + pitch / 6
            val bottom = firstRowTop + (r + 1) * pitch - pitch / 6
            for (y in top until bottom) for (x in (width * 0.94).toInt() until (width * 0.98).toInt()) {
                img.setRGB(x, y, 0xFFF5C542.toInt())
            }
        }
        return JvmImage(img)
    }

    @Test
    fun panelTopInsideStickyBarIsNotTreatedAsRowEdge() {
        // 面板顶落在吸顶条内部时，若把面板顶当行边界，就会切出一条
        // 「切换条 + 残缺首行」的假行（真机：123px ≈ 0.95× 行距，混过高度门控）。
        // 正确行为：把边界吸附到第一条真缝，残行因高度不足被剔除。
        val im = occludedFrame(rows = 5, pitch = 100, barHeight = 40)
        val box = intArrayOf(10, 20, 589, 20 + 40 + 5 * 100)
        val lines = RowLines.scan(im, box)
        val result = RowLines.crop(im, box, lines, lines.selfPitch)
        assertEquals(5, result.rows.size, "只应切出 5 条完整行：" + result.rows.map { it.top })
        assertTrue(
            result.rows.all { it.top >= 20 + 40 },
            "第一条不得从吸顶条内部开始：" + result.rows.map { it.top },
        )
    }

    @Test
    fun rowsWithoutGoldPlateAreRejectedAndCounted() {
        // 没有金色底板 = 非成员行（按钮条、分隔带），必须剔除且计数，不能静默消失。
        val im = frame(rows = 4, pitch = 100, withGold = false)
        val box = intArrayOf(10, 20, 589, 20 + 4 * 100)
        val lines = RowLines.scan(im, box)
        val result = RowLines.crop(im, box, lines, lines.selfPitch)
        assertEquals(0, result.rows.size)
        assertEquals(4, result.rejectedByGold, "四条都要记为「无金色底板」")
        assertEquals(0, result.rejectedByHeight)
    }

    @Test
    fun intervalsAreAlwaysAccountedFor() {
        // 行数 + 两类剔除数 = 区间总数：任何一行都有归属，不存在无声丢失。
        val im = frame(rows = 6, pitch = 100)
        val box = intArrayOf(10, 20, 589, 20 + 6 * 100)
        val lines = RowLines.scan(im, box)
        val result = RowLines.crop(im, box, lines, lines.selfPitch)
        assertEquals(result.intervals, result.rows.size + result.rejectedByHeight + result.rejectedByGold)
    }

    @Test
    fun shortSelfPitchIsNotTrusted() {
        // 分隔线不足 4 条时行距不可信：selfPitch 必须是 0，由批次共识接管。
        val lines = cococr.FrameLines(listOf(100, 180), 0.0)
        assertEquals(0.0, lines.selfPitch)
        assertEquals(0.0, RowLines.selfPitch(listOf(100, 180)))
    }

    @Test
    fun consensusPitchUsesTrustedFramesOnly() {
        // 只有线够多的帧参与共识；线少的那帧自算 0，不能污染中位数。
        val scans = listOf(
            cococr.FrameLines(listOf(100, 200, 300, 400, 500), 100.0),
            cococr.FrameLines(listOf(100, 180), 0.0),
            cococr.FrameLines(listOf(100, 201, 302, 403, 504), 101.0),
        )
        assertEquals(100.5, RowLines.consensusPitch(scans), 0.01)
    }

    @Test
    fun heightOutsidePitchRangeIsRejected() {
        // 半行（高度远小于行距）必须被高度判据挡住，不能当成员行上传。
        val im = frame(rows = 3, pitch = 100)
        val box = intArrayOf(10, 20, 589, 20 + 3 * 100)
        val lines = RowLines.scan(im, box)
        val result = RowLines.crop(im, box, lines, lines.selfPitch * 2.0)
        assertTrue(result.rows.isEmpty(), "行距翻倍时所有行都算「半行」")
        assertEquals(lines.separators.size - 1, result.rejectedByHeight)
    }

    @Test
    fun panelEdgeBecomesRowBoundaryWhenItIsFullRowHeight() {
        // 方案 A：贴列表边缘的一行没有下边界缝隙，只要面板边缘到最近一条线正好是一整行
        // （0.80–1.10 倍行距），就把它当作边界切出来——边缘不等于残缺。
        val im = frame(rows = 5, pitch = 100, extraBottom = 100)
        val box = intArrayOf(10, 20, 589, 20 + 6 * 100)
        val lines = RowLines.scan(im, box)
        val result = RowLines.crop(im, box, lines, lines.selfPitch)
        assertEquals(6, result.rows.size, "面板边缘多出的一整行也要切出来：" + result.rows.size)
    }

    @Test
    fun panelEdgeShorterThanFullRowIsNotExtrapolated() {
        // 只露一半的行不能补：面板边缘与最近一条线的距离不足 0.80 倍行距时，不生成行。
        val im = frame(rows = 5, pitch = 100, extraBottom = 40)
        val box = intArrayOf(10, 20, 589, 20 + 5 * 100 + 40)
        val lines = RowLines.scan(im, box)
        val result = RowLines.crop(im, box, lines, lines.selfPitch)
        assertEquals(5, result.rows.size, "半行不得被补成整行")
        assertTrue(result.rows.none { it.bottom > 20 + 5 * 100 }, "不得越过最后一条分隔线")
    }
}
