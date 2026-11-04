package com.cocwar.next.data.mapper

import com.cocwar.next.data.local.entity.WarMemberEntity
import com.cocwar.next.domain.model.LinkStatus
import com.cocwar.next.domain.model.Role
import com.cocwar.next.domain.model.WarMember

/**
 * [WarMemberEntity] ↔ [WarMember] 映射（PRD 4.2.3）。
 *
 * - `roleSnapshot` / `linkStatus` 按 wire value 存取（`coLeader`、`pending` 等，PRD 7.2）；
 * - `playerName` 与 `rawName` 原样往返：编号只是本场展示，不参与身份判定（PRD 4.6.2）；
 * - `id = 0` 表示尚未落库，写入后由 Repository 回填。
 */
object WarMemberMapper {

    fun toDomain(entity: WarMemberEntity): WarMember = WarMember(
        id = entity.id,
        eventId = entity.eventId,
        memberId = entity.memberId,
        rawName = entity.rawName,
        playerName = entity.playerName,
        rank = entity.rank,
        roleSnapshot = role(entity.roleSnapshot),
        totalStars = entity.totalStars,
        linkStatus = linkStatus(entity.linkStatus),
    )

    fun toEntity(warMember: WarMember): WarMemberEntity = WarMemberEntity(
        id = warMember.id,
        eventId = warMember.eventId,
        memberId = warMember.memberId,
        rawName = warMember.rawName,
        playerName = warMember.playerName,
        rank = warMember.rank,
        roleSnapshot = warMember.roleSnapshot.wireValue,
        totalStars = warMember.totalStars,
        linkStatus = warMember.linkStatus.wireValue,
    )

    private fun role(value: String): Role = requireNotNull(Role.fromWire(value)) {
        "war_members.role_snapshot 出现非法取值：$value（PRD 4.2.3）"
    }

    private fun linkStatus(value: String): LinkStatus = requireNotNull(LinkStatus.fromWire(value)) {
        "war_members.link_status 出现非法取值：$value（PRD 4.2.3）"
    }
}
