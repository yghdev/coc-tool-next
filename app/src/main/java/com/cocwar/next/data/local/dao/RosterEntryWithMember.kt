package com.cocwar.next.data.local.dao

import androidx.room.Embedded
import androidx.room.Relation
import com.cocwar.next.data.local.entity.MemberEntity
import com.cocwar.next.data.local.entity.RosterEntryEntity

/**
 * 花名册联表读模型：`RosterEntry ⋈ Member`（PRD 4.2.5）。
 *
 * 外键 `roster_entries.member_id → members.id` 为 CASCADE，因此本行只要能读出，
 * [member] 必然存在，不需要可空兜底。
 */
data class RosterEntryWithMember(
    @Embedded
    val entry: RosterEntryEntity,
    @Relation(parentColumn = "member_id", entityColumn = "id")
    val member: MemberEntity,
)
