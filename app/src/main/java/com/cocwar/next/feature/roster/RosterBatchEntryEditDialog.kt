package com.cocwar.next.feature.roster

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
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
import com.cocwar.next.R
import com.cocwar.next.core.ui.theme.LocalCocWarSizes
import com.cocwar.next.core.ui.theme.LocalSpacing
import com.cocwar.next.domain.imports.MemberCandidateProfile
import com.cocwar.next.domain.model.Role
import com.cocwar.next.domain.roster.RosterBatchEntry

/**
 * 花名册预览行内编辑：
 * - 有模糊建议时优先展示建议，可一键采纳；
 * - 没有建议或建议不对时，可从完整名册选择已有成员；
 * - 也可以直接改名/改职位，按新成员保存。
 */
@Composable
internal fun RosterBatchEntryEditDialog(
    entry: RosterBatchEntry,
    candidates: List<MemberCandidateProfile>,
    onDismiss: () -> Unit,
    onSave: (String, Role) -> Unit,
) {
    var name by remember(entry.sourceIndex) { mutableStateOf(entry.name) }
    var role by remember(entry.sourceIndex) { mutableStateOf(entry.role) }
    var selected by remember(entry.sourceIndex) { mutableStateOf<MemberCandidateProfile?>(null) }
    var showPicker by remember(entry.sourceIndex) { mutableStateOf(false) }
    val spacing = LocalSpacing.current

    fun select(candidate: MemberCandidateProfile) {
        selected = candidate
        name = candidate.canonicalName
        candidate.role?.let { role = it }
        showPicker = false
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        // 输入型浮层：改名 / 改职位不能被误触遮罩丢弃（spec 坑点九）。
        properties = DialogProperties(dismissOnClickOutside = false),
        title = { Text(stringResource(R.string.roster_batch_edit_title)) },
        text = {
            Column(
                // Dialog 是独立窗口，页面级 imePadding 传不进来（LA-02）。
                modifier = Modifier.imePadding(),
                verticalArrangement = Arrangement.spacedBy(spacing.x2),
            ) {
                if (entry.identitySuggestions.isNotEmpty()) {
                    Text(
                        text = stringResource(R.string.roster_batch_edit_suggestions),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    entry.identitySuggestions.take(3).forEach { suggestion ->
                        val candidate = candidates.firstOrNull { it.memberId == suggestion.memberId }
                        TextButton(
                            onClick = { candidate?.let(::select) },
                            enabled = candidate != null,
                        ) {
                            Text(
                                stringResource(
                                    R.string.roster_batch_edit_suggestion,
                                    suggestion.canonicalName,
                                    (suggestion.similarity * 100).toInt(),
                                ),
                            )
                        }
                    }
                } else {
                    Text(
                        text = stringResource(R.string.roster_batch_edit_no_suggestion),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        selected = null
                    },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text(stringResource(R.string.roster_batch_edit_name)) },
                )
                Text(
                    text = stringResource(R.string.roster_batch_edit_role),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(spacing.x1)) {
                    Role.entries.forEach { option ->
                        FilterChip(
                            selected = role == option,
                            onClick = { role = option },
                            label = { Text(roleLabel(option)) },
                        )
                    }
                }

                if (selected != null) {
                    Text(
                        text = stringResource(R.string.roster_batch_edit_selected, selected!!.canonicalName),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(spacing.x2)) {
                    TextButton(onClick = { showPicker = !showPicker }) {
                        Text(stringResource(R.string.roster_batch_edit_pick))
                    }
                    TextButton(
                        onClick = {
                            selected = null
                            name = entry.name
                            role = entry.role
                        },
                    ) {
                        Text(stringResource(R.string.roster_batch_edit_new))
                    }
                }

                if (showPicker) {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = LocalCocWarSizes.current.rowTwoLine * 3f),
                    ) {
                        items(candidates, key = { it.memberId }) { candidate ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { select(candidate) }
                                    .padding(vertical = spacing.x2),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = candidate.canonicalName,
                                    modifier = Modifier.weight(1f),
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                                Text(
                                    text = candidate.role?.let { roleLabel(it) }
                                        ?: stringResource(R.string.roster_batch_edit_left_roster),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank(),
                onClick = { onSave(name.trim(), role) },
            ) {
                Text(stringResource(R.string.roster_batch_edit_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.roster_batch_edit_cancel))
            }
        },
    )
}
