package com.cocwar.next.domain.repository

import com.cocwar.next.domain.capture.ScreenshotKind
import kotlinx.coroutines.flow.Flow

/** 截图索引的一行（domain 不暴露 Room Entity）。 */
data class ScreenshotBatchInfo(
    val batchId: String,
    val kind: ScreenshotKind,
    val source: String,
    val confidence: Float?,
    val capturedAt: Long,
    val rosterUpdatedAt: Long?,
)

interface ScreenshotIndexRepository {
    fun observeAll(): Flow<List<ScreenshotBatchInfo>>
    suspend fun get(batchId: String): ScreenshotBatchInfo?
    suspend fun upsert(batch: ScreenshotBatchInfo)
    suspend fun updateKind(batchId: String, kind: ScreenshotKind)
    suspend fun markRosterUpdated(batchId: String, updatedAt: Long)
    /** 删除文件已不存在的批次索引；[existingBatchIds] 为空时清空全部索引。 */
    suspend fun prune(existingBatchIds: Set<String>)
}
