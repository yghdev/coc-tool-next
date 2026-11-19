package com.cocwar.next.feature.imports

import com.cocwar.next.core.platform.capture.ScreenshotEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 导入页批次模型（UI-DESIGN-SPEC 7.7.3）纯逻辑测试。
 *
 * 只测「分组 / 缩略图折叠 / 选中回落」三件纯计算，不碰 Compose，也不需要 Robolectric。
 */
class ScreenshotMaterialTest {

    private fun entry(fileName: String, at: Long) =
        ScreenshotEntry(fileName = fileName, capturedAtMillis = at, sizeBytes = 1024L)

    @Test
    fun batchesAreGroupedAndNewestFirst() {
        val entries = listOf(
            entry("shot_100_01.jpg", 1_000L),
            entry("shot_100_02.jpg", 1_001L),
            entry("shot_200_01.jpg", 2_000L),
        )

        val batches = toBatches(entries) { name -> "/tmp/" + name }

        assertEquals(2, batches.size)
        assertEquals("200", batches[0].groupId)
        assertEquals("100", batches[1].groupId)
        assertEquals(1, batches[0].count)
        assertEquals(2, batches[1].count)
        assertEquals(listOf("/tmp/shot_100_01.jpg", "/tmp/shot_100_02.jpg"), batches[1].frames.map { it.path })
    }

    @Test
    fun previewFramesFoldBeyondFour() {
        val entries = (1..6).map { index -> entry("shot_300_0" + index + ".jpg", 3_000L + index) }

        val batch = toBatches(entries) { null }.single()

        assertEquals(6, batch.count)
        assertEquals(MAX_PREVIEW_FRAMES, batch.previewFrames.size)
        assertEquals(2, batch.hiddenCount)
        assertEquals(6, batch.fileNames.size)
    }

    @Test
    fun explicitSelectionWinsOverLatest() {
        val batches = toBatches(
            listOf(entry("shot_100_01.jpg", 1_000L), entry("shot_200_01.jpg", 2_000L)),
        ) { null }

        assertEquals("100", resolveSelectedBatch(batches, "100")?.groupId)
        assertEquals("200", resolveSelectedBatch(batches, null)?.groupId)
    }

    @Test
    fun missingSelectionFallsBackToLatest() {
        val batches = toBatches(listOf(entry("shot_200_01.jpg", 2_000L))) { null }

        assertEquals("200", resolveSelectedBatch(batches, "deleted-batch")?.groupId)
        assertNull(resolveSelectedBatch(emptyList(), "200"))
    }

    @Test
    fun legacySingleFilesBecomeOwnBatches() {
        val batches = toBatches(
            listOf(entry("shot_1000.jpg", 1_000L), entry("shot_2000.jpg", 2_000L)),
        ) { null }

        assertEquals(2, batches.size)
        assertTrue(batches.all { it.count == 1 })
        assertEquals("2000", resolveSelectedBatch(batches, null)?.groupId)
    }

    @Test
    fun importedBatchesAreSkippedByDefaultSelection() {
        val batches = toBatches(
            listOf(entry("shot_100_01.jpg", 1_000L), entry("shot_200_01.jpg", 2_000L)),
        ) { null }

        assertEquals(
            "最新一批已导入 → 默认回落到下一批可用的",
            "100",
            resolveSelectedBatch(batches, null, setOf("200"))?.groupId,
        )
        assertEquals(
            "显式选中的批次已导入 → 也不能再给它",
            "100",
            resolveSelectedBatch(batches, "200", setOf("200"))?.groupId,
        )
        assertEquals(
            "未导入的显式选择仍然优先",
            "200",
            resolveSelectedBatch(batches, "200", setOf("100"))?.groupId,
        )
        assertEquals(1, availableBatches(batches, setOf("200")).size)
    }

    @Test
    fun everyBatchImportedLeavesNoMaterial() {
        val batches = toBatches(listOf(entry("shot_200_01.jpg", 2_000L))) { null }

        assertNull(resolveSelectedBatch(batches, "200", setOf("200")))
        assertTrue(availableBatches(batches, setOf("200")).isEmpty())
    }

    @Test
    fun materialEmptyOnlyWhenEveryBatchIsImported() {
        val batches = toBatches(
            listOf(entry("shot_100_01.jpg", 1_000L), entry("shot_200_01.jpg", 2_000L)),
        ) { null }

        assertNull("空图库仍走原来的空态", screenshotMaterialEmpty(emptyList(), emptyMap()))
        assertNull(
            "还有可用批次就不算全导入",
            screenshotMaterialEmpty(batches, mapOf("100" to 1)),
        )
        assertEquals(
            "全部导入 → 文案说清最近一批是第 N 场",
            ScreenshotMaterialEmpty(latestImportedOrdinal = 3),
            screenshotMaterialEmpty(batches, mapOf("200" to 3, "100" to 2)),
        )
    }
}
