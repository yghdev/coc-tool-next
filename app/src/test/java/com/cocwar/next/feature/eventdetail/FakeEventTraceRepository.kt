package com.cocwar.next.feature.eventdetail

import com.cocwar.next.domain.model.RecognitionTrace
import com.cocwar.next.domain.repository.RecognitionTraceRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

/** 溯源图仓库替身（PRD FR-7.7）：详情页只读「这场有没有溯源图」。 */
internal class FakeEventTraceRepository(
    private val batchIdByEvent: Map<String, String> = emptyMap(),
) : RecognitionTraceRepository {

    override suspend fun record(trace: RecognitionTrace) = Unit

    override suspend fun getByBatch(batchId: String): RecognitionTrace? = null

    override suspend fun getByEvent(eventId: String): RecognitionTrace? = null

    override suspend fun get(traceId: String): RecognitionTrace? = null

    override suspend fun bindEvent(batchId: String, eventId: String) = Unit

    override suspend fun deleteByEvent(eventId: String) = Unit

    override suspend fun deleteByBatch(batchId: String) = Unit

    override fun filePathOf(trace: RecognitionTrace): String? = null

    override fun observeTraceBatchId(eventId: String): Flow<String?> =
        flowOf(batchIdByEvent[eventId])

    override fun observeTotalBytes(): Flow<Long> = flowOf(0L)
}
