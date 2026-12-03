package com.cocwar.next.feature.roster

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role as SemanticsRole
import androidx.compose.ui.window.DialogProperties
import com.cocwar.next.R
import com.cocwar.next.core.ui.components.ConfirmDialog
import com.cocwar.next.core.ui.components.PrimaryButton
import com.cocwar.next.core.ui.theme.LocalCocWarColors
import com.cocwar.next.core.ui.theme.LocalCocWarShapes
import com.cocwar.next.core.ui.theme.LocalSpacing
import com.cocwar.next.domain.model.Role
import com.cocwar.next.domain.roster.RosterAddOutcome

/**
 * 花名册的三个弹层（PRD FR-6.2 / 6.3 / 6.4）：手动加人、改职位、移出确认。
 *
 * 成员详情已升为二级页（[MemberDetailScreen]，UI-DESIGN-SPEC §7.5），不再使用弹层：
 * 历史数据与逐场记录需要整页空间，弹层装不下。
 *
 * 全部只渲染 ViewModel 给出的状态；不在此计算排序、差异或统计。
 */
@Composable
internal fun RosterAddMembersDialog(
    state: RosterAddDialogState,
    onTextChange: (String) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val spacing = LocalSpacing.current
    val shapes = LocalCocWarShapes.current
    AlertDialog(
        onDismissRequest = onDismiss,
        // 输入型浮层：粘贴的整段名单不能被误触遮罩清空（spec 坑点九）。
        properties = DialogProperties(dismissOnClickOutside = false),
        containerColor = LocalCocWarColors.current.surfaceElevated,
        title = {
            Text(
                text = stringResource(R.string.roster_add_title),
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    // Dialog 是独立窗口，页面级 imePadding 传不进来（LA-02）。
                    .imePadding()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(spacing.x3),
            ) {
                OutlinedTextField(
                    value = state.rawText,
                    onValueChange = onTextChange,
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text(text = stringResource(R.string.roster_add_hint)) },
                    minLines = 3,
                    maxLines = 6,
                    shape = shapes.input,
                    textStyle = MaterialTheme.typography.bodyMedium,
                )
                RosterAddOutcomeSummary(state = state)
                state.error?.let { error ->
                    Text(
                        text = stringResource(
                            when (error) {
                                RosterAddError.LIMIT_EXCEEDED -> R.string.roster_add_limit_exceeded
                                RosterAddError.SAVE_FAILED -> R.string.roster_action_failed
                            },
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = LocalCocWarColors.current.error,
                    )
                }
            }
        },
        confirmButton = {
            PrimaryButton(
                text = stringResource(R.string.roster_add_confirm),
                onClick = onConfirm,
                enabled = state.outcome is RosterAddOutcome.Ready && !state.isSaving,
                loading = state.isSaving,
            )
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.roster_cancel))
            }
        },
    )
}

@Composable
private fun RosterAddOutcomeSummary(state: RosterAddDialogState) {
    val colors = LocalCocWarColors.current
    when (val outcome = state.outcome) {
        is RosterAddOutcome.Ready -> {
            val reusedCount = outcome.plan.targets.count { it.existingMemberId != null }
            Text(
                text = stringResource(
                    R.string.roster_add_profile,
                    outcome.plan.netNewCount,
                    reusedCount,
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (outcome.plan.alreadyInRoster.isNotEmpty()) {
                Text(
                    text = stringResource(
                        R.string.roster_add_already_in_roster,
                        outcome.plan.alreadyInRoster.size,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                )
            }
        }

        is RosterAddOutcome.Empty -> Text(
            text = stringResource(R.string.roster_add_empty),
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary,
        )

        is RosterAddOutcome.LimitExceeded -> Text(
            text = stringResource(
                R.string.roster_add_limit,
                outcome.currentCount,
                outcome.netNewCount,
            ),
            style = MaterialTheme.typography.bodySmall,
            color = colors.error,
        )
    }
}

/** 改职位弹层（FR-6.3）：选择即生效，没有额外确认步骤。 */
@Composable
internal fun RosterRolePickerDialog(
    state: RosterRolePickerState,
    onSelectRole: (Role) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalCocWarColors.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = LocalCocWarColors.current.surfaceElevated,
        title = {
            Text(
                text = stringResource(R.string.roster_role_picker_title, state.memberName),
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column {
                Role.entries.forEach { role ->
                    val selected = role == state.currentRole
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .selectable(
                                selected = selected,
                                enabled = !state.isSaving,
                                role = SemanticsRole.RadioButton,
                                onClick = { onSelectRole(role) },
                            )
                            .padding(vertical = LocalSpacing.current.x1),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(
                            selected = selected,
                            onClick = null,
                        )
                        Text(
                            text = roleLabel(role),
                            style = MaterialTheme.typography.bodyLarge,
                            color = if (state.isSaving) {
                                colors.textTertiary
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                            modifier = Modifier.padding(start = LocalSpacing.current.x2),
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.roster_close))
            }
        },
    )
}

/** 移出确认（FR-6.4）：明确写清「花名册移除、历史保留、5 秒内可撤销」。 */
@Composable
internal fun RosterRemoveConfirmDialog(
    state: RosterRemoveConfirmState,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    ConfirmDialog(
        title = stringResource(R.string.roster_remove_title),
        message = stringResource(
            R.string.roster_remove_message,
            state.memberName,
            roleLabel(state.role),
        ),
        confirmLabel = stringResource(R.string.roster_remove_confirm),
        onConfirm = onConfirm,
        onDismiss = onDismiss,
        destructive = true,
    )
}
