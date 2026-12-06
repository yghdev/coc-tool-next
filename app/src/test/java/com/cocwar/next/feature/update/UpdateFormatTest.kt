package com.cocwar.next.feature.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 更新界面的换算（PRD FR-13.4）：只锁「显示成什么样」，不涉及业务判定。 */
class UpdateFormatTest {

    @Test
    fun `字节换算成一位小数的 MB`() {
        assertEquals("4.8", UpdateFormat.sizeMib(5_012_098L))
        assertEquals("0.0", UpdateFormat.sizeMib(0L))
    }

    @Test
    fun `进度百分比向下取整`() {
        assertEquals(0, UpdateFormat.progressPercent(0, 1000))
        assertEquals(47, UpdateFormat.progressPercent(479, 1000))
        assertEquals(100, UpdateFormat.progressPercent(1000, 1000))
    }

    @Test
    fun `总长为零时进度按零处理`() {
        assertEquals(0, UpdateFormat.progressPercent(10, 0))
    }

    @Test
    fun `更新日志最多六行并标记被截断`() {
        val notes = (1..8).joinToString("\n") { "第" + it + "行" }
        assertEquals(6, UpdateFormat.notesLines(notes).size)
        assertTrue(UpdateFormat.notesTruncated(notes))
    }

    @Test
    fun `六行以内不标记截断`() {
        val notes = "第一行\n第二行"
        assertEquals(listOf("第一行", "第二行"), UpdateFormat.notesLines(notes))
        assertFalse(UpdateFormat.notesTruncated(notes))
    }

    @Test
    fun `空白更新日志得到空列表`() {
        assertTrue(UpdateFormat.notesLines(null).isEmpty())
        assertTrue(UpdateFormat.notesLines("   ").isEmpty())
    }

    @Test
    fun `上次检查时间按东八区显示`() {
        // 1765000000000 = 2026-12-06 13:46:40 (+08:00)
        assertEquals("12-06 13:46", UpdateFormat.lastCheckedLabel(1_765_000_000_000L))
    }
}
