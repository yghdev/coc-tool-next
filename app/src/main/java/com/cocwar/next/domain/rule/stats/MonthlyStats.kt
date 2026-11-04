package com.cocwar.next.domain.rule.stats

import com.cocwar.next.domain.model.Attack
import com.cocwar.next.domain.model.Role
import com.cocwar.next.domain.model.WarType

/**
 * 统计读模型（PRD 第 6 章；M2：FR-4 统计三视图）。
 *
 * 全部为不可变纯数据，由 [OverviewStatsCalculator] / [MemberStatsCalculator] /
 * [AlertStatsCalculator] 从「当月同类型战报详情 + 成员 + 在册」计算得出。
 * UI 只消费这些模型，不自行算口径。
 */
data class EventStatsSummary(
    val eventId: String,
    val eventName: String,
    val createdAt: Long,
    val memberCount: Int,
    val usedAttackCount: Int,
    val theoreticalSlotCount: Int,
    val threeStarCount: Int,
    val threeStarRate: Double,
    val attackRate: Double,
    val averageDestruction: Double,
    val totalStars: Int,
) {
    init {
        require(eventId.isNotBlank()) { "eventId 不能为空" }
        require(memberCount >= 0 && usedAttackCount >= 0 && theoreticalSlotCount >= 0)
        require(threeStarRate in 0.0..1.0) { "三星率必须在 0..1：$threeStarRate" }
        require(attackRate in 0.0..1.0) { "进攻率必须在 0..1：$attackRate" }
        require(averageDestruction in 0.0..100.0)
        require(totalStars >= 0)
    }
}

/** 总览视图（FR-4.2）：Hero 指标 + 逐场卡片（createdAt 升序，编号 01 = 当月最早）。 */
data class MonthlyOverviewStats(
    val type: WarType,
    val year: Int,
    val month: Int,
    val eventCount: Int,
    val totalStars: Int,
    val usedAttackCount: Int,
    val theoreticalSlotCount: Int,
    val attackRate: Double,
    val threeStarCount: Int,
    val threeStarRate: Double,
    val averageDestruction: Double,
    val events: List<EventStatsSummary>,
) {
    init {
        require(month in 1..12)
        require(eventCount == events.size)
        require(eventCount >= 0 && totalStars >= 0)
        require(attackRate in 0.0..1.0) { "进攻率必须在 0..1：$attackRate" }
        require(threeStarRate in 0.0..1.0) { "三星率必须在 0..1：$threeStarRate" }
        require(averageDestruction in 0.0..100.0)
    }
}

/** 成员在某一场的进攻明细（FR-4.3 点击成员行的弹层数据）。 */
data class MemberEventBreakdown(
    val eventId: String,
    val eventName: String,
    val createdAt: Long,
    val rank: Int,
    val totalStars: Int,
    /** 按 order 升序；含空刀占位（destruction = 0）。 */
    val attacks: List<Attack>,
) {
    init {
        require(eventId.isNotBlank())
        require(eventName.isNotBlank())
        require(rank >= 1)
        require(totalStars >= 0)
        require(attacks.map { it.order }.distinct().size == attacks.size)
    }
}

/**
 * 成员月度统计（FR-4.3 / PRD 6.4）。
 *
 * [inRoster] = 当前花名册是否包含该身份；[hasParticipation] = 当月是否出过场。
 * 在册但零参战的成员会以零值行存在（沉底），已离队成员不进入成员数据视图。
 */
data class MemberMonthlyStats(
    val memberId: Long,
    val displayName: String,
    val role: Role?,
    val inRoster: Boolean,
    val participated: Int,
    val attacked: Int,
    val missedCount: Int,
    val totalStars: Int,
    val avgStars: Double,
    val usedAttackCount: Int,
    val threeStarCount: Int,
    val threeStarRate: Double,
    val averageDestruction: Double,
    val starRate: Double,
    val participationRate: Double,
    val effectiveRate: Double,
    val hasParticipation: Boolean,
    /** 该成员在范围内的逐场明细，按 createdAt 升序。 */
    val eventBreakdown: List<MemberEventBreakdown> = emptyList(),
) {
    init {
        require(memberId > 0L) { "memberId 必须 > 0：$memberId" }
        require(displayName.isNotBlank()) { "displayName 不能为空" }
        require(participated >= 0 && attacked >= 0 && missedCount >= 0)
        require(attacked <= participated) { "出刀场次不能超过参战场次" }
        require(missedCount == participated - attacked) { "空刀场次 = 参战 - 出刀" }
        require(totalStars >= 0)
        require(threeStarRate in 0.0..1.0)
        require(starRate in 0.0..1.0)
        require(participationRate in 0.0..1.0)
        require(effectiveRate in 0.0..1.0)
    }
}

/** 成员数据视图（FR-4.3）：顶部汇总 + 有序成员列表。 */
data class MemberDataView(
    val rosterCount: Int,
    val participatedCount: Int,
    val notParticipatedCount: Int,
    /** 花名册为空时退回「按战绩列出」口径。 */
    val rosterEmpty: Boolean,
    /** 已按 PRD 6.5 排序：出刀场次↓ → 三星率↓ → 场均摧毁率↓；在册零参战沉底；已离队隐藏。 */
    val members: List<MemberMonthlyStats>,
) {
    init {
        require(rosterCount >= 0 && participatedCount >= 0 && notParticipatedCount >= 0)
        require(participatedCount + notParticipatedCount == rosterCount || rosterEmpty) {
            "非空花名册下：已参战 + 未参战 = 在册人数"
        }
    }
}

/** 预警视图（FR-4.4）：范围内「参与但一次都没出刀」的在册成员。 */
data class AlertMemberStats(
    val memberId: Long,
    val displayName: String,
    /** 空刀场次数（= 范围参战场次，因为一次都没出刀）。 */
    val missedCount: Int,
    val participatedCount: Int,
    /** 最近一次参战的 rank；无记录为 null。用于同值排序。 */
    val latestRank: Int?,
) {
    init {
        require(memberId > 0L)
        require(displayName.isNotBlank())
        require(missedCount >= 0 && participatedCount >= 0)
    }
}

/**
 * 统计页一次性数据包（use case 输出）。
 *
 * 空态判定需要三个层级的信息：
 * - [globalEventCount]：全库是否有任何战报；
 * - [monthEventCountAllTypes]：所选月份是否有任何类型的战报；
 * - [overview.eventCount]：所选月份 + 类型是否有战报。
 */
data class MonthlyStatsData(
    val type: WarType,
    val year: Int,
    val month: Int,
    val overview: MonthlyOverviewStats,
    val memberData: MemberDataView,
    val alerts: List<AlertMemberStats>,
    val pendingIdentityCount: Int,
    /** 范围内存在待确认身份的事件 id（按 createdAt 升序）；供统计页横幅「去核对」跳转。 */
    val pendingEventIds: List<String> = emptyList(),
    val globalEventCount: Int,
    val monthEventCountAllTypes: Int,
) {
    init {
        require(month in 1..12)
        require(pendingIdentityCount >= 0)
        require(pendingEventIds.distinct().size == pendingEventIds.size) {
            "pendingEventIds 不能重复"
        }
        require(globalEventCount >= 0)
        require(monthEventCountAllTypes >= 0)
    }
}
