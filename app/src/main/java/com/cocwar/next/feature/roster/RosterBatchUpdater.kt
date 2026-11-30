package com.cocwar.next.feature.roster

import com.cocwar.next.domain.imports.prompt.ImportPromptBuilder
import com.cocwar.next.domain.model.Member
import com.cocwar.next.domain.backup.BackupRepository
import com.cocwar.next.domain.model.RosterMember
import com.cocwar.next.domain.repository.RosterCommandRepository
import com.cocwar.next.domain.roster.RosterBatchEntry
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
    /** 花名册更新成功后的回调：标记截图批次已用于花名册更新。 */
    private val markScreenshotUpdated: suspend (String) -> Unit = {},
) {

    fun open() {
        val prompt = ImportPromptBuilder.rosterPrompt(currentRoster().map { it.member.canonicalName })
        transient.update { it.copy(batchUpdate = RosterBatchUpdateState(identityPrompt = prompt)) }
    }

    fun dismiss() {
        transient.update { it.copy(batchUpdate = null) }
    }

    fun onTextChange(rawText: String, screenshotBatchId: String? = null) {
        val batch = transient.value.batchUpdate ?: return
        transient.update {
            it.copy(
                batchUpdate = batch.copy(
                    rawText = rawText,
                    screenshotBatchId = screenshotBatchId ?: batch.screenshotBatchId,
                    parsed = null,
                    outcome = null,
                    returnOverrides = emptyMap(),
                    result = null,
                    failure = null,
                ),
            )
        }
    }

    fun preview() = recompute(transient.value.batchUpdate?.returnOverrides.orEmpty())

    /** 从审阅页返回输入页：保留文本与回归选择，只收起差异。 */
    fun backToEdit() {
        val batch = transient.value.batchUpdate ?: return
        transient.update {
            it.copy(
                batchUpdate = batch.copy(
                    parsed = null,
                    outcome = null,
                    result = null,
                    failure = null,
                ),
            )
        }
    }

    /** 用户切换某条“疑似回归”的绑定选择；保留已输入文本，重新算差异。 */
    fun setReturnBinding(sourceIndex: Int, bind: Boolean) {
        val batch = transient.value.batchUpdate ?: return
        recompute(batch.returnOverrides + (sourceIndex to bind))
    }

    /** 直接修改一行名字/职位；重新生成文本并重算差异，避免用户反复回输入页。 */
    fun updateEntry(sourceIndex: Int, name: String, role: com.cocwar.next.domain.model.Role) {
        val batch = transient.value.batchUpdate ?: return
        val parsed = batch.parsed ?: return
        val edited = parsed.entries.map { entry ->
            if (entry.sourceIndex == sourceIndex) entry.copy(name = name.trim(), role = role) else entry
        }.let { entries ->
            // sourceIndex < 0 表示「移出」行：编辑它等同于把成员重新加回名单。
            if (sourceIndex < 0 || entries.none { it.sourceIndex == sourceIndex }) {
                entries + RosterBatchEntry(
                    name = name.trim(),
                    role = role,
                    sourceIndex = parsed.entries.size,
                )
            } else {
                entries
            }
        }
        val raw = edited.joinToString("\n") { entry ->
            entry.name.toCsvCell() + "," + entry.role.toRosterText()
        }
        val reparsed = RosterBatchParser.parse(raw)
        // 行内编辑只改名字/职位；原文本里的格式警告仍要保留，避免用户改一行后警告消失。
        val reparsedWithWarnings = reparsed.copy(
            warnings = (parsed.warnings + reparsed.warnings).distinct(),
        )
        val outcome = RosterReplacePlanner.plan(
            parsed = reparsedWithWarnings,
            members = currentMembers(),
            roster = currentRoster(),
            returnOverrides = batch.returnOverrides,
        )
        transient.update {
            it.copy(
                batchUpdate = batch.copy(
                    rawText = raw,
                    parsed = reparsedWithWarnings,
                    outcome = outcome,
                    result = null,
                    failure = null,
                ),
            )
        }
    }

    private fun String.toCsvCell(): String {
        val needsQuote = any { it == ',' || it == '"' || it == '\n' }
        if (!needsQuote) return this
        return "\"" + replace("\"", "\"\"") + "\""
    }

    private fun com.cocwar.next.domain.model.Role.toRosterText(): String = when (this) {
        com.cocwar.next.domain.model.Role.LEADER -> "首领"
        com.cocwar.next.domain.model.Role.CO_LEADER -> "副首领"
        com.cocwar.next.domain.model.Role.ELDER -> "长老"
        com.cocwar.next.domain.model.Role.MEMBER -> "成员"
    }

    private fun recompute(returnOverrides: Map<Int, Boolean>) {
        val batch = transient.value.batchUpdate ?: return
        val parsed = RosterBatchParser.parse(batch.rawText)
        val outcome = RosterReplacePlanner.plan(
            parsed = parsed,
            members = currentMembers(),
            roster = currentRoster(),
            returnOverrides = returnOverrides,
        )
        transient.update {
            it.copy(
                batchUpdate = batch.copy(
                    parsed = parsed,
                    outcome = outcome,
                    returnOverrides = returnOverrides,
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
                batch.screenshotBatchId?.let { batchId ->
                    runCatching { markScreenshotUpdated(batchId) }
                }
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