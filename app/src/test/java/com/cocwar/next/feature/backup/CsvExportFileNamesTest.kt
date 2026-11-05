package com.cocwar.next.feature.backup

import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * CSV 导出文件名（PRD FR-8.4 / 6.10）：时间固定东八区，与备份 ZIP 命名区分。
 */
class CsvExportFileNamesTest {

    @Test
    fun `uses UTC+8 date and time in file name`() {
        // UTC 10:30 = 东八区 18:30，同一天。
        val epochMillis = Instant.parse("2026-11-04T10:30:00Z").toEpochMilli()

        assertEquals(
            "coc-war-export-20261104-1830.csv",
            CsvExportFileNames.suggestedFileName(epochMillis),
        )
    }

    @Test
    fun `late UTC evening rolls over to next UTC+8 date`() {
        // UTC 2026-11-03 16:30 = 东八区 2026-11-04 00:30。
        val epochMillis = Instant.parse("2026-11-03T16:30:00Z").toEpochMilli()

        assertEquals(
            "coc-war-export-20261104-0030.csv",
            CsvExportFileNames.suggestedFileName(epochMillis),
        )
    }

    @Test
    fun `file name has csv extension and export prefix`() {
        val name = CsvExportFileNames.suggestedFileName(1_800_000_000_000L)

        assertTrue(name.startsWith("coc-war-export-"))
        assertTrue(name.endsWith(".csv"))
    }
}
