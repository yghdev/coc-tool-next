package com.cocwar.next.domain.usecase.stats

import com.cocwar.next.domain.model.WarType
import com.cocwar.next.domain.rule.stats.SeasonStatsCalculator
import com.cocwar.next.domain.rule.stats.SeasonStatsData
import com.cocwar.next.domain.repository.MemberRepository
import com.cocwar.next.domain.repository.RosterRepository
import com.cocwar.next.domain.repository.WarEventRepository
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

/**
 * 联赛赛季数据编排（PRD FR-5 / 6.6）。
 *
 * 范围 = 所选月份的联赛场次；归档月份由调用方传入（东八区自然月，PRD 6.10），
 * 不推算赛季窗口、不按开始日重算。口径全部在 [SeasonStatsCalculator] 中。
 */
class ObserveSeasonStatsUseCase @Inject constructor(
    private val warEventRepository: WarEventRepository,
    private val memberRepository: MemberRepository,
    private val rosterRepository: RosterRepository,
) {

    operator fun invoke(year: Int, month: Int): Flow<SeasonStatsData> {
        require(month in 1..12) { "月份必须在 1..12：$month" }
        return combine(
            warEventRepository.observeEventDetailsByTypeAndMonth(WarType.LEAGUE, year, month),
            memberRepository.observeMembers(),
            rosterRepository.observeRoster(),
        ) { details, members, roster ->
            SeasonStatsCalculator.calculate(year, month, details, members, roster)
        }
    }
}
