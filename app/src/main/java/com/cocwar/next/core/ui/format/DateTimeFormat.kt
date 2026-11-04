package com.cocwar.next.core.ui.format

import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * 界面日期/月份格式化。
 *
 * 统一固定东八区 UTC+8（PRD 6.10）：列表、详情显示的时间不受设备时区影响，
 * 与归档月份口径保持一致。界面文案一律用本工具，不在 Composable 里各自格式化。
 */
object DateTimeFormat {

    val ZONE: ZoneOffset = ZoneOffset.ofHours(8)

    private val dateTimeFormatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale.ROOT)

    private val dateFormatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern("yyyy-MM-dd", Locale.ROOT)

    /** 例：`2026-11-04 18:30`（东八区）。 */
    fun formatDateTime(epochMillis: Long): String =
        dateTimeFormatter.format(Instant.ofEpochMilli(epochMillis).atOffset(ZONE))

    /** 例：`2026-11-04`（东八区）。 */
    fun formatDate(epochMillis: Long): String =
        dateFormatter.format(Instant.ofEpochMilli(epochMillis).atOffset(ZONE))

    /** 例：`2026年11月`。 */
    fun formatMonth(year: Int, month: Int): String = "${year}年${month}月"

    /** 例：`2026年11月4日`（详情日期选择用）。 */
    fun formatChineseDate(epochMillis: Long): String {
        val date = Instant.ofEpochMilli(epochMillis).atOffset(ZONE)
        return "${date.year}年${date.monthValue}月${date.dayOfMonth}日"
    }
}
