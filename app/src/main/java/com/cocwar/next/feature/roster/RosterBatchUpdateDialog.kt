package com.cocwar.next.feature.roster

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.cocwar.next.R
import com.cocwar.next.core.ui.components.AppTopBar
import com.cocwar.next.core.ui.components.PrimaryButton
import com.cocwar.next.core.ui.components.SecondaryButton
import com.cocwar.next.core.ui.components.StatusChip
import com.cocwar.next.core.ui.components.StatusTone
import com.cocwar.next.core.ui.theme.LocalCocWarColors
import com.cocwar.next.core.ui.theme.LocalCocWarShapes
import com.cocwar.next.core.ui.theme.LocalSpacing
import com.cocwar.next.core.ui.theme.pageHorizontalPadding
import com.cocwar.next.domain.roster.RosterBatchEntry
import com.cocwar.next.domain.roster.RosterBatchParseResult
import com.cocwar.next.domain.roster.RosterReplaceOutcome
import com.cocwar.next.domain.roster.RosterReplacePlan
import com.cocwar.next.domain.roster.RosterRoleChange

/**
 * 批量更新全屏弹层（PRD FR-6.8 / 6.9）：
 * 粘贴名单 → 解析 → 四类差异预览（新增 / 职位变更 / 移出 / 无变化，前 8 条）→ 应用。
 *
 * 空名单、超过 50 人、解析 error 均由 domain 计划拦截：本组件只禁用按钮并展示原因。
 */
@Composable
internal fun RosterBatchUpdateDialog(
    state: RosterBatchUpdateState,
    onTextChange: (String) -> Unit,
    onPreview: () -> Unit,
    onApply: () -> Unit,
    onDismiss: () -> Unit,
) {
    val spacing = LocalSpacing.current
    val configuration = LocalConfiguration.current
    val horizontalPadding = pageHorizontalPadding(configuration.screenWidthDp)
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
        ) {
            Scaffold(
                topBar = {
                    AppTopBar(
                        title = stringResource(R.string.roster_batch_title),
                        onNavigateBack = onDismiss,
                        backContentDescription = stringResource(R.string.roster_close),
                    )
                },
            ) { contentPadding ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(contentPadding)
                        .verticalScroll(rememberScrollState())
                        .padding(
                            start = horizontalPadding,
                            end = horizontalPadding,
                            top = spacing.x3,
                            bottom = spacing.x7,
                        ),
                    verticalArrangement = Arrangement.spacedBy(spacing.x3),
                ) {
                    val result = state.result
                    if (result != null) {
                        Text(
                            text = stringResource(
                                R.string.roster_batch_result,
                                result.addedCount,
                                result.roleChangedCount,
                                result.removedCount,
                            ),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        PrimaryButton(
                            text = stringResource(R.string.roster_batch_result_done),
                            onClick = onDismiss,
                            fillMaxWidth = true,
                        )
                    } else {
                        BatchInputAndPreview(
                            state = state,
                            onTextChange = onTextChange,
                            onPreview = onPreview,
                            onApply = onApply,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BatchInputAndPreview(
    state: RosterBatchUpdateState,
    onTextChange: (String) -> Unit,
    onPreview: () -> Unit,
    onApply: () -> Unit,
) {
    val spacing = LocalSpacing.current
    val shapes = LocalCocWarShapes.current
    val colors = LocalCocWarColors.current
    var promptCopied by remember { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current

    Text(
        text = stringResource(R.string.roster_batch_description),
        style = MaterialTheme.typography.bodySmall,
        color = colors.textSecondary,
    )
    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
        SecondaryButton(
            text = stringResource(R.string.roster_batch_copy_prompt),
            onClick = {
                clipboard.setText(AnnotatedString(state.identityPrompt))
                promptCopied = true
            },
        )
        if (promptCopied) {
            Spacer(modifier = Modifier.width(spacing.x2))
            Text(
                text = stringResource(R.string.roster_batch_prompt_copied),
                style = MaterialTheme.typography.bodySmall,
                color = colors.success,
            )
        }
    }
    OutlinedTextField(
        value = state.rawText,
        onValueChange = onTextChange,
        modifier = Modifier.fillMaxWidth(),
        label = { Text(text = stringResource(R.string.roster_batch_input_label)) },
        placeholder = { Text(text = stringResource(R.string.roster_batch_hint)) },
        minLines = 6,
        maxLines = 12,
        shape = shapes.input,
        textStyle = MaterialTheme.typography.bodyMedium,
    )
    PrimaryButton(
        text = stringResource(R.string.roster_batch_preview),
        onClick = onPreview,
        enabled = state.rawText.isNotBlank() && !state.isApplying,
        fillMaxWidth = true,
    )

    state.parsed?.let { parsed ->
        BatchParseMessages(parsed = parsed)
        val outcome = state.outcome
        if (outcome != null) {
            BatchOutcomePreview(outcome = outcome)
        }
        state.failure?.let { failure ->
            Text(
                text = stringResource(
                    when (failure) {
                        RosterBatchApplyError.AUTO_BACKUP_FAILED ->
                            R.string.roster_batch_apply_backup_failed
                        RosterBatchApplyError.WRITE_FAILED ->
                            R.string.roster_batch_apply_failed
                    },
                ),
                style = MaterialTheme.typography.bodySmall,
                color = colors.error,
            )
        }
        val ready = outcome is RosterReplaceOutcome.Ready
        if (ready) {
            PrimaryButton(
                text = stringResource(R.string.roster_batch_apply),
                onClick = onApply,
                enabled = !state.isApplying,
                loading = state.isApplying,
                fillMaxWidth = true,
            )
        }
    }
    Spacer(modifier = Modifier.height(spacing.x1))
}

@Composable
private fun BatchParseMessages(parsed: RosterBatchParseResult) {
    val colors = LocalCocWarColors.current
    if (parsed.errors.isNotEmpty()) {
        Text(
            text = stringResource(R.string.roster_batch_errors, parsed.errors.size),
            style = MaterialTheme.typography.bodySmall,
            color = colors.error,
        )
        parsed.errors.take(MAX_PREVIEW_ITEMS).forEach { error ->
            Text(
                text = error,
                style = MaterialTheme.typography.bodySmall,
                color = colors.error,
            )
        }
    }
    if (parsed.warnings.isNotEmpty()) {
        Text(
            text = stringResource(R.string.roster_batch_warnings, parsed.warnings.size),
            style = MaterialTheme.typography.bodySmall,
            color = colors.warning,
        )
        parsed.warnings.take(MAX_PREVIEW_ITEMS).forEach { warning ->
            Text(
                text = warning,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
            )
        }
    }
}

/** 四类差异预览：每类显示条数 + 前 8 条明细。 */
@Composable
private fun BatchOutcomePreview(outcome: RosterReplaceOutcome) {
    val colors = LocalCocWarColors.current
    when (outcome) {
        is RosterReplaceOutcome.Invalid -> Text(
            text = stringResource(R.string.roster_batch_invalid),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.error,
        )

        RosterReplaceOutcome.Empty -> Text(
            text = stringResource(R.string.roster_batch_empty),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.warning,
        )

        is RosterReplaceOutcome.TooMany -> Text(
            text = stringResource(R.string.roster_batch_too_many, outcome.total),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.error,
        )

        is RosterReplaceOutcome.Ready -> BatchPlanPreview(plan = outcome.plan)
    }
}

@Composable
private fun BatchPlanPreview(plan: RosterReplacePlan) {
    val spacing = LocalSpacing.current
    Column(verticalArrangement = Arrangement.spacedBy(spacing.x2)) {
        PreviewSection(
            title = stringResource(R.string.roster_batch_added, plan.toAdd.size),
            totalCount = plan.toAdd.size,
        ) {
            plan.toAdd.take(MAX_PREVIEW_ITEMS).forEach { entry ->
                BatchEntryLine(
                    entry = entry,
                    isNewIdentity = plan.newMemberNames.contains(entry.name),
                )
            }
        }
        PreviewSection(
            title = stringResource(R.string.roster_batch_role_changed, plan.roleChanges.size),
            totalCount = plan.roleChanges.size,
        ) {
            plan.roleChanges.take(MAX_PREVIEW_ITEMS).forEach { change ->
                RoleChangeLine(change = change)
            }
        }
        PreviewSection(
            title = stringResource(R.string.roster_batch_removed, plan.toRemove.size),
            totalCount = plan.toRemove.size,
        ) {
            plan.toRemove.take(MAX_PREVIEW_ITEMS).forEach { removed ->
                Text(
                    text = stringResource(
                        R.string.roster_batch_remove_item,
                        removed.member.canonicalName,
                        roleLabel(removed.entry.role),
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
        PreviewSection(
            title = stringResource(R.string.roster_batch_unchanged, plan.unchanged.size),
            totalCount = plan.unchanged.size,
        ) {
            plan.unchanged.take(MAX_PREVIEW_ITEMS).forEach { unchanged ->
                Text(
                    text = stringResource(
                        R.string.roster_batch_entry_item,
                        unchanged.member.canonicalName,
                        roleLabel(unchanged.entry.role),
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = LocalCocWarColors.current.textSecondary,
                )
            }
        }
    }
}

@Composable
private fun PreviewSection(
    title: String,
    totalCount: Int,
    content: @Composable () -> Unit,
) {
    val spacing = LocalSpacing.current
    Column(verticalArrangement = Arrangement.spacedBy(spacing.x1)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
        content()
        if (totalCount > MAX_PREVIEW_ITEMS) {
            Text(
                text = stringResource(
                    R.string.roster_batch_more,
                    totalCount - MAX_PREVIEW_ITEMS,
                ),
                style = MaterialTheme.typography.bodySmall,
                color = LocalCocWarColors.current.textTertiary,
            )
        }
    }
}

@Composable
private fun BatchEntryLine(entry: RosterBatchEntry, isNewIdentity: Boolean) {
    val spacing = LocalSpacing.current
    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
        Text(
            text = stringResource(
                R.string.roster_batch_entry_item,
                entry.name,
                roleLabel(entry.role),
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        if (isNewIdentity) {
            Spacer(modifier = Modifier.width(spacing.x1))
            StatusChip(
                label = stringResource(R.string.roster_batch_new_identity),
                tone = StatusTone.Info,
            )
        }
    }
}

@Composable
private fun RoleChangeLine(change: RosterRoleChange) {
    Text(
        text = stringResource(
            R.string.roster_batch_role_change_item,
            change.member.canonicalName,
            roleLabel(change.from),
            roleLabel(change.to),
        ),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurface,
    )
}

private const val MAX_PREVIEW_ITEMS = 8
