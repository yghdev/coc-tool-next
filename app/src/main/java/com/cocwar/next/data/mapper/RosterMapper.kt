package com.cocwar.next.data.mapper

import com.cocwar.next.data.local.dao.RosterEntryWithMember
import com.cocwar.next.data.local.entity.RosterEntryEntity
import com.cocwar.next.domain.model.Role
import com.cocwar.next.domain.model.RosterEntry
import com.cocwar.next.domain.model.RosterMember

/**
 * 花名册映射（PRD 4.2.5）。
 *
 * - [RosterEntryEntity] ↔ [RosterEntry]：职位按 wire value 存取；
 * - [RosterEntryWithMember] → [RosterMember]：花名册页要同时展示身份与在册状态。
 *
 * 在册行由外键 CASCADE 绑定 Member，读出的 [RosterEntryWithMember.member] 必然存在。
 */
object RosterMapper {

    fun toDomain(entry: RosterEntryEntity): RosterEntry = RosterEntry(
        memberId = entry.memberId,
        role = role(entry.role),
        joinedAt = entry.joinedAt,
        sortOrder = entry.sortOrder,
    )

    fun toEntity(entry: RosterEntry): RosterEntryEntity = RosterEntryEntity(
        memberId = entry.memberId,
        role = entry.role.wireValue,
        joinedAt = entry.joinedAt,
        sortOrder = entry.sortOrder,
    )

    fun toDomain(row: RosterEntryWithMember): RosterMember = RosterMember(
        member = MemberMapper.toDomain(row.member),
        entry = toDomain(row.entry),
    )

    private fun role(value: String): Role = requireNotNull(Role.fromWire(value)) {
        "roster_entries.role 出现非法取值：$value（PRD 4.2.5）"
    }
}
