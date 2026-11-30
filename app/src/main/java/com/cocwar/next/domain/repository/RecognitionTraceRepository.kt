package com.cocwar.next.domain.repository

import com.cocwar.next.domain.model.RecognitionTrace
import kotlinx.coroutines.flow.Flow

/**
 * 上传行溯源图（PRD FR-7.7）。
 *
 * 索引行与图片文件的生命周期必须一起管理：**删除一律走本接口**，
 * 否则会出现「表里有行、盘上没图」或反过来的孤儿。
 */
interface RecognitionTraceRepository {

    /** 记录一次识别产物；同批次已有则覆盖（唯一索引 + REPLACE）。 */
    suspend fun record(trace: RecognitionTrace)

    suspend fun getByBatch(batchId: String): RecognitionTrace?

    suspend fun getByEvent(eventId: String): RecognitionTrace?

    suspend fun get(traceId: String): RecognitionTrace?

    /** 战报保存成功后回填归属。 */
    suspend fun bindEvent(batchId: String, eventId: String)

    /** 删除战报时连索引行与文件一起删（PRD FR-7.7 v3.9）；由战报仓库在删除事务里调用 DAO。 */
    suspend fun deleteByEvent(eventId: String)

    /** 删除截图批次：索引行与文件一起删。 */
    suspend fun deleteByBatch(batchId: String)

    /** 图片文件的绝对路径；文件已被清理时返回 null（界面据此显示空态）。 */
    fun filePathOf(trace: RecognitionTrace): String?

    /**
     * 该场战报的溯源图批次 id；null = 没有溯源图。
     *
     * 详情页据此决定是否显示「查看上传行」入口——CSV 导入的场次天然没有，入口自动隐藏。
     */
    fun observeTraceBatchId(eventId: String): Flow<String?>

    /** 溯源图总占用（供数据概览）。 */
    fun observeTotalBytes(): Flow<Long>
}
