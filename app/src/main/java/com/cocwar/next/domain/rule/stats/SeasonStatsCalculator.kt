package com.cocwar.next.domain.rule.stats

import com.cocwar.next.domain.model.Attack
import com.cocwar.next.domain.model.Member
import com.cocwar.next.domain.model.RosterMember
import com.cocwar.next.domain.model.WarEventDetail
import com.cocwar.next.domain.model.WarMember
import com.cocwar.next.domain.model.WarType

/**
 * 联赛赛季计算（PRD FR-5 / 6.6 / 6.8）。
 *
 * 范围 = 某年某月的全部联赛场次（已录 1~7 场，可能不足 7 场），
 * 归档月份由调用方按 PRD 6.10 的东八区自然月传入，本计算不做任何「赛季窗口/开始日」推算。
 *
 * 口径要点：
 * - 满场率分母是**已录像场次数**（不是固定 7），零分母为 0；
 * - 星数完成 = 赛季实际总星数 ÷ 各场「参战人数 × 3」之和，clamp 0..1；
 * - 成员轮换按 `memberId` 聚合全体出现过的人（含已离队），缺阵 = 已录场次 − 出现场次（负数取 0）。
 */
object SeasonStatsCalculator {

    private data class Appearance(
        val warMember: WarMember,
        val attacks: List<Attack>,
    )

    fun calculate(
        year: Int,
        month: Int,
        details: List<WarEventDetail>,
        members: List<Member>,
        roster: List<RosterMember>,
    ): SeasonStatsData {
        require(month in 1..12) { "月份必须在 1..12：$month" }
        require(details.all { it.event.type == WarType.LEAGUE }) {
            "赛季统计只接受联赛事件；误用部落战会导致满场率/轮换口径错误"
        }

        val orderedDetails = details.inEventOrder()
        val rounds = orderedDetails.sortedBy { it.event.round }
        require(rounds.map { it.event.round }.distinct().size == rounds.size) {
            "同一赛季内第 N 场不能重复：${rounds.map { it.event.round }}"
        }

        val roundStats = rounds.map { detail ->
            val event = detail.event
            val memberCount = detail.members.size
            val maxStars = memberCount * 3
            SeasonRoundStats(
                eventId = event.id,
                eventName = event.name,
                round = event.round,
                createdAt = event.createdAt,
                memberCount = memberCount,
                attackedMemberCount = detail.members.count { memberWithAttacks ->
                    memberWithAttacks.attacks.any { it.destruction > 0 }
                },
                // 与 Hero 同源：FR-5.2 用各场 clanTotalStars 求和；6.9 保证它 = Σ 成员有效贡献。
                totalStars = event.clanTotalStars,
                maxStars = maxStars,
                isFull = event.clanTotalStars >= maxStars,
            )
        }

        val recordedRounds = orderedDetails.size
        val totalStars = orderedDetails.sumOf { it.event.clanTotalStars }
        val maxStarsSum = orderedDetails.sumOf { it.members.size * 3 }
        val fullRoundCount = roundStats.count { it.isFull }

        val hero = SeasonHeroStats(
            recordedRounds = recordedRounds,
            totalStars = totalStars,
            maxStarsSum = maxStarsSum,
            starCompletion = if (maxStarsSum == 0) {
                0.0
            } else {
                (totalStars.toDouble() / maxStarsSum).coerceIn(0.0, 1.0)
            },
            fullRoundCount = fullRoundCount,
            // FR-5.2：分母是已录像场次数，不是固定 7。
            fullRoundRate = if (recordedRounds == 0) 0.0 else fullRoundCount.toDouble() / recordedRounds,
        )

        return SeasonStatsData(
            year = year,
            month = month,
            hero = hero,
            rounds = roundStats,
            members = memberRotation(orderedDetails, recordedRounds, members, roster),
        )
    }

    /** 成员出战轮换（FR-5.4）：全体在赛季里出现过的 Member，含已离队。 */
    private fun memberRotation(
        orderedDetails: List<WarEventDetail>,
        recordedRounds: Int,
        members: List<Member>,
        roster: List<RosterMember>,
    ): List<SeasonMemberStats> {
        val memberById = members.associateBy { it.id }
        val rosterIds = roster.map { it.member.id }.toHashSet()
        val appearancesByMember = LinkedHashMap<Long, MutableList<Appearance>>()

        orderedDetails.forEach { detail ->
            detail.members.forEach { memberWithAttacks ->
                val warMember = memberWithAttacks.warMember
                appearancesByMember
                    .getOrPut(warMember.memberId) { mutableListOf() } +=
                    Appearance(warMember, memberWithAttacks.attacks)
            }
        }

        return appearancesByMember
            .map { (memberId, appearances) ->
                val latest = appearances.last()
                SeasonMemberStats(
                    memberId = memberId,
                    // Member 丢失时回退最近一场的展示名；正常路径用当前推荐显示名。
                    displayName = memberById[memberId]?.canonicalName ?: latest.warMember.playerName,
                    inRoster = rosterIds.contains(memberId),
                    appearedRounds = appearances.size,
                    attackedRounds = appearances.count { appearance ->
                        appearance.attacks.any { it.destruction > 0 }
                    },
                    // PRD 6.6：已录像场次数 − 出现场次，累计且不要求连续；负数取 0。
                    absentRounds = maxOf(0, recordedRounds - appearances.size),
                    totalStars = appearances.sumOf { it.warMember.totalStars },
                    threeStarCount = appearances.sumOf { appearance ->
                        appearance.attacks.count { it.destruction == 100 }
                    },
                )
            }
            .sortedWith(
                compareByDescending<SeasonMemberStats> { it.totalStars }
                    .thenByDescending { it.attackedRounds }
                    .thenBy { it.displayName }
                    .thenBy { it.memberId },
            )
    }
}
