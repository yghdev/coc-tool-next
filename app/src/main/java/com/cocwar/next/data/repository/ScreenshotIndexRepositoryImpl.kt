package com.cocwar.next.data.repository

import com.cocwar.next.data.local.dao.ScreenshotBatchDao
import com.cocwar.next.data.local.entity.ScreenshotBatchEntity
import com.cocwar.next.domain.capture.ScreenshotKind
import com.cocwar.next.domain.repository.ScreenshotBatchInfo
import com.cocwar.next.domain.repository.ScreenshotIndexRepository
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

@Singleton
class ScreenshotIndexRepositoryImpl @Inject constructor(
    private val dao: ScreenshotBatchDao,
) : ScreenshotIndexRepository {

    override fun observeAll(): Flow<List<ScreenshotBatchInfo>> =
        dao.observeAll().map { list -> list.map { it.toInfo() } }

    override suspend fun get(batchId: String): ScreenshotBatchInfo? =
        dao.get(batchId)?.toInfo()

    override suspend fun upsert(batch: ScreenshotBatchInfo) {
        dao.upsert(batch.toEntity())
    }

    override suspend fun updateKind(batchId: String, kind: ScreenshotKind) {
        if (dao.get(batchId) == null) {
            // 升级前的截图没有索引行；图库里手动改类型时必须补建，否则 UPDATE 是空操作。
            dao.upsert(
                ScreenshotBatchEntity(
                    batchId = batchId,
                    kind = kind.name,
                    source = "USER",
                    confidence = 1f,
                    capturedAt = System.currentTimeMillis(),
                    rosterUpdatedAt = null,
                ),
            )
        } else {
            dao.updateKind(batchId, kind.name)
        }
    }

    override suspend fun markRosterUpdated(batchId: String, updatedAt: Long) {
        dao.markRosterUpdated(batchId, updatedAt)
    }

    override suspend fun prune(existingBatchIds: Set<String>) {
        if (existingBatchIds.isEmpty()) {
            dao.deleteAll()
        } else {
            dao.deleteMissing(existingBatchIds.toList())
        }
    }

    private fun ScreenshotBatchEntity.toInfo(): ScreenshotBatchInfo = ScreenshotBatchInfo(
        batchId = batchId,
        kind = ScreenshotKind.fromStorage(kind),
        source = source,
        confidence = confidence,
        capturedAt = capturedAt,
        rosterUpdatedAt = rosterUpdatedAt,
    )

    private fun ScreenshotBatchInfo.toEntity(): ScreenshotBatchEntity = ScreenshotBatchEntity(
        batchId = batchId,
        kind = kind.name,
        source = source,
        confidence = confidence,
        capturedAt = capturedAt,
        rosterUpdatedAt = rosterUpdatedAt,
    )
}