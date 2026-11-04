package com.cocwar.next.feature.eventdetail

import java.time.LocalDate
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 详情页纯格式化/日期换算（PRD 6.10 固定东八区、DatePicker 的 UTC 毫秒约定）。
 */
class EventDetailFormatTest {

    @Test
    fun `ratio formats as one decimal percent`() {
        assertEquals("0.0%", EventDetailFormat.formatRatio(0.0))
        assertEquals("50.0%", EventDetailFormat.formatRatio(0.5))
        assertEquals("100.0%", EventDetailFormat.formatRatio(1.0))
    }

    @Test
    fun `average destruction formats as one decimal percent`() {
        assertEquals("0.0%", EventDetailFormat.formatPercent(0.0))
        assertEquals("75.5%", EventDetailFormat.formatPercent(75.5))
        assertEquals("100.0%", EventDetailFormat.formatPercent(100.0))
    }

    @Test
    fun `epoch millis converts to UTC+8 calendar date regardless of device timezone`() {
        assertEquals(LocalDate.of(2026, 11, 4), EventDetailFormat.localDateOf(FIXED_CREATED_AT))

        // 东八区 2026-11-04 06:00 = UTC 2026-11-03 22:00，仍必须算 11-04。
        val earlyMorning = LocalDate.of(2026, 11, 4)
            .atTime(6, 0)
            .atOffset(java.time.ZoneOffset.ofHours(8))
            .toInstant()
            .toEpochMilli()
        assertEquals(LocalDate.of(2026, 11, 4), EventDetailFormat.localDateOf(earlyMorning))
    }

    @Test
    fun `date picker utc millis round trips`() {
        val date = LocalDate.of(2026, 10, 15)
        val pickerMillis = EventDetailFormat.utcDatePickerMillis(date)

        assertEquals(LocalDate.of(2026, 10, 15), EventDetailFormat.localDateOfDatePickerMillis(pickerMillis))
    }

    @Test
    fun `epoch millis at keeps the chosen date and local time`() {
        val millis = EventDetailFormat.epochMillisAt(
            date = LocalDate.of(2026, 10, 15),
            time = LocalTime.of(18, 30),
        )

        assertEquals(LocalDate.of(2026, 10, 15), EventDetailFormat.localDateOf(millis))
        assertEquals("2026-10-15T18:30+08:00", java.time.Instant.ofEpochMilli(millis)
            .atOffset(java.time.ZoneOffset.ofHours(8)).toString())
    }
}
