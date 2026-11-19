package com.cocwar.next.core.platform

import com.cocwar.next.core.platform.capture.ScreenshotEntry
import com.cocwar.next.core.platform.capture.ScreenshotGrouping
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 截图分组（PRD FR-11.5）：一次滚动截屏的多张图必须归为一组。
 *
 * 文件名是唯一可持久化的分组依据（不引入数据库表）：
 * `shot_<批次>_<序号>.jpg`；旧版 `shot_<时间戳>.jpg` 退化为单张组。
 */
class ScreenshotGroupingTest {

    @Test
    fun `parses new batch file name`() {
        val parsed = ScreenshotGrouping.parse("shot_1794305898512_07.jpg")
        assertEquals("1794305898512", parsed?.groupId)
        assertEquals(7, parsed?.index)
    }

    @Test
    fun `legacy single file becomes group with index zero`() {
        val parsed = ScreenshotGrouping.parse("shot_1794305898512.jpg")
        assertEquals("1794305898512", parsed?.groupId)
        assertEquals(0, parsed?.index)
    }

    @Test
    fun `rejects names that do not follow the convention`() {
        assertNull(ScreenshotGrouping.parse("IMG_0001.jpg"))
        assertNull(ScreenshotGrouping.parse("shot_abc_01.jpg"))
        assertNull(ScreenshotGrouping.parse("shot.png"))
    }

    @Test
    fun `generated name round trips and sorts by frame index`() {
        val names = (1..12).map { ScreenshotGrouping.fileName(groupId = 1_794_305_898_512L, index = it) }
        assertEquals("shot_1794305898512_01.png", names.first())
        assertEquals("shot_1794305898512_12.png", names.last())
        // 旧版 .jpg 仍能被解析（升级不丢历史截图）。
        assertEquals(7, ScreenshotGrouping.parse("shot_1794305898512_07.jpg")?.index)
        assertEquals(names, names.sorted())
        assertEquals((1..12).toList(), names.map { ScreenshotGrouping.parse(it)!!.index })
    }

    @Test
    fun `groups one scroll capture together and keeps frame order`() {
        // 同一批：落盘时间可能相同（同一毫秒），必须仍按帧序号排
        val batch = (1..4).map {
            ScreenshotEntry(
                fileName = ScreenshotGrouping.fileName(100L, it),
                capturedAtMillis = 5_000L,
                sizeBytes = 100L,
            )
        }.shuffled()
        val single = ScreenshotEntry("shot_50.jpg", 1_000L, 10L)

        val groups = ScreenshotGrouping.group(batch + single)

        assertEquals(2, groups.size)
        assertEquals(listOf("100"), listOf(groups[0].groupId))
        assertEquals(4, groups[0].entries.size)
        assertEquals(
            (1..4).map { ScreenshotGrouping.fileName(100L, it) },
            groups[0].entries.map { it.fileName },
        )
        assertTrue(groups[1].isSingle)
    }

    @Test
    fun `groups are sorted newest first`() {
        val groups = ScreenshotGrouping.group(
            listOf(
                ScreenshotEntry("shot_10_01.jpg", 1_000L, 1L),
                ScreenshotEntry("shot_20_01.jpg", 2_000L, 1L),
                ScreenshotEntry("shot_30.jpg", 3_000L, 1L),
            ),
        )
        assertEquals(listOf("30", "20", "10"), groups.map { it.groupId })
    }

    @Test
    fun `group metadata sums size and uses first frame time`() {
        val group = ScreenshotGrouping.group(
            listOf(
                ScreenshotEntry("shot_10_02.jpg", 1_200L, 20L),
                ScreenshotEntry("shot_10_01.jpg", 1_000L, 30L),
            ),
        ).single()
        assertEquals(1_000L, group.capturedAtMillis)
        assertEquals(50L, group.totalBytes)
    }
}
