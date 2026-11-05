package com.cocwar.next.feature.backup

import com.cocwar.next.core.ui.format.DateTimeFormat
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * 全量 CSV 导出的建议文件名（PRD FR-8.4）。
 *
 * 形如 `coc-war-export-20261104-1830.csv`，时间固定东八区（PRD 6.10），
 * 与备份 ZIP 命名区分开：CSV 是给 Excel 看的宽表，不是备份。
 */
object CsvExportFileNames {

    private const val PREFIX: String = "coc-war-export-"

    private val TIMESTAMP_FORMATTER: DateTimeFormatter =
        DateTimeFormatter.ofPattern("yyyyMMdd-HHmm", Locale.ROOT)

    /** 例：`coc-war-export-20261104-1830.csv`（东八区）。 */
    fun suggestedFileName(epochMillis: Long): String {
        val timestamp = TIMESTAMP_FORMATTER.format(
            Instant.ofEpochMilli(epochMillis).atOffset(DateTimeFormat.ZONE),
        )
        return "$PREFIX$timestamp.csv"
    }
}
