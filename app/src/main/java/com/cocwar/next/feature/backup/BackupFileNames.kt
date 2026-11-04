package com.cocwar.next.feature.backup

import com.cocwar.next.core.ui.format.DateTimeFormat
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * 备份文件命名（PRD 7.1：`coc_war_backup_<yyyyMMdd_HHmmss>.zip`）。
 *
 * 时间固定东八区（PRD 6.10）：文件名里的时间不受设备时区影响，
 * 与界面显示、归档月份口径一致。
 */
object BackupFileNames {

    /** 建议的导出文件名前缀（PRD 7.1）。 */
    private const val PREFIX: String = "coc_war_backup_"

    private val TIMESTAMP_FORMATTER: DateTimeFormatter =
        DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss", Locale.ROOT)

    /** 例：`coc_war_backup_20261104_183000.zip`（东八区）。 */
    fun suggestedExportFileName(epochMillis: Long): String {
        val timestamp = TIMESTAMP_FORMATTER.format(
            Instant.ofEpochMilli(epochMillis).atOffset(DateTimeFormat.ZONE),
        )
        return "$PREFIX$timestamp.zip"
    }
}
