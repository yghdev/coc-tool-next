package com.cocwar.next.feature.identity

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.text.style.TextOverflow
import com.cocwar.next.R
import com.cocwar.next.core.ui.theme.LocalCocWarColors
import com.cocwar.next.core.ui.theme.LocalCocWarSizes
import com.cocwar.next.core.ui.theme.LocalSpacing
import com.cocwar.next.domain.model.Member

/**
 * 身份页弹层宿主：选择器 / 改名 / 合并三个弹层。
 *
 * 弹层是纯展示 + 回调，不在 Composable 内访问仓库；影响面与校验结果都已在
 * ViewModel 里由 domain 校验器算好。
 */
@Composable
internal fun IdentityDialogHost(
    state: IdentityUiState.Content,
    actions: IdentityActions,
) {
    when (val dialog = state.dialog) {
        null -> Unit

        is IdentityDialog.PickPendingTarget -> IdentityMemberPickerDialog(
            members = state.allMembers,
            excludedMemberIds = emptySet(),
            onSelect = actions.onSelectPendingTarget,
            onDismiss = actions.onDismissDialog,
        )

        is IdentityDialog.PickMergeTarget -> IdentityMemberPickerDialog(
            members = state.allMembers,
            excludedMemberIds = setOf(dialog.source.id),
            onSelect = actions.onSelectMergeTarget,
            onDismiss = actions.onDismissDialog,
        )

        is IdentityDialog.Rename -> IdentityRenameDialog(
            dialog = dialog,
            busy = state.busy,
            onNameChange = actions.onRenameInputChange,
            onConfirm = actions.onConfirmRename,
            onDismiss = actions.onDismissDialog,
        )

        is IdentityDialog.Merge -> IdentityMergeDialog(
            dialog = dialog,
            busy = state.busy,
            onChooseKeepRoster = actions.onChooseKeepRoster,
            onConfirm = actions.onConfirmMerge,
            onDismiss = actions.onDismissDialog,
        )
    }
}

/** 成员身份选择器：搜索全部身份；合并场景排除源身份（防自己并自己）。 */
@Composable
private fun IdentityMemberPickerDialog(
    members: List<Member>,
    excludedMemberIds: Set<Long>,
    onSelect: (Long) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(query, members, excludedMemberIds) {
        val trimmed = query.trim()
        members.filter { member ->
            member.id !in excludedMemberIds &&
                (trimmed.isEmpty() || member.canonicalName.contains(trimmed, ignoreCase = true))
        }
    }
    val colors = LocalCocWarColors.current
    val sizes = LocalCocWarSizes.current
    val spacing = LocalSpacing.current

    AlertDialog(
        onDismissRequest = onDismiss,
        // 输入型浮层：搜索词不能被误触遮罩清空（spec 坑点九）。
        properties = DialogProperties(dismissOnClickOutside = false),
        containerColor = LocalCocWarColors.current.surfaceElevated,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        title = {
            Text(
                text = stringResource(R.string.identity_picker_title),
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column(
                // Dialog 是独立窗口，页面级 imePadding 传不进来（LA-02）。
                modifier = Modifier.imePadding(),
                verticalArrangement = Arrangement.spacedBy(spacing.x2),
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text(stringResource(R.string.identity_picker_search)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (filtered.isEmpty()) {
                    Text(
                        text = stringResource(R.string.identity_picker_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary,
                    )
                } else {
                    // 列表最大高度由尺寸 Token 派生，避免新增 dp 魔法值。
                    LazyColumn(modifier = Modifier.heightIn(max = sizes.stateIconSize * PICKER_ROWS_TOKEN)) {
                        items(items = filtered, key = { it.id }) { member ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = sizes.minTouchTarget)
                                    .clickable { onSelect(member.id) }
                                    .padding(horizontal = spacing.x2),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = member.canonicalName,
                                    style = MaterialTheme.typography.bodyLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.identity_dialog_cancel))
            }
        },
    )
}

/** 选择器最大行数（用于把高度折算成 Token 尺寸；55dp × 5 ≈ 280dp）。 */
private const val PICKER_ROWS_TOKEN = 5
