package com.cocwar.next.feature.stats

import com.cocwar.next.domain.model.Attack
import com.cocwar.next.domain.model.Role
import com.cocwar.next.domain.model.WarType
import com.cocwar.next.domain.rule.stats.AlertMemberStats
import com.cocwar.next.domain.rule.stats.EventStatsSummary
import com.cocwar.next.domain.rule.stats.MemberDataView
import com.cocwar.next.domain.rule.stats.MemberEventBreakdown
import com.cocwar.next.domain.rule.stats.MemberMonthlyStats
import com.cocwar.next.domain.rule.stats.MonthlyOverviewStats
import com.cocwar.next.domain.rule.stats.MonthlyStatsData

/**
 * 统计页 Compose 渲染测试用的手写数据（明确数值，不经过被测 UI）。
 */
internal fun statsOverview(
    type: WarType = WarType.WAR,
    year: Int = 2026,
    month: Int = 11,
    events: List<EventStatsSummary> = emptyList(),
    attackRate: Double = 0.75,
    threeStarRate: Double = 0.5,
    averageDestruction: Double = 78.5,
): MonthlyOverviewStats = MonthlyOverviewStats(
    type = type,
    year = year,
    month = month,
    eventCount = events.size,
    totalStars = events.sumOf { it.totalStars },
    usedAttackCount = events.sumOf { it.usedAttackCount },
    theoreticalSlotCount = events.sumOf { it.theoreticalSlotCount },
    attackRate = attackRate,
    threeStarCount = events.sumOf { it.threeStarCount },
    threeStarRate = threeStarRate,
    averageDestruction = averageDestruction,
    events = events,
)

internal fun statsEventSummary(
    eventId: String,
    eventName: String = "0261101",
    createdAt: Long = utc8Millis(2026, 11, 2),
    totalStars: Int = 87,
    threeStarCount: Int = 24,
    usedAttackCount: Int = 48,
    attackRate: Double = 0.75,
    threeStarRate: Double = 0.5,
): EventStatsSummary = EventStatsSummary(
    eventId = eventId,
    eventName = eventName,
    createdAt = createdAt,
    memberCount = 24,
    usedAttackCount = usedAttackCount,
    theoreticalSlotCount = 48,
    threeStarCount = threeStarCount,
    threeStarRate = threeStarRate,
    attackRate = attackRate,
    averageDestruction = 78.5,
    totalStars = totalStars,
)

internal fun statsMemberMonthly(
    memberId: Long,
    displayName: String,
    inRoster: Boolean = true,
    hasParticipation: Boolean = true,
    participated: Int = 3,
    attacked: Int = 2,
    missedCount: Int = 1,
    totalStars: Int = 9,
    threeStarRate: Double = 0.5,
    eventBreakdown: List<MemberEventBreakdown> = emptyList(),
): MemberMonthlyStats = MemberMonthlyStats(
    memberId = memberId,
    displayName = displayName,
    role = Role.MEMBER,
    inRoster = inRoster,
    participated = participated,
    attacked = attacked,
    missedCount = missedCount,
    totalStars = totalStars,
    avgStars = if (participated == 0) 0.0 else totalStars.toDouble() / participated,
    usedAttackCount = attacked,
    threeStarCount = 1,
    threeStarRate = threeStarRate,
    averageDestruction = 76.0,
    starRate = 0.3,
    participationRate = 0.6,
    effectiveRate = if (participated == 0) 0.0 else attacked.toDouble() / participated,
    hasParticipation = hasParticipation,
    eventBreakdown = eventBreakdown,
)

internal fun statsMemberData(
    rosterCount: Int,
    participatedCount: Int,
    notParticipatedCount: Int,
    members: List<MemberMonthlyStats> = emptyList(),
    rosterEmpty: Boolean = false,
): MemberDataView = MemberDataView(
    rosterCount = rosterCount,
    participatedCount = participatedCount,
    notParticipatedCount = notParticipatedCount,
    rosterEmpty = rosterEmpty,
    members = members,
)

internal fun statsData(
    type: WarType = WarType.WAR,
    year: Int = 2026,
    month: Int = 11,
    overview: MonthlyOverviewStats = statsOverview(),
    memberData: MemberDataView = statsMemberData(0, 0, 0, rosterEmpty = true),
    alerts: List<AlertMemberStats> = emptyList(),
    pendingIdentityCount: Int = 0,
    pendingEventIds: List<String> = emptyList(),
    globalEventCount: Int = 1,
    monthEventCountAllTypes: Int = 1,
): MonthlyStatsData = MonthlyStatsData(
    type = type,
    year = year,
    month = month,
    overview = overview,
    memberData = memberData,
    alerts = alerts,
    pendingIdentityCount = pendingIdentityCount,
    pendingEventIds = pendingEventIds,
    globalEventCount = globalEventCount,
    monthEventCountAllTypes = monthEventCountAllTypes,
)

internal fun statsAlert(memberId: Long, name: String): AlertMemberStats = AlertMemberStats(
    memberId = memberId,
    displayName = name,
    missedCount = 1,
    participatedCount = 1,
    latestRank = memberId.toInt(),
)

internal fun statsBreakdown(
    eventId: String,
    eventName: String = "0261101",
    createdAt: Long = utc8Millis(2026, 11, 2),
    rank: Int = 3,
    totalStars: Int = 3,
    attacks: List<Attack> = listOf(statsAttack(1, 1, 100, 3, 3)),
): MemberEventBreakdown = MemberEventBreakdown(
    eventId = eventId,
    eventName = eventName,
    createdAt = createdAt,
    rank = rank,
    totalStars = totalStars,
    attacks = attacks,
)
