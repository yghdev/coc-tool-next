package com.cocwar.next.domain.rule.stats

import com.cocwar.next.domain.model.Attack
import com.cocwar.next.domain.model.LinkStatus
import com.cocwar.next.domain.model.Member
import com.cocwar.next.domain.model.Role
import com.cocwar.next.domain.model.RosterEntry
import com.cocwar.next.domain.model.RosterMember
import com.cocwar.next.domain.model.WarEvent
import com.cocwar.next.domain.model.WarEventDetail
import com.cocwar.next.domain.model.WarMember
import com.cocwar.next.domain.model.WarMemberWithAttacks
import com.cocwar.next.domain.model.WarType

/**
 * 统计单测的造数工具（只造数据，不含任何口径公式）。
 *
 * 期望值一律在测试里手算；这里只负责用最少的样板构造合法的领域对象。
 * PRD 11.3 的 20 场 fixture 见 [com.cocwar.next.domain.rule.stats.fixtures.StatsFixture20]。
 */
internal const val STATS_TEST_TIME: Long = 1_700_000_000_000L

internal data class AttackSpec(
    val order: Int,
    val destruction: Int,
    val opponentRank: Int? = null,
    val rawStars: Int? = null,
)

internal data class ParticipantSpec(
    val memberId: Long,
    val rank: Int,
    val totalStars: Int,
    val attacks: List<AttackSpec> = emptyList(),
    val playerName: String = "成员$memberId",
    val rawName: String = playerName,
    val role: Role = Role.MEMBER,
    val linkStatus: LinkStatus = LinkStatus.CONFIRMED,
)

internal fun statsEvent(
    id: String,
    name: String = "事件-$id",
    type: WarType = WarType.WAR,
    round: Int = 0,
    clanTotalStars: Int = 0,
    createdAt: Long = STATS_TEST_TIME,
): WarEvent = WarEvent(
    id = id,
    externalKey = "external-$id",
    name = name,
    type = type,
    round = round,
    clanTotalStars = clanTotalStars,
    clanTotalDestruction = "0%",
    isSample = false,
    createdAt = createdAt,
    importedAt = createdAt,
)

/**
 * 构造一场事件详情；[clanTotalStars] 默认等于成员有效贡献之和（与 PRD 6.9 一致）。
 * 需要故意制造不一致（如验证 clamp）时可显式覆盖。
 */
internal fun statsDetail(
    id: String,
    participants: List<ParticipantSpec>,
    type: WarType = WarType.WAR,
    round: Int = 0,
    createdAt: Long = STATS_TEST_TIME,
    eventName: String = "事件-$id",
    clanTotalStars: Int = participants.sumOf { it.totalStars },
): WarEventDetail {
    val event = statsEvent(
        id = id,
        name = eventName,
        type = type,
        round = round,
        clanTotalStars = clanTotalStars,
        createdAt = createdAt,
    )
    val membersWithAttacks = participants.map { participant ->
        val warMember = WarMember(
            id = participant.rank.toLong(),
            eventId = event.id,
            memberId = participant.memberId,
            rawName = participant.rawName,
            playerName = participant.playerName,
            rank = participant.rank,
            roleSnapshot = participant.role,
            totalStars = participant.totalStars,
            linkStatus = participant.linkStatus,
        )
        WarMemberWithAttacks(
            warMember = warMember,
            attacks = participant.attacks.map { attack ->
                Attack(
                    warMemberId = warMember.id,
                    order = attack.order,
                    destruction = attack.destruction,
                    opponentRank = attack.opponentRank,
                    rawStars = attack.rawStars,
                )
            },
        )
    }
    return WarEventDetail(event, membersWithAttacks)
}

internal fun statsMember(memberId: Long, name: String = "成员$memberId"): Member =
    Member(
        id = memberId,
        key = "key-$memberId",
        canonicalName = name,
        createdAt = STATS_TEST_TIME,
    )

internal fun statsRosterMember(
    memberId: Long,
    role: Role = Role.MEMBER,
    sortOrder: Int = (memberId * 1024L).toInt(),
    name: String = "成员$memberId",
): RosterMember = RosterMember(
    member = statsMember(memberId, name),
    entry = RosterEntry(memberId = memberId, role = role, joinedAt = null, sortOrder = sortOrder),
)
