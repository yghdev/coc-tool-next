package com.cocwar.next.feature.imports

import com.cocwar.next.domain.model.RecognitionTrace
import com.cocwar.next.domain.repository.RecognitionTraceRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

/**
 * 溯源图仓库的内存替身（PRD FR-7.7）。
 *
 * 导入页只在保存成功时调一次 [bindEvent]，其余方法用不到；
 * 记录调用便于断言「保存后确实回填了 eventId」。
 */
internal class FakeRecognitionTraceRepository : RecognitionTraceRepository {

    /** 已发生的绑定：(batchId, eventId)。 */
    val bindings: MutableList<Pair<String, String>> = mutableListOf()

    private val traces = mutableMapOf<String, RecognitionTrace>()

    override suspend fun record(trace: RecognitionTrace) {
        traces[trace.batchId ?: trace.traceId] = trace
    }

    override suspend fun getByBatch(batchId: String): RecognitionTrace? = traces[batchId]

    override suspend fun getByEvent(eventId: String): RecognitionTrace? =
        traces.values.firstOrNull { it.eventId == eventId }

    override suspend fun get(traceId: String): RecognitionTrace? =
        traces.values.firstOrNull { it.traceId == traceId }

    override suspend fun bindEvent(batchId: String, eventId: String) {
        bindings += batchId to eventId
    }

    override suspend fun deleteByEvent(eventId: String) {
        traces.values.filter { it.eventId == eventId }
            .forEach { traces.remove(it.batchId ?: it.traceId) }
    }

    override suspend fun deleteByBatch(batchId: String) {
        traces.remove(batchId)
    }

    override fun filePathOf(trace: RecognitionTrace): String? = null

    override fun observeTraceBatchId(eventId: String): Flow<String?> =
        flowOf(traces.values.firstOrNull { it.eventId == eventId }?.batchId)

    override fun observeTotalBytes(): Flow<Long> = flowOf(0L)
}
