package com.cocwar.next.feature.roster

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import com.cocwar.next.R
import com.cocwar.next.core.ui.components.StatusChip
import com.cocwar.next.core.ui.components.StatusTone
import com.cocwar.next.core.ui.theme.LocalCocWarColors
import com.cocwar.next.core.ui.theme.LocalSpacing
import com.cocwar.next.domain.roster.RosterBatchEntry
import com.cocwar.next.domain.roster.RosterBatchParseResult
import com.cocwar.next.domain.roster.RosterReplaceOutcome
import com.cocwar.next.domain.roster.RosterReplacePlan
import com.cocwar.next.domain.roster.RosterRoleChange

/**
 * 批量更新的解析提示与四类差异预览（PRD FR-6.8 / 6.9）。
 *
 * 从 `RosterBatchUpdateDialog` 拆出以控制单文件行数；这些 composable 只做渲染，
 * 解析/差异规划仍由 domain 纯函数完成。
 */
@Composable
internal fun BatchParseMessages(parsed: RosterBatchParseResult) {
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
internal fun BatchOutcomePreview(outcome: RosterReplaceOutcome) {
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
    Row(verticalAlignment = Alignment.CenterVertically) {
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
