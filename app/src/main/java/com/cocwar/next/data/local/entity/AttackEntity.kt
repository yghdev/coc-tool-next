package com.cocwar.next.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * 进攻表（PRD 4.2.4，表名 `attacks`）。
 *
 * PRD 明确要求进攻必须独立建表（不能序列化进成员行的一个文本列），
 * 否则空刀统计、场均摧毁率、三星计数无法跨进攻聚合，也失去 CHECK 约束能力。
 *
 * - 列名用 `attack_order` 而不是 `order`：`order` 是 SQL 关键字，容易在原生 SQL 里踩坑；
 *   Domain 侧字段仍叫 [com.cocwar.next.domain.model.Attack.order]。
 * - `(war_member_id, attack_order)` 唯一：每人每槽只一条；该唯一索引的最左列同时覆盖
 *   「按参战记录查进攻」与 FK 检查，不再重复建单列索引。
 * - `destruction = 0` 表示空刀占位，不是「未知」（PRD 4.2.4 / 4.5）。
 * - `rawStars` 只用于展示与校验，**不参与任何求和**（PRD 4.7 / 6.12）。
 */
@Entity(
    tableName = AttackEntity.TABLE_NAME,
    foreignKeys = [
        ForeignKey(
            entity = WarMemberEntity::class,
            parentColumns = ["id"],
            childColumns = ["war_member_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["war_member_id", "attack_order"], unique = true),
    ],
)
data class AttackEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "id")
    val id: Long = 0L,
    @ColumnInfo(name = "war_member_id")
    val warMemberId: Long,
    /** 第几次进攻；部落战 1..2、联赛 1。 */
    @ColumnInfo(name = "attack_order")
    val attackOrder: Int,
    @ColumnInfo(name = "destruction")
    val destruction: Int,
    @ColumnInfo(name = "opponent_rank")
    val opponentRank: Int? = null,
    @ColumnInfo(name = "raw_stars")
    val rawStars: Int? = null,
) {
    companion object {
        const val TABLE_NAME: String = "attacks"
    }
}
