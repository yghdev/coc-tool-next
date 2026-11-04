package com.cocwar.next.domain.rule.stats

import com.cocwar.next.domain.model.Member
import com.cocwar.next.domain.model.RosterMember
import com.cocwar.next.domain.model.WarEventDetail

/**
 * 预警视图计算（PRD FR-4.4 / 6.5）。
 *
 * 列出范围内「参与但一次都没出刀」的**在册**成员：
 * - 已离队成员整行不出现（与成员数据同口径）；
 * - 花名册为空时不做判定，直接返回空列表（FR-4.4）；
 * - 排序：空刀场次数↓，同值按最近一场 `rank` 升序（无 rank 的排最后），再按名字升序（PRD 6.5）。
 */
object AlertStatsCalculator {

    private data class Aggregate(
        var participated: Int = 0,
        var attacked: Boolean = false,
        var latestRank: Int? = null,
    )

    fun calculate(
        details: List<WarEventDetail>,
        members: List<Member>,
        roster: List<RosterMember>,
    ): List<AlertMemberStats> {
        // FR-4.4：花名册为空时不作空刀判定。
        if (roster.isEmpty()) return emptyList()

        val rosterById = roster.associateBy { it.member.id }
        val memberById = members.associateBy { it.id }
        val aggregates = LinkedHashMap<Long, Aggregate>()

        details.inEventOrder().forEach { detail ->
            detail.members.forEach { memberWithAttacks ->
                val memberId = memberWithAttacks.warMember.memberId
                if (!rosterById.containsKey(memberId)) return@forEach
                val aggregate = aggregates.getOrPut(memberId) { Aggregate() }
                aggregate.participated++
                if (memberWithAttacks.attacks.any { it.destruction > 0 }) {
                    aggregate.attacked = true
                }
                // 事件已按 createdAt 升序，后写覆盖前写 = 最近一场的 rank。
                aggregate.latestRank = memberWithAttacks.warMember.rank
            }
        }

        return aggregates
            .filterValues { it.participated > 0 && !it.attacked }
            .map { (memberId, aggregate) ->
                AlertMemberStats(
                    memberId = memberId,
                    displayName = memberById[memberId]?.canonicalName
                        ?: rosterById.getValue(memberId).member.canonicalName,
                    // 一次都没出刀时，空刀场次 = 范围参战场次（PRD 6.4）。
                    missedCount = aggregate.participated,
                    participatedCount = aggregate.participated,
                    latestRank = aggregate.latestRank,
                )
            }
            .sortedWith(
                compareByDescending<AlertMemberStats> { it.missedCount }
                    .thenBy { it.latestRank ?: Int.MAX_VALUE }
                    .thenBy { it.displayName }
                    .thenBy { it.memberId },
            )
    }
}
