package com.cocwar.next.core.platform.capture

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.cocwar.next.domain.capture.ScreenshotKind
import com.cocwar.next.domain.repository.ScreenshotBatchInfo
import com.cocwar.next.domain.repository.ScreenshotIndexRepository
import kotlinx.coroutines.flow.first

/**
 * 为升级前/索引缺失的截图批次补建类型。
 *
 * 旧版本没有 screenshot_batches 行；只按索引过滤会让这些截图从战报/花名册选择器里消失。
 * 这里只在索引缺失时读前 3 帧做一次分类，分类失败也落一条 UNKNOWN，保证图库可手动纠正。
 */
object ScreenshotKindBackfill {

    suspend fun ensureKinds(
        entries: List<ScreenshotEntry>,
        gallery: ScreenshotGallery,
        index: ScreenshotIndexRepository,
    ): Map<String, ScreenshotKind> {
        val groups = ScreenshotGrouping.group(entries)
        val existing = runCatching { index.observeAll().first() }
            .getOrDefault(emptyList())
            .associate { it.batchId to it.kind }
        val kinds = existing.toMutableMap()
        groups.forEach { group ->
            if (kinds.containsKey(group.groupId)) return@forEach
            val classification = classifyGroup(group, gallery)
            runCatching {
                index.upsert(
                    ScreenshotBatchInfo(
                        batchId = group.groupId,
                        kind = classification.kind,
                        source = "AUTO",
                        confidence = classification.confidence,
                        capturedAt = group.capturedAtMillis,
                        rosterUpdatedAt = null,
                    ),
                )
            }
            kinds[group.groupId] = classification.kind
        }
        return kinds
    }

    private fun classifyGroup(group: ScreenshotGroup, gallery: ScreenshotGallery): ScreenshotClassification {
        val bitmaps = group.entries.take(3).mapNotNull { entry ->
            gallery.absolutePath(entry.fileName)?.let { path ->
                runCatching { BitmapFactory.decodeFile(path) }.getOrNull()
            }
        }
        return try {
            ScreenshotClassifier.classifyBatch(bitmaps)
        } finally {
            bitmaps.forEach(Bitmap::recycle)
        }
    }
}