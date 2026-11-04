package com.cocwar.next.data

import com.cocwar.next.domain.model.Attack
import com.cocwar.next.domain.model.LinkStatus
import com.cocwar.next.domain.model.Member
import com.cocwar.next.domain.model.Role
import com.cocwar.next.domain.model.WarEvent
import com.cocwar.next.domain.model.WarMember
import com.cocwar.next.domain.model.WarMemberWithAttacks
import com.cocwar.next.domain.model.WarType
import com.cocwar.next.domain.rule.scope.MonthWindow

/**
 * 测试数据构造器：只用来构造**符合 PRD 语义的真实形态**数据。
 *
 * 时间一律用东八区自然月窗口边界（PRD 6.10），事件名使用 SAABBCC 真实命名（PRD 4.3），
 * 成员名使用真实场景里的同名样例（PRD 4.6.1）。
 */
internal object TestData {

    /** 2026-03 东八区自然月起点（实际 UTC 2026-02-28T16:00Z）。 */
    val MARCH_2026_START: Long = MonthWindow.startInclusiveMillis(2026, 3)

    /** 2026-03 东八区自然月终点（左闭右开，PRD 6.10）。 */
    val MARCH_2026_END: Long = MonthWindow.endExclusiveMillis(2026, 3)

    /** 2026-03 月中，用来构造「同月不同天」的战报。 */
    val MARCH_2026_MID: Long = MARCH_2026_START + 10L * 24 * 60 * 60 * 1000

    /** 2026-04 起点，用于验证月份右边界。 */
    val APRIL_2026_START: Long = MonthWindow.startInclusiveMillis(2026, 4)

    /** 2026-02 起点，用于验证月份左边界。 */
    val FEBRUARY_2026_START: Long = MonthWindow.startInclusiveMillis(2026, 2)

    /**
     * 写路径里尚未落库的进攻需要一个占位 `warMemberId`（Domain 契约要求 > 0，
     * 但真实 id 只有插入参战记录后才知道）。Repository 会用插入后的 id 覆盖它。
     * 取一个远大于自增序列的值，避免与真实 id 撞车而掩盖回填 bug。
     */
    const val PLACEHOLDER_WAR_MEMBER_ID: Long = 999_000L

    fun member(
        canonicalName: String,
        key: String = "member-key-$canonicalName",
        createdAt: Long = MARCH_2026_START,
    ): Member = Member(
        id = Member.NO_ID,
        key = key,
        canonicalName = canonicalName,
        createdAt = createdAt,
    )

    fun warEvent(
        id: String,
        createdAt: Long = MARCH_2026_START,
        type: WarType = WarType.WAR,
        round: Int = if (type == WarType.WAR) 0 else 1,
        name: String = if (type == WarType.WAR) "0260301" else "1260301",
        isSample: Boolean = false,
        importedAt: Long = createdAt,
    ): WarEvent = WarEvent(
        id = id,
        externalKey = id,
        name = name,
        type = type,
        round = round,
        clanTotalStars = 0,
        clanTotalDestruction = "0%",
        isSample = isSample,
        createdAt = createdAt,
        importedAt = importedAt,
    )

    fun warMember(
        eventId: String,
        memberId: Long,
        rank: Int,
        rawName: String = "余味",
        playerName: String = rawName,
        role: Role = Role.MEMBER,
        totalStars: Int = 0,
        linkStatus: LinkStatus = LinkStatus.CONFIRMED,
        id: Long = WarMember.NO_ID,
    ): WarMember = WarMember(
        id = id,
        eventId = eventId,
        memberId = memberId,
        rawName = rawName,
        playerName = playerName,
        rank = rank,
        roleSnapshot = role,
        totalStars = totalStars,
        linkStatus = linkStatus,
    )

    /** 写路径用：`warMemberId` 只是占位，Repository 会覆盖成真实 id。 */
    fun attack(
        order: Int,
        destruction: Int,
        opponentRank: Int? = null,
        rawStars: Int? = null,
        warMemberId: Long = PLACEHOLDER_WAR_MEMBER_ID,
        id: Long = Attack.NO_ID,
    ): Attack = Attack(
        id = id,
        warMemberId = warMemberId,
        order = order,
        destruction = destruction,
        opponentRank = opponentRank,
        rawStars = rawStars,
    )

    fun withAttacks(
        warMember: WarMember,
        vararg attacks: Attack,
    ): WarMemberWithAttacks = WarMemberWithAttacks(warMember = warMember, attacks = attacks.toList())
}
