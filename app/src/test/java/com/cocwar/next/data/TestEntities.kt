package com.cocwar.next.data

import com.cocwar.next.data.local.entity.AttackEntity
import com.cocwar.next.data.local.entity.MemberEntity
import com.cocwar.next.data.local.entity.RosterEntryEntity
import com.cocwar.next.data.local.entity.WarEventEntity
import com.cocwar.next.data.local.entity.WarMemberEntity

/**
 * 约束测试用的 Entity 构造器。
 *
 * 这些构造器**故意绕过 Domain 的 init 校验**：数据库约束测试必须能构造出非法值
 * （例如 `destruction = 101`），才能证明「即使绕过领域层，数据库自己也会拒绝写入」。
 * 默认值全部是合法的真实形态，测试只覆盖需要越界的那一列。
 */
internal object TestEntities {

    fun warEvent(
        id: String = "evt-1",
        externalKey: String = id,
        name: String = "0260301",
        type: String = "war",
        round: Int = 0,
        clanTotalStars: Int = 0,
        clanTotalDestruction: String = "0%",
        isSample: Boolean = false,
        createdAt: Long = TestData.MARCH_2026_START,
        importedAt: Long = createdAt,
        sourceBatchId: String? = null,
    ): WarEventEntity = WarEventEntity(
        id = id,
        externalKey = externalKey,
        name = name,
        type = type,
        round = round,
        clanTotalStars = clanTotalStars,
        clanTotalDestruction = clanTotalDestruction,
        isSample = isSample,
        createdAt = createdAt,
        importedAt = importedAt,
        sourceBatchId = sourceBatchId,
    )

    fun member(
        canonicalName: String = "余味",
        key: String = "member-key-$canonicalName",
        createdAt: Long = TestData.MARCH_2026_START,
    ): MemberEntity = MemberEntity(
        id = 0L,
        key = key,
        canonicalName = canonicalName,
        createdAt = createdAt,
    )

    fun warMember(
        eventId: String,
        memberId: Long,
        rank: Int = 1,
        rawName: String = "余味",
        playerName: String = rawName,
        roleSnapshot: String = "member",
        totalStars: Int = 0,
        linkStatus: String = "confirmed",
    ): WarMemberEntity = WarMemberEntity(
        id = 0L,
        eventId = eventId,
        memberId = memberId,
        rawName = rawName,
        playerName = playerName,
        rank = rank,
        roleSnapshot = roleSnapshot,
        totalStars = totalStars,
        linkStatus = linkStatus,
    )

    fun attack(
        warMemberId: Long,
        attackOrder: Int = 1,
        destruction: Int = 100,
        opponentRank: Int? = null,
        rawStars: Int? = null,
    ): AttackEntity = AttackEntity(
        id = 0L,
        warMemberId = warMemberId,
        attackOrder = attackOrder,
        destruction = destruction,
        opponentRank = opponentRank,
        rawStars = rawStars,
    )

    fun rosterEntry(
        memberId: Long,
        role: String = "member",
        joinedAt: Long? = null,
        sortOrder: Int = 1024,
    ): RosterEntryEntity = RosterEntryEntity(
        memberId = memberId,
        role = role,
        joinedAt = joinedAt,
        sortOrder = sortOrder,
    )
}
