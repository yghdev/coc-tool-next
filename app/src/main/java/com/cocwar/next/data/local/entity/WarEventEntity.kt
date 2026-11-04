package com.cocwar.next.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * 战报表（PRD 4.2.1，表名 `war_events`）。
 *
 * 关键约束：
 * - [externalKey] 是备份契约里的「事件ID」，**非空且唯一**（创建时写入，此后永不修改）。
 *   它是重复导入幂等的根基，因此必须由数据库 UNIQUE 索引兜底（PRD 4.2.1 / 4.2.6）。
 * - [createdAt] 是业务时间（决定归档月份与列表排序），[importedAt] 是录入时刻，仅诊断用，
 *   不参与备份（PRD 7.8）。
 * - 枚举以 wire value 字符串落库（`war` / `league`），不用 `Enum.name`（那是 `WAR`，
 *   与 7.2 冻结契约不一致）。
 *
 * `type` / `round` 的联动、`clan_total_stars >= 0` 等取值域由
 * [com.cocwar.next.core.database.DatabaseConstraints] 的 SQLite 触发器兜底：
 * Room 注解无法声明 CHECK（PRD 4.2.6 / 6.8）。
 */
@Entity(
    tableName = WarEventEntity.TABLE_NAME,
    indices = [
        Index(value = ["external_key"], unique = true),
        // PRD FR-2.1 / 6.10：列表与月份窗口都按 createdAt 过滤排序。
        Index(value = ["created_at"]),
    ],
)
data class WarEventEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: String,
    @ColumnInfo(name = "external_key")
    val externalKey: String,
    @ColumnInfo(name = "name")
    val name: String,
    /** wire value：`war` / `league`。 */
    @ColumnInfo(name = "type")
    val type: String,
    @ColumnInfo(name = "round")
    val round: Int,
    @ColumnInfo(name = "clan_total_stars")
    val clanTotalStars: Int,
    @ColumnInfo(name = "clan_total_destruction")
    val clanTotalDestruction: String,
    @ColumnInfo(name = "is_sample")
    val isSample: Boolean,
    @ColumnInfo(name = "created_at")
    val createdAt: Long,
    @ColumnInfo(name = "imported_at")
    val importedAt: Long,
) {
    companion object {
        const val TABLE_NAME: String = "war_events"
    }
}
