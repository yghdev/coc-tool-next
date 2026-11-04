package com.cocwar.next.feature.backup

import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 备份文件命名（PRD 7.1 `coc_war_backup_<yyyyMMdd_HHmmss>.zip`）。
 *
 * 时间固定东八区（PRD 6.10）：同一时刻在任何设备时区下文件名一致。
 */
class BackupFileNamesTest {

    @Test
    fun `formats east eight time with second precision`() {
        val millis = LocalDateTime.of(2026, 11, 4, 18, 30, 0)
            .toInstant(ZoneOffset.ofHours(8))
            .toEpochMilli()

        assertEquals(
            "coc_war_backup_20261104_183000.zip",
            BackupFileNames.suggestedExportFileName(millis),
        )
    }

    @Test
    fun `crosses to the next day in UTC plus eight`() {
        // 2026-11-04T16:30Z = 东八区 2026-11-05 00:30
        val millis = Instant.parse("2026-11-04T16:30:00Z").toEpochMilli()

        assertEquals(
            "coc_war_backup_20261105_003000.zip",
            BackupFileNames.suggestedExportFileName(millis),
        )
    }
}
