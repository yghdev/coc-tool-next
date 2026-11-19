package com.cocwar.next.domain.usecase.stats

import com.cocwar.next.domain.di.DefaultDispatcher
import com.cocwar.next.domain.model.WarType
import com.cocwar.next.domain.rule.stats.AlertStatsCalculator
import com.cocwar.next.domain.rule.stats.MemberStatsCalculator
import com.cocwar.next.domain.rule.stats.MonthlyStatsData
import com.cocwar.next.domain.rule.stats.OverviewStatsCalculator
import com.cocwar.next.domain.rule.stats.PendingIdentityCounter
import com.cocwar.next.domain.repository.MemberRepository
import com.cocwar.next.domain.repository.RosterRepository
import com.cocwar.next.domain.repository.WarEventRepository
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn

/**
 * 统计页数据编排（PRD FR-4 / 6.10）。
 *
 * 只做「取流 + 调计算器 + 组装数据包」，不含任何口径实现：
 * 每个视图的口径在各自的 Calculator 中，use case 不复制业务规则。
 *
 * 空态判定所需的三层信息（FR-4.5）：
 * - [MonthlyStatsData.globalEventCount]：全库是否有任何战报；
 * - [MonthlyStatsData.monthEventCountAllTypes]：所选月份是否有任何类型的战报；
 * - [MonthlyStatsData.overview] 的 eventCount：所选月份 + 类型是否有战报。
 */
class ObserveMonthlyStatsUseCase @Inject constructor(
    private val warEventRepository: WarEventRepository,
    private val memberRepository: MemberRepository,
    private val rosterRepository: RosterRepository,
    @DefaultDispatcher private val defaultDispatcher: CoroutineDispatcher,
) {

    /** 统计页数据流；月份固定按东八区自然月由 Repository 过滤（PRD 6.10），此处不回落。 */
    operator fun invoke(type: WarType, year: Int, month: Int): Flow<MonthlyStatsData> {
        require(month in 1..12) { "月份必须在 1..12：$month" }
        return combine(
            warEventRepository.observeEventDetailsByTypeAndMonth(type, year, month),
            memberRepository.observeMembers(),
            rosterRepository.observeRoster(),
            warEventRepository.observeEventCount(),
            warEventRepository.observeEventsInMonth(year, month),
        ) { details, members, roster, globalEventCount, monthEvents ->
            // 空月份没有事件可推导年月，因此总览走带年月的重载（FR-4.1/FR-4.5 选中月份不被改写）。
            val overview = OverviewStatsCalculator.calculate(type, details, year, month)
            MonthlyStatsData(
                type = type,
                year = year,
                month = month,
                overview = overview,
                memberData = MemberStatsCalculator.calculate(type, details, members, roster),
                alerts = AlertStatsCalculator.calculate(details, members, roster),
                pendingIdentityCount = PendingIdentityCounter.count(details),
                pendingEventIds = PendingIdentityCounter.eventIds(details),
                globalEventCount = globalEventCount,
                monthEventCountAllTypes = monthEvents.size,
            )
        }.flowOn(defaultDispatcher)
    }
}
