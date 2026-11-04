package com.cocwar.next.domain.model

/**
 * 花名册一行：`RosterEntry ⋈ Member`（PRD 4.2.5 / FR-6.1）。
 */
data class RosterMember(
    val member: Member,
    val entry: RosterEntry,
) {
    init {
        require(member.id == entry.memberId) {
            "花名册行的成员身份与在册记录不一致：${member.id} != ${entry.memberId}"
        }
    }
}
