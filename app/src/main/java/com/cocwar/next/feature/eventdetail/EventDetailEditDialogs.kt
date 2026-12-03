package com.cocwar.next.feature.eventdetail

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.cocwar.next.core.ui.theme.LocalCocWarSizes
import com.cocwar.next.core.ui.theme.LocalSpacing
import com.cocwar.next.R
import com.cocwar.next.domain.model.Member


/** 身份纠正：搜索全部成员身份；已在本场者禁用；选中即确认（FR-1.10）。 */
@Composable
internal fun CorrectIdentityDialog(
    allMembers: List<Member>,
    usedMemberIds: Set<Long>,
    onDismiss: () -> Unit,
    onConfirm: (Member) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val candidates = remember(query, allMembers) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            allMembers
        } else {
            allMembers.filter { it.canonicalName.contains(trimmed, ignoreCase = true) }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        // 输入型浮层：搜索词与已选成员不能被误触遮罩清空（spec 坑点九）。
        properties = DialogProperties(dismissOnClickOutside = false),
        title = { Text(stringResource(R.string.eventdetail_dialog_correct_identity_title)) },
        text = {
            Column(modifier = Modifier.imePadding()) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text(stringResource(R.string.eventdetail_dialog_correct_identity_search)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(modifier = Modifier.height(LocalSpacing.current.x2))
                if (candidates.isEmpty()) {
                    Text(
                        text = stringResource(R.string.eventdetail_dialog_correct_identity_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    LazyColumn(modifier = Modifier.heightIn(max = 280.dp)) {
                        items(candidates, key = { it.id }) { member ->
                            IdentityCandidateRow(
                                member = member,
                                used = member.id in usedMemberIds,
                                onSelect = { onConfirm(member) },
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.eventdetail_dialog_cancel)) }
        },
    )
}

@Composable
private fun IdentityCandidateRow(
    member: Member,
    used: Boolean,
    onSelect: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = LocalCocWarSizes.current.minTouchTarget)
            .clickable(enabled = !used, onClick = onSelect)
            .padding(horizontal = LocalSpacing.current.x2),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = member.canonicalName,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f),
        )
        if (used) {
            Text(
                text = stringResource(R.string.eventdetail_dialog_correct_identity_used),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
internal fun RawNameDialog(
    row: EventMemberRow,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.eventdetail_dialog_raw_name_title)) },
        text = {
            Column {
                LabeledValue(
                    label = stringResource(R.string.eventdetail_raw_name_label),
                    value = row.warMember.rawName,
                )
                Spacer(modifier = Modifier.height(LocalSpacing.current.x2))
                LabeledValue(
                    label = stringResource(R.string.eventdetail_player_name_label),
                    value = row.warMember.playerName,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.eventdetail_dialog_confirm)) }
        },
    )
}

@Composable
internal fun EditAttackDialog(
    order: Int,
    initialDestruction: Int,
    initialOpponentRank: Int?,
    onDismiss: () -> Unit,
    onConfirm: (destruction: Int, opponentRank: Int?) -> Unit,
) {
    var destructionText by remember { mutableStateOf(initialDestruction.toString()) }
    var opponentText by remember { mutableStateOf(initialOpponentRank?.toString().orEmpty()) }
    var destructionError by remember { mutableStateOf(false) }
    var opponentError by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        // 输入型浮层：两处数字输入不能被误触遮罩清空（spec 坑点九）。
        properties = DialogProperties(dismissOnClickOutside = false),
        title = { Text(stringResource(R.string.eventdetail_dialog_edit_attack_title_order, order)) },
        text = {
            Column(modifier = Modifier.imePadding()) {
                OutlinedTextField(
                    value = destructionText,
                    onValueChange = { value ->
                        destructionText = value
                        destructionError = false
                    },
                    label = { Text(stringResource(R.string.eventdetail_dialog_destruction_label)) },
                    singleLine = true,
                    isError = destructionError,
                    supportingText = if (destructionError) {
                        { Text(stringResource(R.string.eventdetail_error_destruction)) }
                    } else {
                        null
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(modifier = Modifier.height(LocalSpacing.current.x2))
                OutlinedTextField(
                    value = opponentText,
                    onValueChange = { value ->
                        opponentText = value
                        opponentError = false
                    },
                    label = { Text(stringResource(R.string.eventdetail_dialog_opponent_label)) },
                    singleLine = true,
                    isError = opponentError,
                    supportingText = if (opponentError) {
                        { Text(stringResource(R.string.eventdetail_error_opponent)) }
                    } else {
                        null
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val destruction = destructionText.trim().toIntOrNull()
                    val opponentRaw = opponentText.trim()
                    val opponent = opponentRaw.toIntOrNull()
                    destructionError = destruction == null || destruction !in 0..100
                    opponentError = opponentRaw.isNotEmpty() && (opponent == null || opponent !in 1..50)
                    if (!destructionError && !opponentError) {
                        onConfirm(destruction!!, opponent)
                    }
                },
            ) { Text(stringResource(R.string.eventdetail_dialog_confirm)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.eventdetail_dialog_cancel)) }
        },
    )
}
