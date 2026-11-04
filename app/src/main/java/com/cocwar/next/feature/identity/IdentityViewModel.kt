package com.cocwar.next.feature.identity

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cocwar.next.domain.backup.BackupRepository
import com.cocwar.next.domain.identity.IdentityOperation
import com.cocwar.next.domain.identity.KeepRoster
import com.cocwar.next.domain.identity.MergeImpact
import com.cocwar.next.domain.identity.MergeMemberValidator
import com.cocwar.next.domain.identity.MergeSuggestion
import com.cocwar.next.domain.identity.MergeSuggestionPlanner
import com.cocwar.next.domain.identity.MergeValidation
import com.cocwar.next.domain.identity.MemberOperationImpact
import com.cocwar.next.domain.identity.PendingIdentityRecord
import com.cocwar.next.domain.identity.RenameValidation
import com.cocwar.next.domain.model.Member
import com.cocwar.next.domain.repository.IdentityCommandRepository
import com.cocwar.next.domain.repository.IdentityRepository
import com.cocwar.next.domain.repository.MemberNameOccupiedException
import com.cocwar.next.domain.repository.MemberRepository
import com.cocwar.next.domain.repository.RosterRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * 成员身份管理页 ViewModel（PRD FR-6.6 / 6.7 / 6.10 / 8.8）。
 *
 * 设计要点：
 * - 只读数据来自 [IdentityRepository]（待确认 / 操作历史 / 建议输入）；
 * - 改名、合并、批量纠正走 [IdentityCommandRepository]（单事务）；
 * - **危险操作（改名 / 合并）必须先 `autoBackupBeforeDangerousOperation()`，失败即中止、不写库**；
 * - 影响面与校验全部来自 domain 纯校验器，界面只展示结果、不自行判定。
 */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class IdentityViewModel @Inject constructor(
    private val identityRepository: IdentityRepository,
    private val identityCommandRepository: IdentityCommandRepository,
    private val memberRepository: MemberRepository,
    private val rosterRepository: RosterRepository,
    private val backupRepository: BackupRepository,
) : ViewModel() {

    private val controls = MutableStateFlow(IdentityControls())
    private val retryTrigger = MutableStateFlow(0)
    private val eventsChannel = Channel<IdentityUiEvent>(Channel.BUFFERED)

    /** 一次性事件：Snackbar / 改名撤销。 */
    val events: Flow<IdentityUiEvent> = eventsChannel.receiveAsFlow()

    private val pageResultFlow: Flow<IdentityPageResult> = retryTrigger.flatMapLatest {
        combine(
            identityRepository.observePendingIdentities(),
            identityRepository.observeOperations(),
            memberRepository.observeMembers(),
            rosterRepository.observeRoster(),
        ) { pending, operations, members, roster ->
            IdentityPageData(
                pending = pending,
                operations = operations,
                members = members.sortedBy { it.canonicalName },
                rosterMemberIds = roster.map { it.member.id }.toSet(),
                suggestions = emptyList(),
            )
        }
            .mapLatest { data -> data.copy(suggestions = loadSuggestions()) }
            .map<IdentityPageData, IdentityPageResult> { IdentityPageResult.Ready(it) }
            .onStart { emit(IdentityPageResult.Loading) }
            .catch { error -> emit(IdentityPageResult.Error(error.message)) }
    }

    val state: StateFlow<IdentityUiState> = combine(pageResultFlow, controls) { result, current ->
        when (result) {
            IdentityPageResult.Loading -> IdentityUiState.Loading
            is IdentityPageResult.Error -> IdentityUiState.Failed(result.message)
            is IdentityPageResult.Ready -> buildIdentityContent(result.data, current)
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = IdentityUiState.Loading,
    )

    fun retry() {
        retryTrigger.value += 1
    }

    // ---- tab / 搜索 / 待确认多选 ----

    fun selectTab(tab: IdentityTab) {
        controls.update { it.copy(tab = tab) }
    }

    fun onMemberSearchChange(query: String) {
        controls.update { it.copy(memberSearch = query) }
    }

    fun togglePendingSelection(warMemberId: Long) {
        controls.update { current ->
            val selected = current.selectedPendingIds
            current.copy(
                selectedPendingIds = if (warMemberId in selected) selected - warMemberId else selected + warMemberId,
            )
        }
    }

    fun clearPendingSelection() {
        controls.update { it.copy(selectedPendingIds = emptySet()) }
    }

    fun openPendingTargetPicker() {
        val content = currentContent() ?: return
        if (content.selectedPendingIds.isEmpty()) return
        controls.update { it.copy(dialog = IdentityDialog.PickPendingTarget(content.selectedPendingIds)) }
    }

    /** 批量纠正：不改身份名字，只是把待确认记录改挂到目标身份；不涉及自动备份。 */
    fun selectPendingTarget(targetMemberId: Long) {
        val picker = currentContent()?.dialog as? IdentityDialog.PickPendingTarget ?: return
        controls.update { it.copy(dialog = null, busy = true) }
        viewModelScope.launch {
            try {
                val result = identityCommandRepository.correctPendingIdentities(
                    warMemberIds = picker.recordIds.toList(),
                    targetMemberId = targetMemberId,
                    now = now(),
                )
                controls.update { it.copy(selectedPendingIds = emptySet()) }
                sendMessage(IdentityMessage.PendingCorrected(result.correctedCount, result.skippedCount))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                sendMessage(IdentityMessage.OperationFailed(e.message))
            } finally {
                controls.update { it.copy(busy = false) }
            }
        }
    }

    // ---- 全局改名（FR-6.6） ----

    fun openRenameDialog(member: Member) {
        controls.update {
            it.copy(
                dialog = IdentityDialog.Rename(
                    member = member,
                    newName = member.canonicalName,
                    impact = null,
                    validation = null,
                ),
            )
        }
        viewModelScope.launch {
            try {
                val impact = identityRepository.getRenameImpact(member.id)
                updateRenameDialog { dialog ->
                    dialog.copy(
                        impact = impact,
                        validation = validateRename(dialog.member, impact, dialog.newName),
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                sendMessage(IdentityMessage.OperationFailed(e.message))
            }
        }
    }

    fun onRenameInputChange(newName: String) {
        updateRenameDialog { dialog ->
            dialog.copy(
                newName = newName,
                validation = validateRename(dialog.member, dialog.impact, newName),
            )
        }
    }

    fun confirmRename() {
        val content = currentContent() ?: return
        val dialog = content.dialog as? IdentityDialog.Rename ?: return
        val ready = dialog.validation as? RenameValidation.Ready ?: return
        launchDangerousOperation {
            val result = identityCommandRepository.renameMember(
                memberId = dialog.member.id,
                newName = ready.newName,
                now = now(),
            )
            controls.update { it.copy(dialog = null) }
            sendEvent(
                IdentityUiEvent.RenameSucceeded(
                    message = IdentityMessage.RenameDone(ready.newName),
                    undo = RenameUndo(
                        memberId = result.member.id,
                        previousName = dialog.member.canonicalName,
                        currentName = ready.newName,
                    ),
                ),
            )
        }
    }

    /** 撤销改名：只把名字改回旧名，**不再自动备份**（历史记录本来就没动，FR-6.6）。 */
    fun undoRename(undo: RenameUndo) {
        viewModelScope.launch {
            try {
                identityCommandRepository.renameMember(
                    memberId = undo.memberId,
                    newName = undo.previousName,
                    now = now(),
                )
                sendMessage(IdentityMessage.RenameUndone(undo.previousName))
            } catch (e: CancellationException) {
                throw e
            } catch (e: MemberNameOccupiedException) {
                sendMessage(IdentityMessage.UndoBlocked(undo.previousName))
            } catch (e: Exception) {
                sendMessage(IdentityMessage.OperationFailed(e.message))
            }
        }
    }

    // ---- 全局合并（FR-6.7） ----

    /** 点合并建议：保留 first（memberId 较小者），把 second 并入 first。 */
    fun openSuggestionMerge(suggestion: MergeSuggestion) {
        openMergeDialog(source = suggestion.second, target = suggestion.first)
    }

    /** 从成员行发起合并：先选目标身份（排除源）。 */
    fun openMergeTargetPicker(source: Member) {
        controls.update { it.copy(dialog = IdentityDialog.PickMergeTarget(source)) }
    }

    fun selectMergeTarget(targetMemberId: Long) {
        val content = currentContent() ?: return
        val picker = content.dialog as? IdentityDialog.PickMergeTarget ?: return
        val target = content.allMembers.firstOrNull { it.id == targetMemberId } ?: return
        openMergeDialog(source = picker.source, target = target)
    }

    fun chooseKeepRoster(keepRosterOf: KeepRoster) {
        updateMergeDialog { dialog ->
            dialog.copy(
                keepRosterOf = keepRosterOf,
                validation = MergeMemberValidator.validate(
                    source = dialog.source,
                    target = dialog.target,
                    impact = dialog.impact,
                    keepRosterOf = keepRosterOf,
                ),
            )
        }
    }

    fun confirmMerge() {
        val content = currentContent() ?: return
        val dialog = content.dialog as? IdentityDialog.Merge ?: return
        val ready = dialog.validation as? MergeValidation.Ready ?: return
        launchDangerousOperation {
            identityCommandRepository.mergeMembers(
                sourceMemberId = dialog.source.id,
                targetMemberId = dialog.target.id,
                keepRosterOf = ready.keepRosterOf,
                now = now(),
            )
            controls.update { it.copy(dialog = null) }
            sendMessage(IdentityMessage.MergeDone(dialog.source.canonicalName, dialog.target.canonicalName))
        }
    }

    fun dismissDialog() {
        controls.update { it.copy(dialog = null) }
    }

    // ---- 内部 ----

    private fun openMergeDialog(source: Member, target: Member) {
        controls.update {
            it.copy(
                dialog = IdentityDialog.Merge(
                    source = source,
                    target = target,
                    impact = null,
                    validation = null,
                ),
            )
        }
        viewModelScope.launch {
            try {
                val impact = identityRepository.getMergeImpact(source.id, target.id)
                updateMergeDialog { dialog ->
                    dialog.copy(
                        impact = impact,
                        validation = MergeMemberValidator.validate(source, target, impact, null),
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                sendMessage(IdentityMessage.OperationFailed(e.message))
            }
        }
    }

    private fun validateRename(
        member: Member,
        impact: MemberOperationImpact?,
        newName: String,
    ): RenameValidation? {
        if (impact == null) return null
        val occupiedNames = currentContent()?.allMembers.orEmpty()
            .filter { it.id != member.id }
            .map { it.canonicalName }
            .toSet()
        return validateRenameRequest(impact, newName, occupiedNames)
    }

    /** 危险操作统一入口：先自动备份，失败中止不写库（FR-8.8）。 */
    private fun launchDangerousOperation(block: suspend () -> Unit) {
        if (controls.value.busy) return
        controls.update { it.copy(busy = true) }
        viewModelScope.launch {
            val backupOk = try {
                backupRepository.autoBackupBeforeDangerousOperation()
                true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                sendMessage(IdentityMessage.BackupFailed)
                false
            }
            if (!backupOk) {
                controls.update { it.copy(busy = false) }
                return@launch
            }
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                sendMessage(IdentityMessage.OperationFailed(e.message))
            } finally {
                controls.update { it.copy(busy = false) }
            }
        }
    }

    private suspend fun loadSuggestions(): List<MergeSuggestion> =
        MergeSuggestionPlanner.suggest(identityRepository.getMemberEventHistories())

    private fun currentContent(): IdentityUiState.Content? = state.value as? IdentityUiState.Content

    private fun updateRenameDialog(transform: (IdentityDialog.Rename) -> IdentityDialog.Rename) {
        controls.update { current ->
            val dialog = current.dialog as? IdentityDialog.Rename ?: return@update current
            current.copy(dialog = transform(dialog))
        }
    }

    private fun updateMergeDialog(transform: (IdentityDialog.Merge) -> IdentityDialog.Merge) {
        controls.update { current ->
            val dialog = current.dialog as? IdentityDialog.Merge ?: return@update current
            current.copy(dialog = transform(dialog))
        }
    }

    private fun sendMessage(message: IdentityMessage) {
        eventsChannel.trySend(IdentityUiEvent.Message(message))
    }

    private fun sendEvent(event: IdentityUiEvent) {
        eventsChannel.trySend(event)
    }

    private fun now(): Long = System.currentTimeMillis()

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
