package com.cocwar.next.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cocwar.next.core.platform.GameLauncher
import com.cocwar.next.domain.model.StoredDataSummary
import com.cocwar.next.domain.repository.MemberRepository
import com.cocwar.next.domain.repository.RosterRepository
import com.cocwar.next.domain.repository.WarEventRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

/**
 * 首页 ViewModel：把库内三个真实计数合并成一个状态流。
 *
 * 数据流严格按 PRD 9.3：`Room Flow → Repository（domain 接口）→ ViewModel → UI`；
 * ViewModel 不碰 DAO、不造任何假数据。
 */
@HiltViewModel
class HomeViewModel @Inject constructor(
    warEventRepository: WarEventRepository,
    memberRepository: MemberRepository,
    rosterRepository: RosterRepository,
    private val gameLauncher: GameLauncher,
) : ViewModel() {

    /** 本机是否装了《部落冲突》；没装就不显示「启动游戏」，避免点了必然失败（FR-11.3）。 */
    val gameInstalled: StateFlow<Boolean> = MutableStateFlow(gameLauncher.isInstalled())

    /** @return false = 未安装或启动失败，由界面提示。 */
    fun launchGame(): Boolean = gameLauncher.launch()

    val state: StateFlow<HomeUiState> = combine(
        warEventRepository.observeEventCount(),
        memberRepository.observeMemberCount(),
        rosterRepository.observeRosterCount(),
    ) { warEventCount, memberCount, rosterCount ->
        HomeUiState.Loaded(
            StoredDataSummary(
                warEventCount = warEventCount,
                memberCount = memberCount,
                rosterCount = rosterCount,
            ),
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = HomeUiState.Loading,
    )

    private companion object {
        /** 短暂退后台/旋转屏幕时不重订阅 Room 查询（PRD 9.3）。 */
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
