package com.cocwar.next.data.repository

import com.cocwar.next.core.platform.capture.TraceStore
import com.cocwar.next.data.local.dao.RecognitionTraceDao
import com.cocwar.next.data.local.entity.RecognitionTraceEntity
import com.cocwar.next.domain.model.RecognitionTrace
import com.cocwar.next.domain.model.RecognitionTraceKind
import com.cocwar.next.domain.repository.RecognitionTraceRepository
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * 溯源图仓库实现（PRD FR-7.7）。
 *
 * 关键约束：**索引行与文件一起删**。删除入口只有 [deleteByBatch]，
 * 内部先删文件再删行——反过来的话删文件失败会留下「表里没行、盘上有图」的垃圾。
 */
@Singleton
class RecognitionTraceRepositoryImpl @Inject constructor(
    private val dao: RecognitionTraceDao,
    private val store: TraceStore,
) : RecognitionTraceRepository {

    override suspend fun record(trace: RecognitionTrace) {
        dao.upsert(trace.toEntity())
    }

    override suspend fun getByBatch(batchId: String): RecognitionTrace? =
        dao.getByBatch(batchId)?.toDomain()

    override suspend fun getByEvent(eventId: String): RecognitionTrace? =
        dao.getByEvent(eventId)?.toDomain()

    override suspend fun get(traceId: String): RecognitionTrace? =
        dao.get(traceId)?.toDomain()

    override suspend fun bindEvent(batchId: String, eventId: String) {
        dao.bindEvent(batchId, eventId)
    }

    override suspend fun deleteByEvent(eventId: String) {
        // 先删文件再删行：反过来的话删文件失败会留下「表里没行、盘上有图」的垃圾。
        dao.rowsOfEvent(eventId).forEach { store.delete(it.fileName) }
        dao.deleteByEvent(eventId)
    }

    override suspend fun deleteByBatch(batchId: String) {
        dao.rowsOfBatch(batchId).forEach { store.delete(it.fileName) }
        dao.deleteByBatch(batchId)
    }

    override fun filePathOf(trace: RecognitionTrace): String? = store.absolutePath(trace.fileName)

    override fun observeTraceBatchId(eventId: String): Flow<String?> =
        dao.observeBatchIdOfEvent(eventId)

    override fun observeTotalBytes(): Flow<Long> = dao.observeTotalBytes().map { it ?: 0L }

    private fun RecognitionTrace.toEntity(): RecognitionTraceEntity = RecognitionTraceEntity(
        traceId = traceId,
        batchId = batchId,
        kind = kind.wire,
        fileName = fileName,
        rowCount = rowCount,
        width = width,
        height = height,
        bytes = bytes,
        createdAt = createdAt,
        eventId = eventId,
    )

    private fun RecognitionTraceEntity.toDomain(): RecognitionTrace = RecognitionTrace(
        traceId = traceId,
        batchId = batchId,
        kind = RecognitionTraceKind.fromWire(kind),
        fileName = fileName,
        rowCount = rowCount,
        width = width,
        height = height,
        bytes = bytes,
        createdAt = createdAt,
        eventId = eventId,
    )
}
