package com.cocwar.next.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/** 截图批次索引（PRD FR-11.5 扩展）：只存批次元数据，不存图片本身。 */
@Entity(tableName = "screenshot_batches")
data class ScreenshotBatchEntity(
    @PrimaryKey
    @ColumnInfo(name = "batch_id")
    val batchId: String,
    @ColumnInfo(name = "kind")
    val kind: String,
    @ColumnInfo(name = "source")
    val source: String,
    @ColumnInfo(name = "confidence")
    val confidence: Float?,
    @ColumnInfo(name = "captured_at")
    val capturedAt: Long,
    @ColumnInfo(name = "roster_updated_at")
    val rosterUpdatedAt: Long?,
)
