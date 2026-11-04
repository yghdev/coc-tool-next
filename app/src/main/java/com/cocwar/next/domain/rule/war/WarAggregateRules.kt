package com.cocwar.next.domain.rule.war

import com.cocwar.next.domain.model.Attack
import com.cocwar.next.domain.model.WarEvent
import com.cocwar.next.domain.model.WarMember
import com.cocwar.next.domain.model.WarMemberWithAttacks
import com.cocwar.next.domain.model.WarType
import java.util.Locale

/**
 * 战报聚合规则（PRD 6.1 / 6.9 / FR-1.6）。
 *
 * 这里是纯 Kotlin：不依赖 Android、不依赖数据库，可被 100% 单测。
 */
object WarAggregateRules {

    /** 校验结果；[isError] = true 表示必须拒绝写入，false 表示只告警。 */
    data class Violation(val isError: Boolean, val message: String)

    /**
     * 保存前的聚合校验（PRD FR-1.6）。
     *
     * 错误会让保存整体回滚；告警只提示用户核对（例如识别错星数）。
     */
    fun validate(event: WarEvent, members: List<WarMemberWithAttacks>): List<Violation> {
        val violations = mutableListOf<Violation>()

        val warMembers = members.map { it.warMember }

        warMembers.groupBy { it.rank }.values.firstOrNull { it.size > 1 }?.let {
            violations += Violation(true, "本场排名重复：rank=${it.first().rank}")
        }
        warMembers.groupBy { it.playerName }.values.firstOrNull { it.size > 1 }?.let {
            violations += Violation(true, "本场展示名重复：${it.first().playerName}")
        }
        warMembers.groupBy { it.memberId }.values.firstOrNull { it.size > 1 }?.let {
            violations += Violation(
                true,
                "同一成员身份在一场里出现了 ${it.size} 次；同一个真实成员不可能在一场里出现两次",
            )
        }

        members.forEach { memberWithAttacks ->
            val slots = event.type.attackSlots
            if (memberWithAttacks.attacks.size > slots) {
                violations += Violation(
                    true,
                    "成员「${memberWithAttacks.warMember.playerName}」有 ${memberWithAttacks.attacks.size} 个进攻槽位，" +
                        "超过 ${event.type.wireValue} 的 $slots 个",
                )
            }
            val orderOverflow = memberWithAttacks.attacks.firstOrNull { it.order !in 1..slots }
            if (orderOverflow != null) {
                violations += Violation(
                    true,
                    "成员「${memberWithAttacks.warMember.playerName}」的进攻序号 ${orderOverflow.order} 超出 1..$slots",
                )
            }
        }

        val totalStars = sumValidContributions(warMembers)
        val theoreticalMax = theoreticalMaxStars(warMembers.size)
        if (totalStars > theoreticalMax) {
            violations += Violation(
                false,
                "成员星数合计 $totalStars 超过理论最大星 $theoreticalMax（按参战人数 × 3），请核对识别结果",
            )
        }

        return violations
    }

    /** Σ 有效贡献星数；`-1`（看不清哨兵）按 0 计（PRD 6.9）。 */
    fun sumValidContributions(members: List<WarMember>): Int =
        members.sumOf { maxOf(0, it.totalStars) }

    /** 理论最大星 = 参战人数 × 3（PRD 6.1）。 */
    fun theoreticalMaxStars(memberCount: Int): Int {
        require(memberCount >= 0) { "参战人数不能为负：$memberCount" }
        return memberCount * 3
    }

    /**
     * 全部**已使用进攻**的摧毁率均值（PRD 6.9）。
     * 空刀占位（`destruction == 0`）不参与分母；没有已使用进攻时返回 null。
     */
    fun averageDestruction(attacks: List<Attack>): Double? {
        val used = attacks.filter { it.destruction > 0 }
        if (used.isEmpty()) return null
        return used.sumOf { it.destruction }.toDouble() / used.size
    }

    /**
     * `clanTotalDestruction` 的字符串形态：`"%.1f%%"`；无已使用进攻为 `"0%"`（PRD 6.9）。
     * 用 [Locale.ROOT] 保证不受设备语言影响（中文环境不会出现 `87,5%`）。
     */
    fun formatClanTotalDestruction(attacks: List<Attack>): String {
        val average = averageDestruction(attacks) ?: return "0%"
        return String.format(Locale.ROOT, "%.1f%%", average)
    }

    /** 按 PRD 6.9 重算推导字段；输入事件的其他字段保持不变。 */
    fun recomputeSummary(
        event: WarEvent,
        members: List<WarMemberWithAttacks>,
    ): WarEvent = event.copy(
        clanTotalStars = sumValidContributions(members.map { it.warMember }),
        clanTotalDestruction = formatClanTotalDestruction(members.flatMap { it.attacks }),
    )

    /** 联赛「同一自然月最多 7 场」校验（PRD 4.3.1 / FR-1.6）；超过返回 false。 */
    fun canAppendLeagueRound(existingLeagueEventCountInMonth: Int): Boolean {
        require(existingLeagueEventCountInMonth >= 0) { "已有场次数不能为负" }
        return existingLeagueEventCountInMonth < LEAGUE_ROUNDS_PER_MONTH
    }

    const val LEAGUE_ROUNDS_PER_MONTH: Int = 7

    /** 一场战报的最大进攻槽位总数（部落战 2×人数，联赛 1×人数）。 */
    fun theoreticalAttackSlots(type: WarType, memberCount: Int): Int =
        type.attackSlots * memberCount
}
