package com.cocwar.next.feature.roster

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cocwar.next.domain.backup.BackupRepository
import com.cocwar.next.domain.model.Member
import com.cocwar.next.domain.model.Role
import com.cocwar.next.domain.model.RosterMember
import com.cocwar.next.domain.repository.MemberDetailRepository
import com.cocwar.next.domain.repository.MemberRepository
import com.cocwar.next.domain.repository.RosterCommandRepository
import com.cocwar.next.domain.repository.RosterLimitExceededException
import com.cocwar.next.domain.repository.RosterRepository
import com.cocwar.next.domain.roster.RosterAddOutcome
import com.cocwar.next.domain.roster.RosterAddPlanner
import com.cocwar.next.domain.roster.RosterAddPlan
import com.cocwar.next.domain.roster.RosterOrdering
import com.cocwar.next.domain.roster.RosterRemovedSnapshot
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * 花名册 ViewModel（PRD FR-6.1 ~ FR-6.5 / 6.8 / 6.9）。
 *
 * 读路径把 Roster/Member 两条 Flow 合成「排序 + 筛选」列表；写路径全部走
 * `RosterCommandRepository`/`MemberDetailRepository`；加人与批量差异只调用 domain 纯函数。
 */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class RosterViewModel @Inject constructor(
    private val rosterRepository: RosterRepository,
    private val memberRepository: MemberRepository,
    private val rosterCommandRepository: RosterCommandRepository,
    private val memberDetailRepository: MemberDetailRepository,
    private val backupRepository: BackupRepository,
) : ViewModel() {

    private var nowMillis: () -> Long = System::currentTimeMillis

    /** 测试专用构造：固定时钟，日期/排序断言可复现。Hilt 走主构造。 */
    internal constructor(
        rosterRepository: RosterRepository,
        memberRepository: MemberRepository,
        rosterCommandRepository: RosterCommandRepository,
        memberDetailRepository: MemberDetailRepository,
        backupRepository: BackupRepository,
        nowMillis: () -> Long,
    ) : this(
        rosterRepository,
        memberRepository,
        rosterCommandRepository,
        memberDetailRepository,
        backupRepository,
    ) {
        this.nowMillis = nowMillis
    }

    private val transient = MutableStateFlow(RosterTransient())
    private val filterQuery = MutableStateFlow("")
    private val refreshToken = MutableStateFlow(0)

    private var pendingUndo: RosterRemovedSnapshot? = null
    private var undoExpiryJob: Job? = null
    private var snackbarExpiryJob: Job? = null

    private var latestRoster: List<RosterMember> = emptyList()
    private var latestMembers: List<Member> = emptyList()

    private val catalogFlow: Flow<RosterCatalog?> = refreshToken.flatMapLatest {
        combine(
            rosterRepository.observeRoster(),
            memberRepository.observeMembers(),
        ) { roster, members ->
            RosterCatalog(sortedRoster = RosterOrdering.sorted(roster), members = members)
        }
            .onEach { catalog ->
                latestRoster = catalog.sortedRoster
                latestMembers = catalog.members
            }
            .map<RosterCatalog, RosterCatalog?> { it }
            .catch { emit(null) }
    }

    private val batchUpdater = RosterBatchUpdater(
        scope = viewModelScope,
        rosterCommandRepository = rosterCommandRepository,
        backupRepository = backupRepository,
        transient = transient,
        currentRoster = { latestRoster },
        currentMembers = { latestMembers },
        nowMillis = { nowMillis() },
    )

    val state: StateFlow<RosterUiState> = combine(
        catalogFlow,
        filterQuery,
        transient,
    ) { catalog, query, current ->
        if (catalog == null) {
            RosterUiState.Failed
        } else {
            RosterUiState.Content(
                roster = catalog.sortedRoster,
                visible = RosterOrdering.visible(catalog.sortedRoster, query),
                filterQuery = query,
                addDialog = current.addDialog,
                rolePicker = current.rolePicker,
                removeConfirm = current.removeConfirm,
                memberDetail = current.memberDetail,
                batchUpdate = current.batchUpdate,
                snackbar = current.snackbar,
            )
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(RosterTiming.STOP_TIMEOUT_MILLIS),
        initialValue = RosterUiState.Loading,
    )

    // ---- 筛选 / 重试 -----------------------------------------------------

    /** 即时筛选：canonicalName 不区分大小写子串；空白 = 全部。 */
    fun onFilterChange(query: String) {
        filterQuery.value = query
    }

    fun retry() {
        refreshToken.update { it + 1 }
    }

    // ---- 手动加人（FR-6.2） ---------------------------------------------

    fun openAddDialog() {
        transient.update {
            it.copy(
                addDialog = RosterAddDialogState(
                    outcome = planAdd(rawText = ""),
                ),
            )
        }
    }

    fun onAddTextChange(rawText: String) {
        val dialog = transient.value.addDialog ?: return
        transient.update {
            it.copy(
                addDialog = dialog.copy(
                    rawText = rawText,
                    outcome = planAdd(rawText),
                    error = null,
                ),
            )
        }
    }

    fun dismissAddDialog() {
        transient.update { it.copy(addDialog = null) }
    }

    /** 确认加人：只在 Ready 时写库；失败保留输入并给出具体原因。 */
    fun confirmAdd() {
        val dialog = transient.value.addDialog ?: return
        if (dialog.isSaving) return
        val plan = (dialog.outcome as? RosterAddOutcome.Ready)?.plan ?: return
        transient.update { it.copy(addDialog = dialog.copy(isSaving = true, error = null)) }
        saveAddPlan(plan)
    }

    private fun saveAddPlan(plan: RosterAddPlan) {
        viewModelScope.launch {
            runCatching {
                rosterCommandRepository.addMembers(plan, now = nowMillis())
            }.onSuccess { result ->
                transient.update {
                    it.copy(addDialog = null, snackbar = RosterSnackbar.Added(result.addedCount))
                }
                scheduleSnackbarExpiry()
            }.onFailure { error ->
                val addError = if (error is RosterLimitExceededException) {
                    RosterAddError.LIMIT_EXCEEDED
                } else {
                    RosterAddError.SAVE_FAILED
                }
                transient.update {
                    it.copy(addDialog = transient.value.addDialog?.copy(isSaving = false, error = addError))
                }
            }
        }
    }

    private fun planAdd(rawText: String): RosterAddOutcome = RosterAddPlanner.plan(
        rawText = rawText,
        members = latestMembers,
        roster = latestRoster,
    )

    // ---- 改职位（FR-6.3）：选择即生效，无确认弹层 ------------------------

    fun openRolePicker(row: RosterMember) {
        transient.update {
            it.copy(
                rolePicker = RosterRolePickerState(
                    memberId = row.member.id,
                    memberName = row.member.canonicalName,
                    currentRole = row.entry.role,
                ),
            )
        }
    }

    fun dismissRolePicker() {
        transient.update { it.copy(rolePicker = null) }
    }

    fun selectRole(role: Role) {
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

    // ---- 移出与撤销（FR-6.4） -------------------------------------------

    fun requestRemove(row: RosterMember) {
        requestRemoveById(row.member.id, row.member.canonicalName, row.entry.role)
    }

    /** 成员详情弹层的可见移出入口：不带 `RosterMember` 对象，用 id/名/职位重建确认态。 */
    fun requestRemoveById(memberId: Long, memberName: String, role: Role) {
        transient.update {
            it.copy(
                memberDetail = null,
                removeConfirm = RosterRemoveConfirmState(
                    memberId = memberId,
                    memberName = memberName,
                    role = role,
                ),
            )
        }
    }

    fun dismissRemoveConfirm() {
        transient.update { it.copy(removeConfirm = null) }
    }

    fun confirmRemove() {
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

    /** 撤销移出：优先还原原 sortOrder；被占用时提示「已插入到最近位置」。 */
    fun undoRemove() {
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

    // ---- 成员详情（FR-6.5） ---------------------------------------------

    fun openMemberDetail(row: RosterMember) {
        val memberId = row.member.id
        val memberName = row.member.canonicalName
        transient.update { it.copy(memberDetail = RosterMemberDetailState.Loading(memberName)) }
        viewModelScope.launch {
            runCatching { memberDetailRepository.getDetail(memberId) }
                .onSuccess { detail ->
                    transient.update {
                        it.copy(
                            memberDetail = if (detail == null) {
                                RosterMemberDetailState.Failed(memberName)
                            } else {
                                RosterMemberDetailState.Ready(
                                    memberName = detail.member.canonicalName,
                                    detail = detail,
                                    joinedAt = RosterFormat.joinedAtDisplay(
                                        joinedAt = detail.rosterEntry?.joinedAt,
                                        firstWarCreatedAt = detail.firstWarCreatedAt,
                                    ),
                                )
                            },
                        )
                    }
                }
                .onFailure {
                    transient.update {
                        it.copy(memberDetail = RosterMemberDetailState.Failed(memberName))
                    }
                }
        }
    }

    fun dismissMemberDetail() {
        transient.update { it.copy(memberDetail = null) }
    }

    // ---- 批量更新（FR-6.8 / 6.9）：状态机在 RosterBatchUpdater -----------

    fun openBatchUpdate() = batchUpdater.open()

    fun dismissBatchUpdate() = batchUpdater.dismiss()

    fun onBatchTextChange(rawText: String) = batchUpdater.onTextChange(rawText)

    fun previewBatch() = batchUpdater.preview()

    fun applyBatch() = batchUpdater.apply()

    // ---- 内部工具 --------------------------------------------------------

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
