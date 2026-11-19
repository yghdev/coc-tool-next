package com.cocwar.next.feature.identity

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Checkbox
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
import com.cocwar.next.core.ui.components.PrimaryButtonTone
import com.cocwar.next.core.ui.components.SectionDivider
import com.cocwar.next.core.ui.components.StatusChip
import com.cocwar.next.core.ui.components.StatusTone
import com.cocwar.next.core.ui.format.DateTimeFormat
import com.cocwar.next.core.ui.theme.LocalCocWarColors
import com.cocwar.next.core.ui.theme.LocalSpacing
import com.cocwar.next.domain.identity.PendingIdentityRecord

/**
 * 待确认 tab（PRD FR-6.10）：勾选后批量纠正到同一目标身份。
 *
 * v2.0 结构：**无卡行 + 1px 分隔线**，每行「当时显示名 + 场次/日期 + 当前关联 chip」；
 * 批量动作只有页面底部一个「批量纠正」主按钮，不再在列表顶部堆一条工具条。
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
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = identityContentPadding(),
        ) {
            itemsIndexed(
                items = content.pending,
                key = { _, record -> record.warMemberId },
            ) { index, record ->
                Column {
                    if (index > 0) SectionDivider()
                    PendingRecordRow(
                        record = record,
                        selected = record.warMemberId in content.selectedPendingIds,
                        onToggle = { actions.onTogglePendingSelection(record.warMemberId) },
                    )
                }
            }
        }
        PendingBatchBar(content = content, actions = actions)
    }
}

@Composable
private fun PendingRecordRow(
    record: PendingIdentityRecord,
    selected: Boolean,
    onToggle: () -> Unit,
) {
    val memberName = record.memberName
    IdentityListRow(
        // 整行点击即可切换选择，Checkbox 只做状态展示，避免双重点击语义。
        leading = { Checkbox(checked = selected, onCheckedChange = null) },
        title = record.playerName,
        secondary = stringResource(R.string.identity_pending_event, record.eventName) +
            stringResource(R.string.identity_row_separator) +
            DateTimeFormat.formatDate(record.eventCreatedAt),
        onClick = onToggle,
        trailing = {
            StatusChip(
                label = memberName ?: stringResource(R.string.identity_pending_current_unknown),
                tone = if (memberName != null) StatusTone.Neutral else StatusTone.Warning,
            )
        },
    )
}

/** 页面底部批量操作条：选择计数 + 清空 + 唯一主操作。 */
@Composable
private fun PendingBatchBar(
    content: IdentityUiState.Content,
    actions: IdentityActions,
) {
    val colors = LocalCocWarColors.current
    val spacing = LocalSpacing.current
    val selectedCount = content.selectedPendingIds.size

    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
    ) {
        Column {
            SectionDivider()
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        horizontal = identityHorizontalPadding(),
                        vertical = spacing.x3,
                    ),
                verticalArrangement = Arrangement.spacedBy(spacing.x2),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stringResource(
                            R.string.identity_pending_selected_count,
                            selectedCount,
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (selectedCount > 0) colors.textPrimary else colors.textSecondary,
                        modifier = Modifier.weight(1f),
                    )
                    if (selectedCount > 0) {
                        TextButton(onClick = actions.onClearPendingSelection) {
                            Text(stringResource(R.string.identity_pending_action_clear))
                        }
                    }
                }
                PrimaryButton(
                    text = stringResource(R.string.identity_pending_action_correct),
                    onClick = actions.onOpenPendingTargetPicker,
                    enabled = selectedCount > 0 && !content.busy,
                    fillMaxWidth = true,
                    tone = PrimaryButtonTone.Tonal,
                )
            }
        }
    }
}
