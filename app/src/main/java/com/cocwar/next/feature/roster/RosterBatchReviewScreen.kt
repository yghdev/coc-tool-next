package com.cocwar.next.feature.roster

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.cocwar.next.R
import com.cocwar.next.core.ui.components.ConfirmDialog
import com.cocwar.next.core.ui.components.ReviewBottomBar
import com.cocwar.next.core.ui.theme.LocalCocWarColors
import com.cocwar.next.core.ui.theme.LocalSpacing
import com.cocwar.next.domain.roster.RosterBatchEntry
import com.cocwar.next.domain.roster.RosterReplacePlan

private fun buildReviewSections(plan: RosterReplacePlan): List<ReviewSection> {
    val returns = plan.toAdd.filter { it.returnCandidateId != null }.map { ReviewItem.Return(it) }
    val new = plan.toAdd.filter { it.returnCandidateId == null }.map { ReviewItem.New(it) }
    val roles = plan.roleChanges.map { ReviewItem.RoleChange(it) }
    val removed = plan.toRemove.map { ReviewItem.Removed(it) }
    return listOf(
        ReviewSection("returns", R.string.roster_batch_return_identity, returns),
        ReviewSection("new", R.string.roster_batch_review_new_section, new),
        ReviewSection("role", R.string.roster_batch_review_metric_role, roles),
        ReviewSection("removed", R.string.roster_batch_review_metric_removed, removed),
    ).filter { it.items.isNotEmpty() }
}

/**
 * 花名册批量更新的审阅页。
 *
 * 这里是“纠错工作台”：只列有变化的成员，顶部只有一行摘要；名字左对齐、
 * 职位/职位变化右对齐；新增和疑似回归行可整行点击修改，无变化不出现。
 */
@Composable
internal fun BatchReviewScreen(
    plan: RosterReplacePlan,
    isApplying: Boolean,
    failure: RosterBatchApplyError?,
    onReturnDecision: (Int, Boolean) -> Unit,
    onEditEntry: (RosterBatchEntry) -> Unit,
    onApply: () -> Unit,
    onBackToEdit: () -> Unit,
    /** 查看本批实际上传的行（PRD FR-7.7）；null = 无溯源图，不显示入口。 */
    onOpenTrace: (() -> Unit)? = null,
) {
    val spacing = LocalSpacing.current
    var confirm by remember { mutableStateOf(false) }
    var editingEntry by remember { mutableStateOf<RosterBatchEntry?>(null) }
    val sections = remember(plan) { buildReviewSections(plan) }
    val applicable = plan.toAdd.isNotEmpty() || plan.roleChanges.isNotEmpty() || plan.toRemove.isNotEmpty()
    val currentCount = plan.unchanged.size + plan.roleChanges.size + plan.toRemove.size

    Column(modifier = Modifier.fillMaxSize()) {
        Text(
            text = if (applicable) {
                stringResource(
                    R.string.roster_batch_review_summary,
                    currentCount,
                    plan.toAdd.size,
                    plan.toRemove.size,
                    plan.roleChanges.size,
                )
            } else {
                stringResource(R.string.roster_batch_review_summary_empty, currentCount)
            },
            modifier = Modifier.padding(vertical = spacing.x2),
            style = MaterialTheme.typography.bodyMedium,
            color = LocalCocWarColors.current.textSecondary,
        )

        if (onOpenTrace != null) {
            // PRD FR-7.7：审阅时最需要核对「到底上传了哪些行」。
            TextButton(onClick = onOpenTrace, modifier = Modifier.padding(bottom = spacing.x1)) {
                Text(text = stringResource(R.string.trace_entry))
            }
        }

        if (sections.isEmpty()) {
            Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text(
                    text = stringResource(R.string.roster_batch_review_no_changes),
                    style = MaterialTheme.typography.bodyMedium,
                    color = LocalCocWarColors.current.textSecondary,
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(spacing.x2),
            ) {
                items(sections, key = { it.key }) { section ->
                    ReviewSectionCard(
                        section = section,
                        onReturnDecision = onReturnDecision,
                        onEditEntry = { editingEntry = it },
                    )
                }
            }
        }

        ReviewBottomBar(
            backText = stringResource(R.string.roster_batch_review_back),
            primaryText = if (applicable) {
                stringResource(
                    R.string.roster_batch_review_apply_count,
                    plan.toAdd.size + plan.roleChanges.size + plan.toRemove.size,
                )
            } else {
                stringResource(R.string.roster_batch_review_no_changes)
            },
            primaryEnabled = applicable,
            loading = isApplying,
            note = stringResource(R.string.roster_batch_review_backup_note),
            error = failure?.let {
                stringResource(
                    when (it) {
                        RosterBatchApplyError.AUTO_BACKUP_FAILED -> R.string.roster_batch_apply_backup_failed
                        RosterBatchApplyError.WRITE_FAILED -> R.string.roster_batch_apply_failed
                    },
                )
            },
            onBack = onBackToEdit,
            onPrimary = { confirm = true },
        )
    }

    editingEntry?.let { entry ->
        RosterBatchEntryEditDialog(
            entry = entry,
            candidates = plan.candidateProfiles,
            onDismiss = { editingEntry = null },
            onSave = { name, role ->
                onEditEntry(entry.copy(name = name, role = role))
                editingEntry = null
            },
        )
    }

    if (confirm) {
        ConfirmDialog(
            title = stringResource(R.string.roster_batch_review_confirm_title),
            message = stringResource(
                R.string.roster_batch_review_confirm_message,
                plan.toAdd.size,
                plan.roleChanges.size,
                plan.toRemove.size,
            ),
            confirmLabel = stringResource(R.string.roster_batch_review_confirm_action),
            onConfirm = {
                confirm = false
                onApply()
            },
            onDismiss = { confirm = false },
            destructive = true,
            confirmEnabled = applicable,
        )
    }
}