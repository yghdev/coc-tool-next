package com.cocwar.next.domain.rule.stats

import com.cocwar.next.domain.model.WarMemberWithAttacks
import com.cocwar.next.domain.model.WarType

/**
 * 单场统计（PRD 6.3），详情页统计卡片唯一数据源。
 *
 * 口径要点：
 * - 出刀 = 任一进攻 `destruction > 0`（有进攻行 ≠ 出刀）；
 * - 三星次数按 `destruction == 100` 计，与星数无关；
 * - 成员星数合计 = Σ `WarMember.totalStars`（有效贡献），**不是** Σ `rawStars`；
 * - 所有比率分母为 0 时返回 0，绝不返回 NaN（PRD 6.8）。
 */
data class SingleEventStats(
    val memberCount: Int,
    val attackedMemberCount: Int,
    val emptyAttackMemberCount: Int,
    val usedAttackCount: Int,
    val theoreticalSlotCount: Int,
    val threeStarCount: Int,
    val threeStarRate: Double,
    val averageDestruction: Double,
    val participationRate: Double,
    val memberStarsSum: Int,
) {
    init {
        require(memberCount >= 0 && attackedMemberCount >= 0 && emptyAttackMemberCount >= 0)
        require(usedAttackCount >= 0 && theoreticalSlotCount >= 0 && threeStarCount >= 0)
        require(threeStarRate in 0.0..1.0) { "三星率必须在 0..1：$threeStarRate" }
        require(participationRate in 0.0..1.0) { "参与率必须在 0..1：$participationRate" }
        require(averageDestruction in 0.0..100.0) { "场均摧毁率必须在 0..100：$averageDestruction" }
        require(memberStarsSum >= 0) { "成员星数合计不能为负" }
    }
}

/** 单场统计计算（纯函数，PRD 6.3 / 6.8）。 */
object SingleEventStatsCalculator {

    fun calculate(type: WarType, members: List<WarMemberWithAttacks>): SingleEventStats {
        val usedAttacks = members.flatMap { it.attacks }.filter { it.destruction > 0 }
        val attackedMembers = members.count { memberWithAttacks ->
            memberWithAttacks.attacks.any { it.destruction > 0 }
        }
        val memberCount = members.size
        val usedAttackCount = usedAttacks.size
        val threeStarCount = usedAttacks.count { it.destruction == 100 }
        val theoreticalSlots = type.attackSlots * memberCount
        val memberStarsSum = members.sumOf { memberWithAttacks ->
            maxOf(0, memberWithAttacks.warMember.totalStars)
        }

        return SingleEventStats(
            memberCount = memberCount,
            attackedMemberCount = attackedMembers,
            emptyAttackMemberCount = memberCount - attackedMembers,
            usedAttackCount = usedAttackCount,
            theoreticalSlotCount = theoreticalSlots,
            threeStarCount = threeStarCount,
            threeStarRate = if (usedAttackCount == 0) 0.0 else threeStarCount.toDouble() / usedAttackCount,
            averageDestruction = if (usedAttackCount == 0) {
                0.0
            } else {
                usedAttacks.sumOf { it.destruction }.toDouble() / usedAttackCount
            },
            participationRate = if (theoreticalSlots == 0) {
                0.0
            } else {
                (usedAttackCount.toDouble() / theoreticalSlots).coerceIn(0.0, 1.0)
            },
            memberStarsSum = memberStarsSum,
        )
    }
}

/**
 * 空刀人员（成员级）：该场一次都没出刀的成员，按 `rank` 升序（PRD FR-3.5）。
 */
fun emptyAttackMembers(type: WarType, members: List<WarMemberWithAttacks>): List<WarMemberWithAttacks> {
    // 参数 type 保留给未来按类型区分口径；当前「成员级空刀」与类型无关。
    require(type == WarType.WAR || type == WarType.LEAGUE)
    return members
        .filter { memberWithAttacks -> memberWithAttacks.attacks.none { it.destruction > 0 } }
        .sortedBy { it.warMember.rank }
}
