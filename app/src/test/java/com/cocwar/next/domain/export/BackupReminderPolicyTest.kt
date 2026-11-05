package com.cocwar.next.domain.export

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 14 天备份提醒策略（PRD FR-8.6）：空库/从未导出/13/14/15 天/hash 变化的边界。
 */
class BackupReminderPolicyTest {

    private val dayMillis: Long = 86_400_000L
    private val now: Long = 1_700_000_000_000L
    private val currentHash = "hash-current"

    private fun evaluate(
        lastExportAt: Long?,
        lastExportHash: String? = "hash-current",
        currentHash: String = this.currentHash,
        hasData: Boolean = true,
    ): BackupReminder? = BackupReminderPolicy.evaluate(
        nowMillis = now,
        lastExportAt = lastExportAt,
        lastExportHash = lastExportHash,
        currentHash = currentHash,
        hasData = hasData,
    )

    private fun daysAgo(days: Long): Long = now - days * dayMillis

    @Test
    fun `阈值为14天`() {
        assertEquals(14L, BackupReminderPolicy.THRESHOLD_DAYS)
    }

    @Test
    fun `空库不提醒`() {
        assertNull(evaluate(lastExportAt = null, hasData = false))
        assertNull(evaluate(lastExportAt = daysAgo(100), hasData = false))
    }

    @Test
    fun `有数据但从未导出时提醒NEVER_EXPORTED`() {
        val reminder = evaluate(lastExportAt = null, lastExportHash = null)

        assertEquals(BackupReminder.Kind.NEVER_EXPORTED, reminder?.kind)
        assertNull(reminder?.daysSinceExport)
        assertEquals(true, reminder?.dataChanged)
    }

    @Test
    fun `lastExportAt为空但hash存在时仍按从未导出处理`() {
        val reminder = evaluate(lastExportAt = null, lastExportHash = "hash-old")

        assertEquals(BackupReminder.Kind.NEVER_EXPORTED, reminder?.kind)
    }

    @Test
    fun `13天且数据变化不提醒`() {
        assertNull(evaluate(lastExportAt = daysAgo(13), lastExportHash = "hash-old"))
    }

    @Test
    fun `恰好14天且数据变化不提醒 必须严格大于14天`() {
        assertNull(evaluate(lastExportAt = daysAgo(14), lastExportHash = "hash-old"))
    }

    @Test
    fun `14天23小时后仍不提醒 天数向下取整`() {
        assertNull(evaluate(lastExportAt = daysAgo(14) - 23 * 3_600_000L, lastExportHash = "hash-old"))
    }

    @Test
    fun `15天且数据变化时提醒STALE_AND_CHANGED`() {
        val reminder = evaluate(lastExportAt = daysAgo(15), lastExportHash = "hash-old")

        assertEquals(BackupReminder.Kind.STALE_AND_CHANGED, reminder?.kind)
        assertEquals(15L, reminder?.daysSinceExport)
        assertEquals(true, reminder?.dataChanged)
    }

    @Test
    fun `15天但数据未变化不提醒`() {
        assertNull(evaluate(lastExportAt = daysAgo(15), lastExportHash = "hash-current"))
    }

    @Test
    fun `100天未变化也不提醒 只看hash`() {
        assertNull(evaluate(lastExportAt = daysAgo(100), lastExportHash = "hash-current"))
    }

    @Test
    fun `上次导出hash为空且超过14天时按已变化处理并提醒`() {
        val reminder = evaluate(lastExportAt = daysAgo(15), lastExportHash = null)

        assertEquals(BackupReminder.Kind.STALE_AND_CHANGED, reminder?.kind)
        assertEquals(15L, reminder?.daysSinceExport)
        assertEquals(true, reminder?.dataChanged)
    }

    @Test
    fun `上次导出hash为空但未超过14天时不提醒`() {
        assertNull(evaluate(lastExportAt = daysAgo(5), lastExportHash = null))
    }

    @Test
    fun `负时间差按0天处理不提醒`() {
        assertNull(evaluate(lastExportAt = now + 5 * dayMillis, lastExportHash = "hash-old"))
    }

    @Test
    fun `天数按整天向下取整`() {
        val reminder = evaluate(lastExportAt = daysAgo(30) - 12 * 3_600_000L, lastExportHash = "hash-old")

        assertEquals(30L, reminder?.daysSinceExport)
    }
}
