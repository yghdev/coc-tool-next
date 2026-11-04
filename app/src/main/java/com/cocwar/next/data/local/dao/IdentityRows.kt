package com.cocwar.next.data.local.dao

import androidx.room.ColumnInfo

/**
 * 待确认身份联表行（PRD FR-6.10）：`war_members`（pending）JOIN 事件与当前身份。
 *
 * 排序由 SQL 保证：场次 `created_at` 倒序（最近的场在前）、同场 `rank` 升序；
 * [memberId] / [memberName] 可空是防御：理论上 pending 记录必有关联身份，
 * 但历史数据/异常导入不应让「待确认清单」整页崩掉。
 */
data class PendingIdentityRow(
    @ColumnInfo(name = "war_member_id")
    val warMemberId: Long,
    @ColumnInfo(name = "event_id")
    val eventId: String,
    @ColumnInfo(name = "event_name")
    val eventName: String,
    @ColumnInfo(name = "event_created_at")
    val eventCreatedAt: Long,
    @ColumnInfo(name = "member_rank")
    val rank: Int,
    @ColumnInfo(name = "player_name")
    val playerName: String,
    @ColumnInfo(name = "member_id")
    val memberId: Long?,
    @ColumnInfo(name = "member_name")
    val memberName: String?,
)

/**
 * 「成员 → 出现过的战报 id」联表行（PRD FR-6.10 合并建议输入）。
 *
 * 一次查询取出全部 `(member_id, event_id)` DISTINCT 对，由 Repository 按 memberId 分组，
 * 避免 UI/领域层逐成员 N+1。
 */
data class MemberEventRow(
    @ColumnInfo(name = "member_id")
    val memberId: Long,
    @ColumnInfo(name = "event_id")
    val eventId: String,
)
