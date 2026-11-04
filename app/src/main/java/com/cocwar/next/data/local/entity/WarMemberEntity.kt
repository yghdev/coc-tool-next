package com.cocwar.next.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * 某场战报的参战记录（PRD 4.2.3，表名 `war_members`）。
 *
 * 关键约束（PRD 4.2.6）：
 * - `event_id` → [WarEventEntity].id，**ON DELETE CASCADE**：删战报连带删参战记录与进攻；
 * - `member_id` → [MemberEntity].id，**ON DELETE RESTRICT**：有历史战报的身份不允许删除，
 *   必须先合并或清空历史（PRD 4.8）；
 * - `(event_id, rank)` / `(event_id, player_name)` / `(event_id, member_id)` 三个唯一索引：
 *   同场排名唯一、同场展示名唯一、同一身份在一场里只出现一次（PRD 4.2.6 / 4.6.3）。
 *
 * [rawName] 是截图/CSV 的原始名字，一字不改；[playerName] 是同场消歧后的展示名。
 * 枚举 `roleSnapshot` / `linkStatus` 以 wire value 落库（`coLeader`、`pending` 等）。
 */
@Entity(
    tableName = WarMemberEntity.TABLE_NAME,
    foreignKeys = [
        ForeignKey(
            entity = WarEventEntity::class,
            parentColumns = ["id"],
            childColumns = ["event_id"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = MemberEntity::class,
            parentColumns = ["id"],
            childColumns = ["member_id"],
            onDelete = ForeignKey.RESTRICT,
        ),
    ],
    indices = [
        Index(value = ["event_id", "rank"], unique = true),
        Index(value = ["event_id", "player_name"], unique = true),
        Index(value = ["event_id", "member_id"], unique = true),
        // 按身份查历史（统计一律按 memberId 聚合，PRD 4.6 / 6.4）。
        Index(value = ["member_id"]),
    ],
)
data class WarMemberEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "id")
    val id: Long = 0L,
    @ColumnInfo(name = "event_id")
    val eventId: String,
    @ColumnInfo(name = "member_id")
    val memberId: Long,
    @ColumnInfo(name = "raw_name")
    val rawName: String,
    @ColumnInfo(name = "player_name")
    val playerName: String,
    /** 游戏显示排名 = 截图行序；≥ 1 且同场唯一（PRD 4.2.3）。 */
    @ColumnInfo(name = "rank")
    val rank: Int,
    /** wire value：`leader` / `coLeader` / `elder` / `member`（PRD 4.2.5）。 */
    @ColumnInfo(name = "role_snapshot")
    val roleSnapshot: String,
    /** 有效贡献星数（游戏显示值），不是逐刀 rawStars 之和（PRD 4.7）。 */
    @ColumnInfo(name = "total_stars")
    val totalStars: Int,
    /** wire value：`confirmed` / `pending`（PRD 4.2.3 / FR-1.10）。 */
    @ColumnInfo(name = "link_status")
    val linkStatus: String,
) {
    companion object {
        const val TABLE_NAME: String = "war_members"
    }
}
