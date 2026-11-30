package com.cocwar.next.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * 成员身份表（PRD 4.2.2，表名 `members`）。
 *
 * - [key] 是跨备份/跨设备识别同一个人的稳定 UUID，**全局唯一**且创建后永不修改；
 * - [canonicalName] 是当前显示名，**允许同名**，只做搜索/展示，不再承担身份唯一性；
 * - 职位与入册时间不在本表：那是「在册状态」，见 [RosterEntryEntity]。
 *
 * 名称不是身份：两个「余味」各自持有不同 `id` / `key`，跨场关联一律走 `id` / `key`（PRD 4.6.2）。
 */
@Entity(
    tableName = MemberEntity.TABLE_NAME,
    indices = [
        Index(value = ["key"], unique = true),
        Index(value = ["canonical_name"]),
    ],
)
data class MemberEntity(
    /** 0 表示由 SQLite 自增分配；落库后回填。 */
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "id")
    val id: Long = 0L,
    @ColumnInfo(name = "key")
    val key: String,
    @ColumnInfo(name = "canonical_name")
    val canonicalName: String,
    @ColumnInfo(name = "created_at")
    val createdAt: Long,
) {
    companion object {
        const val TABLE_NAME: String = "members"
    }
}
