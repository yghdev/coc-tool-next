package com.cocwar.next.domain.rule.scope

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/** 东八区自然月（PRD 6.10：固定 UTC+8，不读设备时区）。 */
data class YearMonth(val year: Int, val month: Int) {
    init {
        require(month in 1..12) { "月份必须在 1..12：$month" }
    }
}

/** 左闭右开的月份窗口。 */
data class MonthRange(
    val yearMonth: YearMonth,
    val startInclusiveMillis: Long,
    val endExclusiveMillis: Long,
) {
    init {
        require(startInclusiveMillis < endExclusiveMillis) { "月份窗口必须左闭右开" }
    }
}

/**
 * 月份窗口（PRD 6.10）。
 *
 * 铁律：固定 UTC+8，**不读设备/进程时区**。否则设备时区变化（出差、改系统设置）
 * 会让每月 1 日 0–8 点录入的战报静默跳到上个月，统计数字与记忆不符且极难复现。
 */
object MonthWindow {

    val OFFSET: ZoneOffset = ZoneOffset.ofHours(8)

    fun startInclusiveMillis(year: Int, month: Int): Long =
        LocalDate.of(year, month, 1)
            .atStartOfDay(OFFSET)
            .toInstant()
            .toEpochMilli()

    fun endExclusiveMillis(year: Int, month: Int): Long =
        LocalDate.of(year, month, 1)
            .plusMonths(1)
            .atStartOfDay(OFFSET)
            .toInstant()
            .toEpochMilli()

    fun range(year: Int, month: Int): MonthRange =
        MonthRange(
            yearMonth = YearMonth(year, month),
            startInclusiveMillis = startInclusiveMillis(year, month),
            endExclusiveMillis = endExclusiveMillis(year, month),
        )

    /** 时间戳 → 所属月份（+8 小时后取 UTC 年月，等价于东八区自然月）。 */
    fun yearMonthOf(epochMillis: Long): YearMonth {
        val offsetDateTime = Instant.ofEpochMilli(epochMillis).atOffset(OFFSET)
        return YearMonth(offsetDateTime.year, offsetDateTime.monthValue)
    }

    fun rangeOf(epochMillis: Long): MonthRange {
        val yearMonth = yearMonthOf(epochMillis)
        return range(yearMonth.year, yearMonth.month)
    }
}
