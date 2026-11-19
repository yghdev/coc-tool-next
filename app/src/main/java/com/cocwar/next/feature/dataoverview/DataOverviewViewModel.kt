package com.cocwar.next.feature.dataoverview

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cocwar.next.domain.model.StoredDataSummary
import com.cocwar.next.domain.repository.MemberRepository
import com.cocwar.next.domain.repository.RosterRepository
import com.cocwar.next.domain.repository.WarEventRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

/**
 * 数据概览 ViewModel：把库内三个真实计数合并成一个状态流（v3.3 由原首页迁入）。
 *
 * 数据流严格按 PRD 9.3：Room Flow → Repository（domain 接口）→ ViewModel → UI。
 */
@HiltViewModel
class DataOverviewViewModel @Inject constructor(
    warEventRepository: WarEventRepository,
    memberRepository: MemberRepository,
    rosterRepository: RosterRepository,
) : ViewModel() {

    val state: StateFlow<DataOverviewUiState> = combine(
        warEventRepository.observeEventCount(),
        memberRepository.observeMemberCount(),
        rosterRepository.observeRosterCount(),
    ) { warEventCount, memberCount, rosterCount ->
        DataOverviewUiState.Loaded(
            StoredDataSummary(
                warEventCount = warEventCount,
                memberCount = memberCount,
                rosterCount = rosterCount,
            ),
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = DataOverviewUiState.Loading,
    )

    private companion object {
        /** 短暂退后台/旋转屏幕时不重订阅 Room 查询（PRD 9.3）。 */
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
