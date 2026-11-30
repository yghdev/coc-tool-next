package com.cocwar.next.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.cocwar.next.data.local.entity.ScreenshotBatchEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ScreenshotBatchDao {

    @Query("SELECT * FROM screenshot_batches")
    fun observeAll(): Flow<List<ScreenshotBatchEntity>>

    @Query("SELECT * FROM screenshot_batches WHERE batch_id = :batchId LIMIT 1")
    suspend fun get(batchId: String): ScreenshotBatchEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: ScreenshotBatchEntity)

    @Query("UPDATE screenshot_batches SET kind = :kind, source = 'USER' WHERE batch_id = :batchId")
    suspend fun updateKind(batchId: String, kind: String)

    @Query("UPDATE screenshot_batches SET roster_updated_at = :updatedAt WHERE batch_id = :batchId")
    suspend fun markRosterUpdated(batchId: String, updatedAt: Long)

    @Query("DELETE FROM screenshot_batches WHERE batch_id NOT IN (:batchIds)")
    suspend fun deleteMissing(batchIds: List<String>)

    @Query("DELETE FROM screenshot_batches")
    suspend fun deleteAll()
}
