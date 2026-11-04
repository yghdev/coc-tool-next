package com.cocwar.next.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * 在册条目表（PRD 4.2.5，表名 `roster_entries`）。
 *
 * 「在册」= Member 有本行；离队 = 删除本行，Member 与历史战报保留（PRD 4.8）。
 * `member_id` 同时是主键与外键：一个身份最多一条在册记录；
 * 删除 Member 时本行随之 CASCADE 删除（PRD 4.2.5）。
 *
 * [sortOrder] 全局唯一、同级职位内展示顺序，用间隔 1024 分配（PRD 4.2.6 / FR-6.2）。
 * [role] 是统计与展示的权威职位来源，必须覆盖参战时的职位快照（PRD 4.4 铁律）。
 */
@Entity(
    tableName = RosterEntryEntity.TABLE_NAME,
    foreignKeys = [
        ForeignKey(
            entity = MemberEntity::class,
            parentColumns = ["id"],
            childColumns = ["member_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["sort_order"], unique = true),
        // PRD 6.5 花名册排序：职位等级 → sortOrder；职位等值查询走该索引。
        Index(value = ["role", "sort_order"]),
    ],
)
data class RosterEntryEntity(
    @PrimaryKey
    @ColumnInfo(name = "member_id")
    val memberId: Long,
    /** wire value：`leader` / `coLeader` / `elder` / `member`。 */
    @ColumnInfo(name = "role")
    val role: String,
    /** 入册时间（epoch millis）；null = 未知，不猜（PRD 4.2.5）。 */
    @ColumnInfo(name = "joined_at")
    val joinedAt: Long? = null,
    @ColumnInfo(name = "sort_order")
    val sortOrder: Int,
) {
    companion object {
        const val TABLE_NAME: String = "roster_entries"
    }
}
