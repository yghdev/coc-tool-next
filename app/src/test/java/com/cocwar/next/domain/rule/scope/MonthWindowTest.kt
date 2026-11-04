package com.cocwar.next.domain.rule.scope

import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 月份窗口（PRD 6.10 / 回归锁 RL-5 基础版）：固定 UTC+8，不读设备/进程时区。
 *
 * 期望时间戳在测试里用 `java.time` 独立构造（东八区），不调用被测函数生成期望值；
 * 期望的年月值来自 PRD 6.10 的手算规则。
 */
class MonthWindowTest {

    private fun shanghaiEpoch(text: String): Long =
        OffsetDateTime.parse(text).toInstant().toEpochMilli()

    @Test
    fun `固定使用东八区偏移`() {
        assertEquals(ZoneOffset.ofHours(8), MonthWindow.OFFSET)
        assertEquals(8 * 60 * 60, MonthWindow.OFFSET.totalSeconds)
    }

    @Test
    fun `东八区月初边界属于当月`() {
        val novemberStart = shanghaiEpoch("2026-11-01T00:00:00+08:00")

        assertEquals(YearMonth(2026, 11), MonthWindow.yearMonthOf(novemberStart))
    }

    @Test
    fun `东八区十月最后一毫秒属于十月`() {
        val octoberLastMillis = shanghaiEpoch("2026-10-31T23:59:59.999+08:00")

        assertEquals(YearMonth(2026, 10), MonthWindow.yearMonthOf(octoberLastMillis))
    }

    @Test
    fun `月份窗口左闭右开`() {
        val range = MonthWindow.range(2026, 11)

        assertEquals(YearMonth(2026, 11), range.yearMonth)
        assertEquals(shanghaiEpoch("2026-11-01T00:00:00+08:00"), range.startInclusiveMillis)
        assertEquals(shanghaiEpoch("2026-12-01T00:00:00+08:00"), range.endExclusiveMillis)
        assertTrue(range.startInclusiveMillis < range.endExclusiveMillis)

        // 右端点属于下个月；左端点前一毫秒属于上个月。
        assertEquals(YearMonth(2026, 12), MonthWindow.yearMonthOf(range.endExclusiveMillis))
        assertEquals(YearMonth(2026, 10), MonthWindow.yearMonthOf(range.startInclusiveMillis - 1))
    }

    @Test
    fun `任意空月份也能算出窗口且不回落`() {
        // 2026-02 没有数据也必须照常计算窗口（PRD 6.10 / FR-2.2 / FR-4.5）。
        val range = MonthWindow.range(2026, 2)

        assertEquals(YearMonth(2026, 2), range.yearMonth)
        assertEquals(shanghaiEpoch("2026-02-01T00:00:00+08:00"), range.startInclusiveMillis)
        assertEquals(shanghaiEpoch("2026-03-01T00:00:00+08:00"), range.endExclusiveMillis)
    }

    @Test
    fun `rangeOf 用时间戳定位所属月份窗口`() {
        val octoberLastMillis = shanghaiEpoch("2026-10-31T23:59:59.999+08:00")

        val range = MonthWindow.rangeOf(octoberLastMillis)

        assertEquals(MonthWindow.range(2026, 10), range)
    }

    /**
     * RL-5 基础版：把设备默认时区改为 UTC−8 / UTC+14，同一条数据的月份归属不变。
     * 用 try/finally 还原默认时区，避免污染同进程的其他测试。
     */
    @Test
    fun `设备时区改为UTC减8和UTC加14后月份归属不变`() {
        val novemberStart = shanghaiEpoch("2026-11-01T00:00:00+08:00")
        val octoberLastMillis = shanghaiEpoch("2026-10-31T23:59:59.999+08:00")
        val originalTimeZone = TimeZone.getDefault()

        try {
            listOf("GMT-08:00", "GMT+14:00").forEach { zoneId ->
                TimeZone.setDefault(TimeZone.getTimeZone(zoneId))
                assertEquals(zoneId, TimeZone.getDefault().id)

                assertEquals(YearMonth(2026, 11), MonthWindow.yearMonthOf(novemberStart))
                assertEquals(YearMonth(2026, 10), MonthWindow.yearMonthOf(octoberLastMillis))
                assertEquals(
                    shanghaiEpoch("2026-11-01T00:00:00+08:00"),
                    MonthWindow.range(2026, 11).startInclusiveMillis,
                )
            }
        } finally {
            TimeZone.setDefault(originalTimeZone)
        }

        assertEquals(originalTimeZone, TimeZone.getDefault())
    }
}
