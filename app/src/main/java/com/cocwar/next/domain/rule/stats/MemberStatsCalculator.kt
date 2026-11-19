package com.cocwar.next.domain.rule.stats

import com.cocwar.next.domain.model.Attack
import com.cocwar.next.domain.model.Member
import com.cocwar.next.domain.model.Role
import com.cocwar.next.domain.model.RosterMember
import com.cocwar.next.domain.model.WarEventDetail
import com.cocwar.next.domain.model.WarMember
import com.cocwar.next.domain.model.WarMemberWithAttacks
import com.cocwar.next.domain.model.WarType

/**
 * 成员数据视图计算（PRD FR-4.3 / 6.4 / 6.5 / 6.8）。
 *
 * 铁律：
 * - 一律按 `memberId` 聚合，**禁止按名字**（同名两名成员各自独立成行，PRD 4.6）；
 * - 在册成员是全集；在册且零参战补零行沉底；已离队（有战绩但无在册记录）整行隐藏；
 * - 花名册为空时退回「按战绩列出」口径：只列当月有战绩的 Member，不补零行、不做离队判定；
 * - 职位以在册记录为准，没有在册记录时才回退到最近一场的 `roleSnapshot`（PRD 4.4）。
 */
object MemberStatsCalculator {

    /** 场次内的单条参战记录（含进攻与所属事件），用于逐场明细。 */
    private data class Appearance(
        val detail: WarEventDetail,
        val warMember: WarMember,
        val attacks: List<Attack>,
    )

    fun calculate(
        type: WarType,
        details: List<WarEventDetail>,
        members: List<Member>,
        roster: List<RosterMember>,
    ): MemberDataView {
        require(details.all { it.event.type == type }) {
            "成员数据计算入参必须全部是 ${type.wireValue} 类型的事件"
        }

        val orderedDetails = details.inEventOrder()
        val appearancesByMember = collectAppearances(orderedDetails)
        val memberById = (members + roster.map { it.member }).associateBy { it.id }
        val rosterById = roster.associateBy { it.member.id }
        val rosterOrder = roster.associate { it.member.id to it.entry.sortOrder }

        // FR-4.3：花名册为空 ⇒ 退回「按战绩列出」，不补零行、不做离队判定。
        if (roster.isEmpty()) {
            val rows = appearancesByMember.keys
                .map { memberId ->
                    buildStats(
                        memberId = memberId,
                        appearances = appearancesByMember.getValue(memberId),
                        totalEventCount = orderedDetails.size,
                        memberById = memberById,
                        rosterById = rosterById,
                    )
                }
                .sortedWith(displayOrder(rosterOrder))
            return MemberDataView(
                rosterCount = 0,
                participatedCount = rows.size,
                notParticipatedCount = 0,
                rosterEmpty = true,
                members = rows,
            )
        }

        // FR-4.3：在册成员为全集；无战绩的在册成员补零值行（沉底）。
        val rows = roster
            .map { rosterMember ->
                buildStats(
                    memberId = rosterMember.member.id,
                    appearances = appearancesByMember[rosterMember.member.id].orEmpty(),
                    totalEventCount = orderedDetails.size,
                    memberById = memberById,
                    rosterById = rosterById,
                )
            }
            .sortedWith(displayOrder(rosterOrder))

        val participatedCount = rows.count { it.hasParticipation }
        return MemberDataView(
            rosterCount = rows.size,
            participatedCount = participatedCount,
            notParticipatedCount = rows.size - participatedCount,
            rosterEmpty = false,
            members = rows,
        )
    }

    /**
     * 单成员的月度统计（成员详情页专用，PRD FR-6.5）。
     *
     * 与 [calculate] 同一套口径，但只计算一个成员：入参 [details] 只需包含该成员
     * 参战的场次（每场的 `members` 只需包含该成员的参战记录），避免为取一行而跑全月管线。
     *
     * 行存在口径与 [calculate] 一致：
     * - 花名册非空：全集是花名册，在册成员必有一行（零参战补零行），离队成员返回 null；
     * - 花名册为空：退回「按战绩列出」，该成员当月无战绩时返回 null。
     *
     * [member] 用于零参战行的 displayName 回退（统计管线里来自 members 表全集）。
     */
    fun calculateForMember(
        memberId: Long,
        type: WarType,
        details: List<WarEventDetail>,
        totalEventCount: Int,
        member: Member?,
        roster: List<RosterMember>,
    ): MemberMonthlyStats? {
        require(details.all { it.event.type == type }) {
            "成员数据计算入参必须全部是 ${type.wireValue} 类型的事件"
        }

        val rosterById = roster.associateBy { it.member.id }
        val inRoster = rosterById.containsKey(memberId)
        val appearances = details.inEventOrder().mapNotNull { detail ->
            detail.members.firstOrNull { it.warMember.memberId == memberId }?.let {
                Appearance(detail, it.warMember, it.attacks)
            }
        }

        if (roster.isNotEmpty() && !inRoster) return null
        if (roster.isEmpty() && appearances.isEmpty()) return null

        return buildStats(
            memberId = memberId,
            appearances = appearances,
            totalEventCount = totalEventCount,
            memberById = member?.let { mapOf(memberId to it) } ?: emptyMap(),
            rosterById = rosterById,
        )
    }

    /** 按事件顺序收集每个成员的出场记录（同一成员一场只有一条参战记录）。 */
    private fun collectAppearances(
        orderedDetails: List<WarEventDetail>,
    ): Map<Long, List<Appearance>> {
        val byMember = LinkedHashMap<Long, MutableList<Appearance>>()
        orderedDetails.forEach { detail ->
            detail.members.forEach { memberWithAttacks ->
                val warMember = memberWithAttacks.warMember
                byMember.getOrPut(warMember.memberId) { mutableListOf() } +=
                    Appearance(detail, warMember, memberWithAttacks.attacks)
            }
        }
        return byMember
    }

    private fun buildStats(
        memberId: Long,
        appearances: List<Appearance>,
        totalEventCount: Int,
        memberById: Map<Long, Member>,
        rosterById: Map<Long, RosterMember>,
    ): MemberMonthlyStats {
        val participated = appearances.size
        val attacked = appearances.count { appearance ->
            appearance.attacks.any { it.destruction > 0 }
        }
        val usedAttacks = appearances.flatMap { it.attacks }.filter { it.destruction > 0 }
        val threeStarCount = usedAttacks.count { it.destruction == 100 }
        val totalStars = appearances.sumOf { it.warMember.totalStars }
        val latestAppearance = appearances.lastOrNull()

        val displayName = rosterById[memberId]?.member?.canonicalName
            ?: memberById[memberId]?.canonicalName
            ?: latestAppearance?.warMember?.playerName
            ?: "成员$memberId"
        // PRD 4.4：职位以在册为准；无在册记录时才回退最近一场快照。
        val role: Role? = rosterById[memberId]?.entry?.role ?: latestAppearance?.warMember?.roleSnapshot

        return MemberMonthlyStats(
            memberId = memberId,
            displayName = displayName,
            role = role,
            inRoster = rosterById.containsKey(memberId),
            participated = participated,
            attacked = attacked,
            missedCount = participated - attacked,
            totalStars = totalStars,
            avgStars = if (participated == 0) 0.0 else totalStars.toDouble() / participated,
            usedAttackCount = usedAttacks.size,
            threeStarCount = threeStarCount,
            threeStarRate = if (usedAttacks.isEmpty()) {
                0.0
            } else {
                threeStarCount.toDouble() / usedAttacks.size
            },
            averageDestruction = if (usedAttacks.isEmpty()) {
                0.0
            } else {
                usedAttacks.sumOf { it.destruction }.toDouble() / usedAttacks.size
            },
            // PRD 6.2 星率：分子是有效贡献星数，不是 Σ rawStars；分母为 0 时取 0。
            starRate = if (usedAttacks.isEmpty()) {
                0.0
            } else {
                (totalStars.toDouble() / (usedAttacks.size * 3)).coerceIn(0.0, 1.0)
            },
            participationRate = if (totalEventCount == 0) {
                0.0
            } else {
                (participated.toDouble() / totalEventCount).coerceIn(0.0, 1.0)
            },
            effectiveRate = if (participated == 0) 0.0 else attacked.toDouble() / participated,
            hasParticipation = participated > 0,
            eventBreakdown = appearances.map { appearance ->
                MemberEventBreakdown(
                    eventId = appearance.detail.event.id,
                    eventName = appearance.detail.event.name,
                    createdAt = appearance.detail.event.createdAt,
                    rank = appearance.warMember.rank,
                    totalStars = appearance.warMember.totalStars,
                    attacks = appearance.attacks.sortedBy { it.order },
                )
            },
        )
    }

    /**
     * PRD 6.5 成员数据排序：出刀场次↓ → 三星率↓ → 场均摧毁率↓；在册零参战沉底。
     * 同分依次按名字、在册 sortOrder、memberId 稳定（memberId 只用于完全并列时的确定性）。
     */
    private fun displayOrder(
        rosterOrder: Map<Long, Int>,
    ): Comparator<MemberMonthlyStats> =
        compareByDescending<MemberMonthlyStats> { it.hasParticipation }
            .thenByDescending { it.attacked }
            .thenByDescending { it.threeStarRate }
            .thenByDescending { it.averageDestruction }
            .thenBy { it.displayName }
            .thenBy { rosterOrder[it.memberId] ?: Int.MAX_VALUE }
            .thenBy { it.memberId }
}
