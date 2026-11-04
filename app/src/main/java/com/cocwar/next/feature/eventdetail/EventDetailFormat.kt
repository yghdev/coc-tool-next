package com.cocwar.next.feature.eventdetail

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import java.util.Locale
import com.cocwar.next.domain.rule.scope.MonthWindow

/**
 * 详情页的纯格式化工具（百分比、日期换算）。
 *
 * 时间一律显式使用东八区（PRD 6.10），不读设备时区；
 * DatePicker 的 `selectedDateMillis` 是 UTC 零点，所以来回转换必须显式指定 UTC。
 */
object EventDetailFormat {

    private val UTC: ZoneOffset = ZoneOffset.UTC

    /** 比率 0..1 → `"42.9%"`；分母为 0 时 domain 已返回 0，这里不会出现 NaN。 */
    fun formatRatio(ratio: Double): String =
        String.format(Locale.ROOT, "%.1f%%", (ratio * 100).coerceIn(0.0, 100.0))

    /** 已是百分数 0..100 → `"87.5%"`。 */
    fun formatPercent(percent: Double): String =
        String.format(Locale.ROOT, "%.1f%%", percent.coerceIn(0.0, 100.0))

    /** epoch 毫秒 → 东八区自然日。 */
    fun localDateOf(epochMillis: Long): LocalDate =
        Instant.ofEpochMilli(epochMillis).atOffset(MonthWindow.OFFSET).toLocalDate()

    /** 东八区自然日 + 钟点 → epoch 毫秒（改日期时保留原时刻，避免同日内顺序乱跳）。 */
    fun epochMillisAt(date: LocalDate, time: LocalTime): Long =
        date.atTime(time).atOffset(MonthWindow.OFFSET).toInstant().toEpochMilli()

    /** DatePicker 初始值：东八区自然日对应的 UTC 零点毫秒。 */
    fun utcDatePickerMillis(date: LocalDate): Long =
        date.atStartOfDay(UTC).toInstant().toEpochMilli()

    /** DatePicker 返回值（UTC 零点毫秒）→ 被选中的自然日。 */
    fun localDateOfDatePickerMillis(utcMillis: Long): LocalDate =
        Instant.ofEpochMilli(utcMillis).atZone(UTC).toLocalDate()
}
