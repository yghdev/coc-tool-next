package com.cocwar.next.domain.rule.stats

import com.cocwar.next.domain.model.WarEventDetail
import com.cocwar.next.domain.model.WarType
import com.cocwar.next.domain.rule.scope.MonthWindow

/**
 * 总览视图计算（PRD FR-4.2 / 6.3 / 6.5 / 6.8 / 6.9）。
 *
 * - 每场统计直接复用 [SingleEventStatsCalculator]（PRD 6.3 的唯一单场口径），不复制业务规则；
 * - 聚合只做「分子/分母相加」，因此总览与逐场卡片不会出现两个不同的值；
 * - 所有比率在分母为 0 时返回 `0`，绝不返回 `NaN`；进攻率 clamp 到 0..1（PRD 6.8）。
 */
object OverviewStatsCalculator {

    /**
     * 总览事件按 `createdAt` 升序排列（PRD 6.5），年份/月份从最早一场的 `createdAt`
     * 的东八区自然月推导（PRD 6.10）。
     *
     * ⚠️ 空月份没有事件可推导年月，必须使用 [calculate] 的年月重载；
     * 统计页 use case 对空月份也走带年月的重载，保证选中月份标签不被改写（FR-4.1/FR-4.5）。
     */
    fun calculate(type: WarType, details: List<WarEventDetail>): MonthlyOverviewStats {
        require(details.isNotEmpty()) {
            "空月份无法从事件推导年月，请使用 calculate(type, details, year, month)"
        }
        val earliest = details.inEventOrder().first().event
        val yearMonth = MonthWindow.yearMonthOf(earliest.createdAt)
        return calculate(type, details, yearMonth.year, yearMonth.month)
    }

    /** 带明确年月的总览计算：空月份也能产出 `eventCount = 0` 的合法总览。 */
    fun calculate(
        type: WarType,
        details: List<WarEventDetail>,
        year: Int,
        month: Int,
    ): MonthlyOverviewStats {
        require(month in 1..12) { "月份必须在 1..12：$month" }
        require(details.all { it.event.type == type }) {
            "总览计算入参必须全部是 ${type.wireValue} 类型的事件"
        }

        val events = details.inEventOrder().map { detail ->
            val single = SingleEventStatsCalculator.calculate(type, detail.members)
            EventStatsSummary(
                eventId = detail.event.id,
                eventName = detail.event.name,
                createdAt = detail.event.createdAt,
                memberCount = single.memberCount,
                usedAttackCount = single.usedAttackCount,
                theoreticalSlotCount = single.theoreticalSlotCount,
                threeStarCount = single.threeStarCount,
                threeStarRate = single.threeStarRate,
                // FR-4.2 卡片上的「进攻率」= 单场参与率（PRD 6.3：使用进攻 ÷ 理论槽位）。
                attackRate = single.participationRate,
                averageDestruction = single.averageDestruction,
                // 成员星数合计 = Σ WarMember.totalStars（有效贡献，PRD 6.3 / 4.7）。
                totalStars = single.memberStarsSum,
            )
        }

        val usedAttackCount = events.sumOf { it.usedAttackCount }
        val theoreticalSlotCount = events.sumOf { it.theoreticalSlotCount }
        val threeStarCount = events.sumOf { it.threeStarCount }
        // 用「每场合计 = 均值 × 使用次数」回算总摧毁率分子，避免再扫一遍进攻。
        val destructionSum = events.sumOf { it.averageDestruction * it.usedAttackCount }

        return MonthlyOverviewStats(
            type = type,
            year = year,
            month = month,
            eventCount = events.size,
            totalStars = events.sumOf { it.totalStars },
            usedAttackCount = usedAttackCount,
            theoreticalSlotCount = theoreticalSlotCount,
            attackRate = if (theoreticalSlotCount == 0) {
                0.0
            } else {
                (usedAttackCount.toDouble() / theoreticalSlotCount).coerceIn(0.0, 1.0)
            },
            threeStarCount = threeStarCount,
            threeStarRate = if (usedAttackCount == 0) {
                0.0
            } else {
                threeStarCount.toDouble() / usedAttackCount
            },
            averageDestruction = if (usedAttackCount == 0) {
                0.0
            } else {
                destructionSum / usedAttackCount
            },
            events = events,
        )
    }
}
