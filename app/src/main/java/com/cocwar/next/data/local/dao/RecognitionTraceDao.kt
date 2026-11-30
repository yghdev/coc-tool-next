package com.cocwar.next.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.cocwar.next.data.local.entity.RecognitionTraceEntity
import kotlinx.coroutines.flow.Flow

/**
 * 上传行溯源图索引（PRD FR-7.7）。
 *
 * 图片文件不在这里管：本 DAO 只负责索引行，文件删除由 Repository 在同一方法里完成，
 * 保证不产生「表里有行、盘上没图」的孤儿。
 */
@Dao
interface RecognitionTraceDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: RecognitionTraceEntity)

    @Query("SELECT * FROM recognition_traces WHERE batch_id = :batchId LIMIT 1")
    suspend fun getByBatch(batchId: String): RecognitionTraceEntity?

    @Query("SELECT * FROM recognition_traces WHERE event_id = :eventId LIMIT 1")
    suspend fun getByEvent(eventId: String): RecognitionTraceEntity?

    @Query("SELECT COUNT(*) FROM recognition_traces WHERE event_id = :eventId")
    suspend fun countByEvent(eventId: String): Int

    @Query("SELECT * FROM recognition_traces WHERE trace_id = :traceId LIMIT 1")
    suspend fun get(traceId: String): RecognitionTraceEntity?

    /** 战报保存成功后回填归属；同一批次重复保存时覆盖到最新的那场。 */
    @Query("UPDATE recognition_traces SET event_id = :eventId WHERE batch_id = :batchId")
    suspend fun bindEvent(batchId: String, eventId: String)

    /**
     * 删除战报时取该场的溯源行（v3.9）：先读出文件名，删完行之后由 Repository 删文件。
     */
    @Query("SELECT * FROM recognition_traces WHERE event_id = :eventId")
    suspend fun rowsOfEvent(eventId: String): List<RecognitionTraceEntity>

    /** 删除战报时连索引行一起删（v3.9）；文件由 Repository 在事务外删。 */
    @Query("DELETE FROM recognition_traces WHERE event_id = :eventId")
    suspend fun deleteByEvent(eventId: String)

    /** 删除截图批次时连索引行一起删；文件由 Repository 删除。 */
    @Query("SELECT * FROM recognition_traces WHERE batch_id = :batchId")
    suspend fun rowsOfBatch(batchId: String): List<RecognitionTraceEntity>

    @Query("DELETE FROM recognition_traces WHERE batch_id = :batchId")
    suspend fun deleteByBatch(batchId: String)

    @Query("DELETE FROM recognition_traces WHERE trace_id = :traceId")
    suspend fun deleteById(traceId: String)

    /** 战报详情页用：该场有没有溯源图；有则返回它的批次 id（PRD FR-7.7）。 */
    @Query("SELECT batch_id FROM recognition_traces WHERE event_id = :eventId LIMIT 1")
    fun observeBatchIdOfEvent(eventId: String): Flow<String?>

    @Query("SELECT COALESCE(SUM(bytes), 0) FROM recognition_traces")
    fun observeTotalBytes(): Flow<Long>

    @Query("SELECT * FROM recognition_traces")
    suspend fun all(): List<RecognitionTraceEntity>
}
