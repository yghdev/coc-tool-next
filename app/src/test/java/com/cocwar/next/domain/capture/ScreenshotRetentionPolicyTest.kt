package com.cocwar.next.domain.capture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 截图保留期清理规则（PRD FR-11.8）。
 *
 * 铁律：**没导入过的批次永远不自动删**；判不准就留着。
 */
class ScreenshotRetentionPolicyTest {

    private val day = 24L * 60L * 60L * 1000L
    private val now = 1_800_000_000_000L

    private fun entry(fileName: String, ageDays: Int, bytes: Long = 1000L) =
        RetentionEntry(fileName, now - ageDays * day, bytes)

    private fun war(): ScreenshotKind = ScreenshotKind.WAR

    @Test
    fun neverRetentionDeletesNothing() {
        val plan = ScreenshotRetentionPolicy.plan(
            entries = listOf(entry("shot_1_01.png", 365)),
            kindOf = { war() },
            importedBatchIds = setOf("1"),
            retention = ScreenshotRetention.NEVER,
            nowMillis = now,
        )
        assertTrue("设为从不清理时一行都不能删", plan.isEmpty)
    }

    @Test
    fun importedBatchBeyondRetentionIsDeleted() {
        val plan = ScreenshotRetentionPolicy.plan(
            entries = listOf(entry("shot_1_01.png", 10), entry("shot_1_02.png", 10)),
            kindOf = { war() },
            importedBatchIds = setOf("1"),
            retention = ScreenshotRetention.DAYS_7,
            nowMillis = now,
        )
        assertEquals("整批一起删", listOf("shot_1_01.png", "shot_1_02.png"), plan.fileNames)
        assertEquals(listOf("1"), plan.batchIds)
        assertEquals(2000L, plan.bytes)
    }

    @Test
    fun unimportedBatchIsNeverDeleted() {
        val plan = ScreenshotRetentionPolicy.plan(
            entries = listOf(entry("shot_9_01.png", 365)),
            kindOf = { war() },
            importedBatchIds = setOf("1"),
            retention = ScreenshotRetention.DAYS_1,
            nowMillis = now,
        )
        assertTrue("没导入过的批次是待处理材料，绝不能删", plan.isEmpty)
    }

    @Test
    fun withinRetentionIsKept() {
        val plan = ScreenshotRetentionPolicy.plan(
            entries = listOf(entry("shot_1_01.png", 3)),
            kindOf = { war() },
            importedBatchIds = setOf("1"),
            retention = ScreenshotRetention.DAYS_7,
            nowMillis = now,
        )
        assertTrue("还没到期就留着", plan.isEmpty)
    }

    @Test
    fun unclassifiedBatchIsKept() {
        // 类型未知的批次还要用户先分类，删了就没法再问。
        val plan = ScreenshotRetentionPolicy.plan(
            entries = listOf(entry("shot_1_01.png", 365)),
            kindOf = { null },
            importedBatchIds = setOf("1"),
            retention = ScreenshotRetention.DAYS_1,
            nowMillis = now,
        )
        assertTrue("类型未知的批次不自动删", plan.isEmpty)
    }

    @Test
    fun batchIdParsesFromFileName() {
        assertEquals("1795938686236", ScreenshotRetentionPolicy.batchIdOf("shot_1795938686236_01.png"))
        assertEquals("1795938686236", ScreenshotRetentionPolicy.batchIdOf("shot_1795938686236_12.jpg"))
        assertNull(ScreenshotRetentionPolicy.batchIdOf("random.png"))
    }

    @Test
    fun wireValueRoundTrips() {
        ScreenshotRetention.entries.forEach { option ->
            assertEquals(option, ScreenshotRetention.fromWireValue(option.wireValue))
        }
        assertEquals(ScreenshotRetention.DEFAULT, ScreenshotRetention.fromWireValue(null))
        assertEquals(ScreenshotRetention.DEFAULT, ScreenshotRetention.fromWireValue("bogus"))
    }
}
