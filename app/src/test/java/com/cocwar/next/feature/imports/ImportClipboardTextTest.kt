package com.cocwar.next.feature.imports

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 回程粘贴分类（spec 7.7.7）纯逻辑测试。 */
class ImportClipboardTextTest {

    private val prompt = "你是部落冲突战报识别助手，请把截图里的表格转成 CSV，列顺序固定。"

    @Test
    fun multiLineSeparatedTextIsCsv() {
        val kind = classifyClipboard("编号,名称,星数\n1,示例,3", prompt)
        assertTrue(kind is ClipboardPasteKind.Csv)
        assertEquals("编号,名称,星数\n1,示例,3", (kind as ClipboardPasteKind.Csv).text)
    }

    @Test
    fun tabSeparatedTextIsCsv() {
        val kind = classifyClipboard("编号\t名称\n1\t示例", prompt)
        assertTrue(kind is ClipboardPasteKind.Csv)
    }

    @Test
    fun promptTextIsDetected() {
        assertEquals(ClipboardPasteKind.Prompt, classifyClipboard(prompt, prompt))
        assertEquals(
            ClipboardPasteKind.Prompt,
            classifyClipboard("  " + prompt + "\n补充一句", prompt),
        )
    }

    @Test
    fun singleLineIsNotCsv() {
        assertEquals(ClipboardPasteKind.NotCsv, classifyClipboard("编号,名称,星数", prompt))
        assertEquals(ClipboardPasteKind.NotCsv, classifyClipboard("随便一段话\n第二行", prompt))
        assertEquals(ClipboardPasteKind.NotCsv, classifyClipboard("   ", prompt))
    }

    @Test
    fun missingPromptSkipsPromptCheck() {
        assertTrue(classifyClipboard(prompt, null) is ClipboardPasteKind.NotCsv)
    }
}
