package com.cocwar.next.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * 成员身份操作记录（PRD FR-6.6 / 6.7 / 6.10，表名 `member_operations`）。
 *
 * 只记录「改名 / 合并 / 批量纠正」三类身份修正，供「操作历史」只读回查。
 *
 * **故意不建外键**：
 * - 合并会删除 source `Member`，记录必须保留当时的名字快照（[sourceName] / [targetName]）；
 * - 若挂外键，合并时删除 source 会级联删掉记录或触发 RESTRICT，两者都与「历史可回查」冲突。
 *
 * 本表属于**本地操作历史**，不进入备份 ZIP（PRD 7.8 的备份字段清单不含它）。
 * [type] 以 wire value 落库（`rename` / `merge` / `batchCorrect`），由领域枚举约束。
 */
@Entity(
    tableName = MemberOperationEntity.TABLE_NAME,
    indices = [
        // 操作历史列表按时间倒序读取（FR-6.10）。
        Index(value = ["created_at"]),
    ],
)
data class MemberOperationEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "id")
    val id: Long = 0L,
    /** wire value：`rename` / `merge` / `batchCorrect`。 */
    @ColumnInfo(name = "type")
    val type: String,
    /** 操作前的成员身份；合并后被删除，因此只存当时的 id 快照（可空防御）。 */
    @ColumnInfo(name = "source_member_id")
    val sourceMemberId: Long?,
    /** 操作前名字快照（改名=旧名；合并=source 名；批量纠正=`批量纠正`）。 */
    @ColumnInfo(name = "source_name")
    val sourceName: String,
    @ColumnInfo(name = "target_member_id")
    val targetMemberId: Long?,
    /** 操作后名字快照（改名=新名；合并=target 名；批量纠正=目标名）。 */
    @ColumnInfo(name = "target_name")
    val targetName: String,
    /** 影响的参战记录数（改名=该身份全部参战数；合并=迁移条数；批量纠正=实际纠正条数）。 */
    @ColumnInfo(name = "affected_war_records")
    val affectedWarRecords: Int,
    @ColumnInfo(name = "created_at")
    val createdAt: Long,
) {
    companion object {
        const val TABLE_NAME: String = "member_operations"
    }
}
