package com.cocwar.next.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * 上传行溯源图索引（PRD FR-7.7，v3.8）。
 *
 * 每次截图识别都会把「实际上传的那些行条带」拼成一张压缩长图存到 `filesDir/traces/`，
 * 本表只存索引与元数据，**不存图片本身**。
 *
 * 设计要点：
 * - [batchId] 唯一：一个截图批次最多一张溯源图，同批次重复识别覆盖写，不堆垃圾；
 * - [eventId] 与批次表冗余：CSV 导入 / 手工新建的场次没有批次，显式列让「战报 → 溯源图」
 *   是一次索引查询，不必 join；
 * - 只存 [fileName] 不存绝对路径：`filesDir` 换机或清数据后失效；
 * - **不建外键**：删除战报时只把 [eventId] 置空、保留证据；若挂外键会级联删掉溯源行。
 *
 * 本表**不进备份 ZIP**（PRD 7.8）：引用本机文件，跨设备无意义。
 */
@Entity(
    tableName = RecognitionTraceEntity.TABLE_NAME,
    indices = [
        // 一个批次最多一张溯源图（PRD 4.2.6）。
        Index(value = ["batch_id"], unique = true),
        // 战报详情页按 event_id 查。
        Index(value = ["event_id"]),
    ],
)
data class RecognitionTraceEntity(
    @PrimaryKey
    @ColumnInfo(name = "trace_id")
    val traceId: String,
    /** 来源截图批次（= 截图分组 id）；无批次识别为 null。 */
    @ColumnInfo(name = "batch_id")
    val batchId: String?,
    /** wire value：`war` / `roster`。 */
    @ColumnInfo(name = "kind")
    val kind: String,
    /** `filesDir/traces/` 下的文件名。 */
    @ColumnInfo(name = "file_name")
    val fileName: String,
    /** 长图里拼了多少行 = 实际上传行数。 */
    @ColumnInfo(name = "row_count")
    val rowCount: Int,
    @ColumnInfo(name = "width")
    val width: Int,
    @ColumnInfo(name = "height")
    val height: Int,
    @ColumnInfo(name = "bytes")
    val bytes: Long,
    @ColumnInfo(name = "created_at")
    val createdAt: Long,
    /** 战报保存后回填；花名册批次恒为 null；删战报时置空。 */
    @ColumnInfo(name = "event_id")
    val eventId: String? = null,
) {
    companion object {
        const val TABLE_NAME: String = "recognition_traces"
    }
}
