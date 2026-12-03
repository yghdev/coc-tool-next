package com.cocwar.next.feature.identity

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.res.stringResource
import com.cocwar.next.R
import com.cocwar.next.core.ui.theme.LocalCocWarColors
import com.cocwar.next.core.ui.theme.LocalCocWarSizes
import com.cocwar.next.core.ui.theme.LocalSpacing
import com.cocwar.next.domain.identity.KeepRoster
import com.cocwar.next.domain.identity.MemberOperationImpact
import com.cocwar.next.domain.identity.MergeImpact
import com.cocwar.next.domain.identity.MergeValidation
import com.cocwar.next.domain.identity.RenameValidation

/**
 * 改名确认弹层（PRD FR-6.6 / FR-8.8）：
 * 展示影响面（参战场次、在册状态、待确认条数）+ 新名字 + 校验错误；
 * 确认由 ViewModel 先自动备份再写库，本弹层只负责收集输入。
 */
@Composable
internal fun IdentityRenameDialog(
    dialog: IdentityDialog.Rename,
    busy: Boolean,
    onNameChange: (String) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalCocWarColors.current
    val spacing = LocalSpacing.current
    val ready = dialog.validation as? RenameValidation.Ready
    val errorText = renameValidationError(dialog.validation)

    AlertDialog(
        onDismissRequest = onDismiss,
        // 输入型浮层：点遮罩不关闭，避免刚输入的名字被误触清空（spec 坑点九）。
        properties = DialogProperties(dismissOnClickOutside = false),
        containerColor = LocalCocWarColors.current.surfaceElevated,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = colors.textPrimary,
        title = {
            Text(
                text = stringResource(R.string.identity_rename_title),
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column(
                modifier = Modifier.imePadding(),
                verticalArrangement = Arrangement.spacedBy(spacing.x2),
            ) {
                if (dialog.impact == null) {
                    Text(
                        text = stringResource(R.string.identity_rename_loading_impact),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary,
                    )
                } else {
                    RenameImpactBlock(impact = dialog.impact)
                }
                OutlinedTextField(
                    value = dialog.newName,
                    onValueChange = onNameChange,
                    label = { Text(stringResource(R.string.identity_rename_field_label)) },
                    singleLine = true,
                    isError = errorText != null,
                    supportingText = errorText?.let { { Text(it) } },
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm, enabled = ready != null && !busy) {
                Text(stringResource(R.string.identity_rename_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.identity_dialog_cancel))
            }
        },
    )
}

@Composable
private fun RenameImpactBlock(impact: MemberOperationImpact) {
    val colors = LocalCocWarColors.current
    val spacing = LocalSpacing.current
    Column(verticalArrangement = Arrangement.spacedBy(spacing.x1)) {
        Text(
            text = stringResource(R.string.identity_rename_impact_title),
            style = MaterialTheme.typography.labelMedium,
            color = colors.textSecondary,
        )
        Text(
            text = impact.member.canonicalName,
            style = MaterialTheme.typography.titleMedium,
        )
        Text(
            text = stringResource(R.string.identity_rename_impact_war_records, impact.warRecordCount),
            style = MaterialTheme.typography.bodyMedium,
        )
        Text(
            text = stringResource(
                if (impact.inRoster) {
                    R.string.identity_rename_impact_in_roster
                } else {
                    R.string.identity_rename_impact_not_in_roster
                },
            ),
            style = MaterialTheme.typography.bodyMedium,
        )
        if (impact.pendingRecordCount > 0) {
            Text(
                text = stringResource(
                    R.string.identity_rename_impact_pending,
                    impact.pendingRecordCount,
                ),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

@Composable
private fun renameValidationError(validation: RenameValidation?): String? = when (validation) {
    is RenameValidation.EmptyName -> stringResource(R.string.identity_rename_error_empty)
    is RenameValidation.UnchangedName -> stringResource(R.string.identity_rename_error_unchanged)
    is RenameValidation.NameOccupied ->
        stringResource(R.string.identity_rename_error_occupied, validation.name)
    is RenameValidation.MemberNotFound -> stringResource(R.string.identity_rename_error_missing)
    else -> null
}

/**
 * 合并确认弹层（PRD FR-6.7 / FR-8.8）：
 * 展示 A/B 各自场次与在册状态；同场冲突直接给原因并禁止确认；
 * 两者都在册时要求用户先选择保留哪条在册记录（只选归属，不合并战报数据）。
 */
@Composable
internal fun IdentityMergeDialog(
    dialog: IdentityDialog.Merge,
    busy: Boolean,
    onChooseKeepRoster: (KeepRoster) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalCocWarColors.current
    val spacing = LocalSpacing.current
    val impact = dialog.impact
    val ready = dialog.validation as? MergeValidation.Ready
    val separator = stringResource(R.string.identity_list_separator)

    AlertDialog(
        onDismissRequest = onDismiss,
        // 输入型浮层：点遮罩不关闭（spec 坑点九）。
        properties = DialogProperties(dismissOnClickOutside = false),
        containerColor = LocalCocWarColors.current.surfaceElevated,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = colors.textPrimary,
        title = {
            Text(
                text = stringResource(R.string.identity_merge_title),
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column(
                modifier = Modifier.imePadding(),
                verticalArrangement = Arrangement.spacedBy(spacing.x2),
            ) {
                if (impact == null) {
                    Text(
                        text = stringResource(R.string.identity_merge_loading_impact),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary,
                    )
                } else {
                    MergeSideBlock(
                        label = stringResource(R.string.identity_merge_source_label),
                        name = impact.source.canonicalName,
                        warRecordCount = impact.sourceWarRecordCount,
                        inRoster = impact.sourceInRoster,
                    )
                    HorizontalDivider()
                    MergeSideBlock(
                        label = stringResource(R.string.identity_merge_target_label),
                        name = impact.target.canonicalName,
                        warRecordCount = impact.targetWarRecordCount,
                        inRoster = impact.targetInRoster,
                    )
                    if (impact.coOccurringEventNames.isNotEmpty()) {
                        Text(
                            text = stringResource(R.string.identity_merge_conflict_title),
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.error,
                        )
                        Text(
                            text = stringResource(
                                R.string.identity_merge_conflict_message,
                                impact.coOccurringEventNames.joinToString(separator),
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.error,
                        )
                    } else if (impact.sourceInRoster && impact.targetInRoster) {
                        Text(
                            text = stringResource(R.string.identity_merge_roster_choice),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        KeepRosterOption(
                            label = stringResource(
                                R.string.identity_merge_keep_target,
                                impact.target.canonicalName,
                            ),
                            selected = dialog.keepRosterOf == KeepRoster.TARGET,
                            onSelect = { onChooseKeepRoster(KeepRoster.TARGET) },
                        )
                        KeepRosterOption(
                            label = stringResource(
                                R.string.identity_merge_keep_source,
                                impact.source.canonicalName,
                            ),
                            selected = dialog.keepRosterOf == KeepRoster.SOURCE,
                            onSelect = { onChooseKeepRoster(KeepRoster.SOURCE) },
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm, enabled = ready != null && !busy) {
                Text(stringResource(R.string.identity_merge_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.identity_dialog_cancel))
            }
        },
    )
}

@Composable
private fun MergeSideBlock(
    label: String,
    name: String,
    warRecordCount: Int,
    inRoster: Boolean,
) {
    val colors = LocalCocWarColors.current
    val spacing = LocalSpacing.current
    Column(verticalArrangement = Arrangement.spacedBy(spacing.x1)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = colors.textSecondary,
        )
        Text(text = name, style = MaterialTheme.typography.titleMedium)
        Text(
            text = stringResource(R.string.identity_merge_war_records, warRecordCount),
            style = MaterialTheme.typography.bodyMedium,
        )
        Text(
            text = stringResource(
                if (inRoster) R.string.identity_merge_in_roster else R.string.identity_merge_not_in_roster,
            ),
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

@Composable
private fun KeepRosterOption(
    label: String,
    selected: Boolean,
    onSelect: () -> Unit,
) {
    val sizes = LocalCocWarSizes.current
    val spacing = LocalSpacing.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = sizes.minTouchTarget)
            .clickable(onClick = onSelect)
            .padding(horizontal = spacing.x1),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(start = spacing.x2),
        )
    }
}
