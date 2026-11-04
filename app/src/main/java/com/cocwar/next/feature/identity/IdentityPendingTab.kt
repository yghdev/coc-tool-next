package com.cocwar.next.feature.identity

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.cocwar.next.R
import com.cocwar.next.core.ui.components.PrimaryButton
import com.cocwar.next.core.ui.format.DateTimeFormat
import com.cocwar.next.core.ui.theme.LocalCocWarColors
import com.cocwar.next.core.ui.theme.LocalSpacing
import com.cocwar.next.core.ui.theme.LocalCocWarSizes
import com.cocwar.next.domain.identity.PendingIdentityRecord

/**
 * 待确认 tab（PRD FR-6.10）：列出全部待确认记录，勾选后批量纠正到同一目标身份。
 *
 * 列表顺序由 Repository 保证（场次 createdAt 倒序、rank 升序），UI 不再排序。
 */
@Composable
internal fun IdentityPendingTab(
    content: IdentityUiState.Content,
    actions: IdentityActions,
    modifier: Modifier = Modifier,
) {
    if (content.pending.isEmpty()) {
        IdentityTabEmpty(
            title = stringResource(R.string.identity_pending_empty_title),
            description = stringResource(R.string.identity_pending_empty_description),
            modifier = modifier,
        )
        return
    }

    Column(modifier = modifier.fillMaxSize()) {
        PendingSelectionBar(content = content, actions = actions)
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = identityContentPadding(),
        ) {
            items(items = content.pending, key = { it.warMemberId }) { record ->
                PendingRecordRow(
                    record = record,
                    selected = record.warMemberId in content.selectedPendingIds,
                    onToggle = { actions.onTogglePendingSelection(record.warMemberId) },
                )
                HorizontalDivider()
            }
        }
    }
}

@Composable
private fun PendingSelectionBar(
    content: IdentityUiState.Content,
    actions: IdentityActions,
) {
    val colors = LocalCocWarColors.current
    val spacing = LocalSpacing.current
    Surface(color = colors.surfaceSecondary) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = spacing.x4, vertical = spacing.x2),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(
                    R.string.identity_pending_selected_count,
                    content.selectedPendingIds.size,
                ),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
            )
            if (content.selectedPendingIds.isNotEmpty()) {
                TextButton(onClick = actions.onClearPendingSelection) {
                    Text(stringResource(R.string.identity_pending_action_clear))
                }
            }
            Spacer(modifier = Modifier.width(spacing.x1))
            PrimaryButton(
                text = stringResource(R.string.identity_pending_action_correct),
                onClick = actions.onOpenPendingTargetPicker,
                enabled = content.selectedPendingIds.isNotEmpty() && !content.busy,
            )
        }
    }
}

@Composable
private fun PendingRecordRow(
    record: PendingIdentityRecord,
    selected: Boolean,
    onToggle: () -> Unit,
) {
    val colors = LocalCocWarColors.current
    val spacing = LocalSpacing.current
    val sizes = LocalCocWarSizes.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = sizes.minTouchTarget)
            .clickable(onClick = onToggle)
            .padding(horizontal = spacing.x4, vertical = spacing.x2),
        verticalAlignment = Alignment.Top,
    ) {
        // 整行点击即可切换选择，Checkbox 只做状态展示，避免双重点击语义。
        Checkbox(checked = selected, onCheckedChange = null)
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(start = spacing.x1),
            verticalArrangement = Arrangement.spacedBy(spacing.x1),
        ) {
            Text(
                text = record.eventName,
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text = DateTimeFormat.formatDate(record.eventCreatedAt),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
            )
            Text(
                text = stringResource(R.string.identity_pending_display_name, record.playerName),
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                text = stringResource(
                    R.string.identity_pending_current_member,
                    record.memberName ?: stringResource(R.string.identity_pending_current_unknown),
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary,
            )
        }
    }
}
