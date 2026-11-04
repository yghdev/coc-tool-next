package com.cocwar.next.feature.roster

import com.cocwar.next.domain.imports.prompt.ImportPromptBuilder
import com.cocwar.next.domain.model.Member
import com.cocwar.next.domain.backup.BackupRepository
import com.cocwar.next.domain.model.RosterMember
import com.cocwar.next.domain.repository.RosterCommandRepository
import com.cocwar.next.domain.roster.RosterBatchParser
import com.cocwar.next.domain.roster.RosterReplaceOutcome
import com.cocwar.next.domain.roster.RosterReplacePlanner
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * 批量更新（FR-6.8 / 6.9）的交互状态机。
 *
 * 从 [RosterViewModel] 拆出来以保持单文件规模与职责单一：
 * 解析/差异规划是 domain 纯函数，本类只负责「输入 → 预览 → 应用」的状态流转与调用命令仓储。
 */
internal class RosterBatchUpdater(
    private val scope: CoroutineScope,
    private val rosterCommandRepository: RosterCommandRepository,
    private val backupRepository: BackupRepository,
    private val transient: MutableStateFlow<RosterTransient>,
    private val currentRoster: () -> List<RosterMember>,
    private val currentMembers: () -> List<Member>,
    private val nowMillis: () -> Long,
) {

    fun open() {
        val prompt = ImportPromptBuilder.rosterPrompt(currentRoster().map { it.member.canonicalName })
        transient.update { it.copy(batchUpdate = RosterBatchUpdateState(identityPrompt = prompt)) }
    }

    fun dismiss() {
        transient.update { it.copy(batchUpdate = null) }
    }

    fun onTextChange(rawText: String) {
        val batch = transient.value.batchUpdate ?: return
        transient.update {
            it.copy(
                batchUpdate = batch.copy(
                    rawText = rawText,
                    parsed = null,
                    outcome = null,
                    result = null,
                    failure = null,
                ),
            )
        }
    }

    fun preview() {
        val batch = transient.value.batchUpdate ?: return
        val parsed = RosterBatchParser.parse(batch.rawText)
        val outcome = RosterReplacePlanner.plan(
            parsed = parsed,
            members = currentMembers(),
            roster = currentRoster(),
        )
        transient.update {
            it.copy(
                batchUpdate = batch.copy(
                    parsed = parsed,
                    outcome = outcome,
                    result = null,
                    failure = null,
                ),
            )
        }
    }

    fun apply() {
        val batch = transient.value.batchUpdate ?: return
        if (batch.isApplying || batch.result != null) return
        val plan = (batch.outcome as? RosterReplaceOutcome.Ready)?.plan ?: return
        transient.update {
            it.copy(batchUpdate = batch.copy(isApplying = true, failure = null))
        }
        scope.launch {
            // PRD FR-8.8：批量更新在册是危险操作，必须先自动备份；备份失败不得写库。
            val backup = runCatching { backupRepository.autoBackupBeforeDangerousOperation() }
            if (backup.isFailure) {
                updateBatch {
                    it.copy(isApplying = false, failure = RosterBatchApplyError.AUTO_BACKUP_FAILED)
                }
                return@launch
            }
            runCatching {
                rosterCommandRepository.replaceRoster(plan, now = nowMillis())
            }.onSuccess { result ->
                updateBatch { it.copy(isApplying = false, result = result) }
            }.onFailure {
                updateBatch { it.copy(isApplying = false, failure = RosterBatchApplyError.WRITE_FAILED) }
            }
        }
    }

    private fun updateBatch(transform: (RosterBatchUpdateState) -> RosterBatchUpdateState) {
        transient.update { state ->
            state.batchUpdate?.let { batch -> state.copy(batchUpdate = transform(batch)) } ?: state
        }
    }
}
