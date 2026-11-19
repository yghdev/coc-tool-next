package com.cocwar.next.feature.roster

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cocwar.next.domain.di.DefaultDispatcher
import com.cocwar.next.domain.model.Role
import com.cocwar.next.domain.model.WarType
import com.cocwar.next.domain.repository.MemberDetailData
import com.cocwar.next.domain.repository.MemberDetailRepository
import com.cocwar.next.domain.repository.MemberRepository
import com.cocwar.next.domain.repository.RosterCommandRepository
import com.cocwar.next.domain.repository.RosterRepository
import com.cocwar.next.domain.roster.RosterRemovedSnapshot
import com.cocwar.next.domain.rule.scope.MonthWindow
import com.cocwar.next.domain.rule.scope.YearMonth
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * 成员详情页 ViewModel（PRD FR-6.5 / UI-DESIGN-SPEC §7.5）。
 *
 * 数据来源分三条，互不重复计算：
 * - 基本信息与累计场次：MemberDetailRepository.getDetail（一次性读）；
 * - 在册状态 / 职位：RosterRepository.observeRoster（实时——在本页改职位、移出后立刻反映）；
 * - 月度表现与逐场记录：MemberDetailRepository.observeMemberMonth（部落战 + 联赛两条
 *   轻量流，只取该成员参战的场次）；口径全部来自 domain 计算器，本类只做「合并逐场倒序」。
 *
 * memberId 通过 [load] 注入（与 EventDetailViewModel 同一做法），避免 ViewModel 耦合导航类型。
 */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class MemberDetailViewModel @Inject constructor(
    private val memberDetailRepository: MemberDetailRepository,
    memberRepository: MemberRepository,
    rosterRepository: RosterRepository,
    private val rosterCommandRepository: RosterCommandRepository,
    @DefaultDispatcher private val defaultDispatcher: CoroutineDispatcher,
) : ViewModel() {

    /** 业务时间来源；单测替换成固定时钟（默认月份与撤销窗口都依赖它）。 */
    internal var nowMillis: () -> Long = System::currentTimeMillis

    private val memberId = MutableStateFlow<Long?>(null)

    /** 当前浏览的月份；null 表示页面还没加载（[load] 时取当前东八区月份）。 */
    private val month = MutableStateFlow<YearMonth?>(null)

    private val transient = MutableStateFlow(MemberDetailTransient())

    private var pendingUndo: RosterRemovedSnapshot? = null
    private var undoExpiryJob: Job? = null
    private var snackbarExpiryJob: Job? = null

    private val detailFlow: Flow<MemberDetailData?> = memberId.flatMapLatest { id ->
        if (id == null) {
            flowOf(null)
        } else {
            // getDetail 是事务内的阻塞读；flowOf 的上游 lambda 会在收集处立即求值，
            // 所以这里必须显式切到 flow，再把阻塞读搬离主线程。
            flow { emit(runCatching { memberDetailRepository.getDetail(id) }.getOrNull()) }
                .flowOn(defaultDispatcher)
        }
    }

    private val liveRoster = rosterRepository.observeRoster()
        .combine(memberRepository.observeMembers()) { roster, _ -> roster }

    /** 页面骨架：加载中 / 成员不存在 / 已加载（含实时在册状态）。 */
    private sealed interface Base {
        data object Loading : Base

        data object Missing : Base

        data class Ready(
            val detail: MemberDetailData,
            val role: Role?,
            val inRoster: Boolean,
            val joinedAt: RosterJoinedAtDisplay,
        ) : Base
    }

    private val baseFlow: Flow<Base> = combine(memberId, detailFlow, liveRoster) { id, detail, roster ->
        when {
            id == null -> Base.Loading
            detail == null -> Base.Missing
            else -> {
                val entry = roster.firstOrNull { it.member.id == id }?.entry
                Base.Ready(
                    detail = detail,
                    role = entry?.role ?: detail.rosterEntry?.role,
                    inRoster = entry != null,
                    joinedAt = RosterFormat.joinedAtDisplay(
                        joinedAt = entry?.joinedAt ?: detail.rosterEntry?.joinedAt,
                        firstWarCreatedAt = detail.firstWarCreatedAt,
                    ),
                )
            }
        }
    }

    private val monthViewFlow: Flow<MemberMonthView> =
        combine(memberId, month.filterNotNull()) { id, value -> id to value }
            .flatMapLatest { (id, value) ->
                if (id == null) {
                    flowOf(MemberMonthView())
                } else {
                    // 轻量读：仓储层只取该成员参战的场次（不再订阅全月统计管线），
                    // 行存在口径（在册补零行 / 离队无行）由 domain 计算器在仓储层保持一致。
                    combine(
                        memberDetailRepository.observeMemberMonth(id, WarType.WAR, value.year, value.month),
                        memberDetailRepository.observeMemberMonth(id, WarType.LEAGUE, value.year, value.month),
                    ) { war, league ->
                        memberMonthView(
                            war = war?.let {
                                MemberMonthRow(type = WarType.WAR, stats = it.stats, totalEvents = it.totalEventCount)
                            },
                            league = league?.let {
                                MemberMonthRow(type = WarType.LEAGUE, stats = it.stats, totalEvents = it.totalEventCount)
                            },
                        )
                    }
                }
            }

    val state: StateFlow<MemberDetailUiState> = combine(
        baseFlow,
        monthViewFlow,
        month.filterNotNull(),
        transient,
    ) { base, monthView, monthValue, current ->
        when (base) {
            Base.Loading -> MemberDetailUiState.Loading
            Base.Missing -> MemberDetailUiState.Failed
            is Base.Ready -> MemberDetailUiState.Content(
                member = base.detail.member,
                role = base.role,
                inRoster = base.inRoster,
                joinedAt = base.joinedAt,
                totalWarCount = base.detail.warRecordCount,
                pendingCount = base.detail.pendingWarRecordCount,
                month = monthValue,
                monthView = monthView,
                // 能往后翻的前提是「当前显示的月份还在本月之前」。
                canGoNextMonth = currentMonth().isAfter(monthValue),
                rolePicker = current.rolePicker,
                removeConfirm = current.removeConfirm,
                snackbar = current.snackbar,
            )
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(RosterTiming.STOP_TIMEOUT_MILLIS),
        initialValue = MemberDetailUiState.Loading,
    )

    /** 页面注入成员 id（路由参数）；月份只在首次加载时取当前月，翻页后重新进入不重置。 */
    fun load(memberId: Long) {
        if (this.memberId.value == memberId && month.value != null) return
        this.memberId.value = memberId
        if (month.value == null) month.value = currentMonth()
    }

    /** 往前翻月份：历史可以一直往前看。 */
    fun onPreviousMonth() {
        month.update { it?.previousMonth() }
    }

    /** 往后翻月份：不允许越过当前东八区月份（未来没有数据）。 */
    fun onNextMonth() {
        val next = month.value?.nextMonth() ?: return
        if (next.isAfter(currentMonth())) return
        month.value = next
    }

    // ---- 改职位（FR-6.3）：选择即生效，与花名册页同一写路径 -------------

    fun onOpenRolePicker() {
        val content = content() ?: return
        transient.update {
            it.copy(
                rolePicker = RosterRolePickerState(
                    memberId = content.member.id,
                    memberName = content.member.canonicalName,
                    currentRole = content.role ?: Role.MEMBER,
                ),
            )
        }
    }

    fun onDismissRolePicker() {
        transient.update { it.copy(rolePicker = null) }
    }

    fun onSelectRole(role: Role) {
        val picker = transient.value.rolePicker ?: return
        if (picker.isSaving) return
        transient.update { it.copy(rolePicker = picker.copy(isSaving = true)) }
        viewModelScope.launch {
            runCatching {
                rosterCommandRepository.updateRole(picker.memberId, role)
            }.onSuccess {
                transient.update { it.copy(rolePicker = null) }
            }.onFailure {
                transient.update { it.copy(rolePicker = null) }
                showActionFailed()
            }
        }
    }

    // ---- 移出与撤销（FR-6.4）：本页自己持有撤销快照 ----------------------
    // 为什么不在花名册页做：详情页是从列表点进来的独立页面，移出后仍停留在这里
    // （可以马上撤销），返回列表时列表已经刷新，不需要跨页面传快照。

    fun onRequestRemove() {
        val content = content() ?: return
        transient.update {
            it.copy(
                removeConfirm = RosterRemoveConfirmState(
                    memberId = content.member.id,
                    memberName = content.member.canonicalName,
                    role = content.role ?: Role.MEMBER,
                ),
            )
        }
    }

    fun onDismissRemove() {
        transient.update { it.copy(removeConfirm = null) }
    }

    fun onConfirmRemove() {
        val target = transient.value.removeConfirm ?: return
        transient.update { it.copy(removeConfirm = null) }
        viewModelScope.launch {
            runCatching {
                rosterCommandRepository.removeMember(target.memberId)
            }.onSuccess { snapshot ->
                pendingUndo = snapshot
                showSnackbar(RosterSnackbar.Removed(snapshot.memberName))
                scheduleUndoExpiry()
            }.onFailure { showActionFailed() }
        }
    }

    fun onUndoRemove() {
        val snapshot = pendingUndo ?: return
        pendingUndo = null
        undoExpiryJob?.cancel()
        viewModelScope.launch {
            runCatching {
                rosterCommandRepository.restoreMember(snapshot)
            }.onSuccess { result ->
                showSnackbar(
                    if (result.sortOrderAdjusted) {
                        RosterSnackbar.RestoreOrderAdjusted
                    } else {
                        RosterSnackbar.Restored(snapshot.memberName)
                    },
                )
            }.onFailure { showActionFailed() }
        }
    }

    fun dismissSnackbar() {
        snackbarExpiryJob?.cancel()
        transient.update { it.copy(snackbar = null) }
    }

    // ---- 内部工具 --------------------------------------------------------

    private fun content(): MemberDetailUiState.Content? = state.value as? MemberDetailUiState.Content

    private fun currentMonth(): YearMonth = MonthWindow.yearMonthOf(nowMillis())

    private fun showActionFailed() {
        showSnackbar(RosterSnackbar.ActionFailed)
    }

    private fun showSnackbar(snackbar: RosterSnackbar) {
        transient.update { it.copy(snackbar = snackbar) }
        scheduleSnackbarExpiry()
    }

    private fun scheduleSnackbarExpiry() {
        snackbarExpiryJob?.cancel()
        if (transient.value.snackbar is RosterSnackbar.Removed) return
        snackbarExpiryJob = viewModelScope.launch {
            delay(RosterTiming.MESSAGE_WINDOW_MILLIS)
            transient.update { it.copy(snackbar = null) }
        }
    }

    private fun scheduleUndoExpiry() {
        undoExpiryJob?.cancel()
        undoExpiryJob = viewModelScope.launch {
            delay(RosterTiming.UNDO_WINDOW_MILLIS)
            if (pendingUndo != null) {
                pendingUndo = null
                transient.update { it.copy(snackbar = null) }
            }
        }
    }
}
