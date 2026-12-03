package com.cocwar.next.feature.eventdetail

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.cocwar.next.core.ui.components.ConfirmDialog
import com.cocwar.next.core.ui.theme.LocalCocWarSizes
import com.cocwar.next.core.ui.theme.LocalSpacing
import com.cocwar.next.R
import java.time.LocalDate


/** 详情页当前打开的弹层（纯界面状态，不进 ViewModel）。 */
internal sealed interface EventDetailDialog {

    data object RenameEvent : EventDetailDialog

    data object PickDate : EventDetailDialog

    data class MemberActions(val row: EventMemberRow) : EventDetailDialog

    data class RenameMember(val row: EventMemberRow) : EventDetailDialog

    data class CorrectIdentity(val row: EventMemberRow) : EventDetailDialog

    data class RawName(val row: EventMemberRow) : EventDetailDialog

    data class EditAttack(val row: EventMemberRow, val slot: EventAttackSlot) : EventDetailDialog

    /** 删除整场战报（不可逆白名单）：详情页顶栏的可见删除入口。 */
    data object DeleteEvent : EventDetailDialog
}

/** 弹层宿主：根据 [dialog] 渲染对应 Material 3 弹层，并回传用户操作。 */
@Composable
internal fun EventDetailDialogHost(
    dialog: EventDetailDialog?,
    content: EventDetailUiState.Content?,
    onOpenDialog: (EventDetailDialog?) -> Unit,
    onRenameEvent: (String) -> Unit,
    onUpdateDate: (LocalDate) -> Unit,
    onRenameMember: (Long, String) -> Unit,
    onCorrectIdentity: (Long, Long) -> Unit,
    onUpdateAttack: (Long, Int, Int?) -> Unit,
    onDeleteEvent: () -> Unit,
) {
    val current = dialog ?: return
    val screenContent = content ?: return

    when (current) {
        EventDetailDialog.DeleteEvent -> ConfirmDialog(
            title = stringResource(R.string.eventdetail_delete_dialog_title),
            message = stringResource(R.string.eventdetail_delete_dialog_message),
            confirmLabel = stringResource(R.string.eventdetail_delete_confirm),
            dismissLabel = stringResource(R.string.eventdetail_dialog_cancel),
            onConfirm = {
                onOpenDialog(null)
                onDeleteEvent()
            },
            onDismiss = { onOpenDialog(null) },
            destructive = true,
        )

        EventDetailDialog.RenameEvent -> RenameEventDialog(
            initialName = screenContent.event.name,
            onDismiss = { onOpenDialog(null) },
            onConfirm = { name ->
                onOpenDialog(null)
                onRenameEvent(name)
            },
        )

        EventDetailDialog.PickDate -> EventDatePickerDialog(
            initialEpochMillis = screenContent.event.createdAt,
            onDismiss = { onOpenDialog(null) },
            onConfirm = { date ->
                onOpenDialog(null)
                onUpdateDate(date)
            },
        )

        is EventDetailDialog.MemberActions -> MemberActionsDialog(
            row = current.row,
            onDismiss = { onOpenDialog(null) },
            onRename = { onOpenDialog(EventDetailDialog.RenameMember(current.row)) },
            onCorrectIdentity = { onOpenDialog(EventDetailDialog.CorrectIdentity(current.row)) },
            onViewRawName = { onOpenDialog(EventDetailDialog.RawName(current.row)) },
        )

        is EventDetailDialog.RenameMember -> RenameMemberDialog(
            row = current.row,
            onDismiss = { onOpenDialog(null) },
            onConfirm = { name ->
                onOpenDialog(null)
                onRenameMember(current.row.warMember.id, name)
            },
        )

        is EventDetailDialog.CorrectIdentity -> CorrectIdentityDialog(
            allMembers = screenContent.allMembers,
            usedMemberIds = screenContent.rows.map { it.warMember.memberId }.toSet(),
            onDismiss = { onOpenDialog(null) },
            onConfirm = { member ->
                onOpenDialog(null)
                onCorrectIdentity(current.row.warMember.id, member.id)
            },
        )

        is EventDetailDialog.RawName -> RawNameDialog(
            row = current.row,
            onDismiss = { onOpenDialog(null) },
        )

        is EventDetailDialog.EditAttack -> {
            val attack = current.slot.attack ?: return
            EditAttackDialog(
                order = current.slot.order,
                initialDestruction = attack.destruction,
                initialOpponentRank = attack.opponentRank,
                onDismiss = { onOpenDialog(null) },
                onConfirm = { destruction, opponentRank ->
                    onOpenDialog(null)
                    onUpdateAttack(attack.id, destruction, opponentRank)
                },
            )
        }
    }
}

@Composable
private fun RenameEventDialog(
    initialName: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var name by remember { mutableStateOf(initialName) }
    var showError by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        // 输入型浮层：点遮罩不关闭，避免刚输入的名字被误触清空（spec 坑点九）。
        properties = DialogProperties(dismissOnClickOutside = false),
        title = { Text(stringResource(R.string.eventdetail_dialog_rename_event_title)) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { value ->
                    name = value
                    showError = false
                },
                label = { Text(stringResource(R.string.eventdetail_dialog_rename_event_label)) },
                singleLine = true,
                isError = showError,
                supportingText = if (showError) {
                    { Text(stringResource(R.string.eventdetail_error_blank_event_name)) }
                } else {
                    { Text(stringResource(R.string.eventdetail_dialog_rename_event_hint)) }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .imePadding(),
            )
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (name.isBlank()) {
                        showError = true
                    } else {
                        onConfirm(name.trim())
                    }
                },
            ) { Text(stringResource(R.string.eventdetail_dialog_confirm)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.eventdetail_dialog_cancel)) }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EventDatePickerDialog(
    initialEpochMillis: Long,
    onDismiss: () -> Unit,
    onConfirm: (LocalDate) -> Unit,
) {
    val initialDate = remember(initialEpochMillis) { EventDetailFormat.localDateOf(initialEpochMillis) }
    val pickerState = rememberDatePickerState(
        initialSelectedDateMillis = EventDetailFormat.utcDatePickerMillis(initialDate),
        yearRange = EVENT_YEAR_RANGE,
    )

    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    val selectedMillis = pickerState.selectedDateMillis ?: return@TextButton
                    onConfirm(EventDetailFormat.localDateOfDatePickerMillis(selectedMillis))
                },
            ) { Text(stringResource(R.string.eventdetail_dialog_confirm)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.eventdetail_dialog_cancel)) }
        },
    ) {
        DatePicker(
            state = pickerState,
            title = {
                Text(
                    text = stringResource(R.string.eventdetail_dialog_edit_date_title),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(start = LocalSpacing.current.x6, top = LocalSpacing.current.x4),
                )
            },
        )
    }
}

@Composable
private fun MemberActionsDialog(
    row: EventMemberRow,
    onDismiss: () -> Unit,
    onRename: () -> Unit,
    onCorrectIdentity: () -> Unit,
    onViewRawName: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(row.warMember.playerName) },
        text = {
            Column {
                DialogAction(text = stringResource(R.string.eventdetail_action_rename_member), onClick = onRename)
                DialogAction(
                    text = stringResource(R.string.eventdetail_action_correct_identity),
                    onClick = onCorrectIdentity,
                )
                DialogAction(
                    text = stringResource(R.string.eventdetail_action_view_raw_name),
                    onClick = onViewRawName,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.eventdetail_dialog_cancel)) }
        },
    )
}

@Composable
private fun RenameMemberDialog(
    row: EventMemberRow,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var name by remember(row.warMember.id) { mutableStateOf(row.warMember.playerName) }
    var showError by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        // 输入型浮层：点遮罩不关闭（spec 坑点九）。
        properties = DialogProperties(dismissOnClickOutside = false),
        title = { Text(stringResource(R.string.eventdetail_dialog_rename_member_title)) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { value ->
                    name = value
                    showError = false
                },
                label = { Text(stringResource(R.string.eventdetail_dialog_rename_member_label)) },
                singleLine = true,
                isError = showError,
                supportingText = if (showError) {
                    { Text(stringResource(R.string.eventdetail_error_blank_member_name)) }
                } else {
                    null
                },
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (name.isBlank()) {
                        showError = true
                    } else {
                        onConfirm(name.trim())
                    }
                },
            ) { Text(stringResource(R.string.eventdetail_dialog_confirm)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.eventdetail_dialog_cancel)) }
        },
    )
}

@Composable
private fun DialogAction(
    text: String,
    onClick: () -> Unit,
) {
    TextButton(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = LocalCocWarSizes.current.minTouchTarget),
    ) {
        Text(text = text, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
internal fun LabeledValue(
    label: String,
    value: String,
) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(text = value, style = MaterialTheme.typography.bodyLarge)
    }
}

/** 日期选择年份范围：与 SAABBCC 支持的 2000..2099 对齐（PRD 4.3）。 */
private val EVENT_YEAR_RANGE = 2000..2100
