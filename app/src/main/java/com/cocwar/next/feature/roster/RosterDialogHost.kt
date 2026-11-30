package com.cocwar.next.feature.roster

import androidx.compose.runtime.Composable

/**
 * 花名册页的弹层宿主（从 RosterScreen 拆出以控制单文件行数）。
 *
 * 所有弹层都由 [RosterUiState.Content] 的派生状态驱动。
 */
@Composable
internal fun RosterDialogHost(
    content: RosterUiState.Content,
    actions: RosterActions,
    screenshotState: RosterScreenshotUiState = RosterScreenshotUiState(),
) {
    content.addDialog?.let { dialog ->
        RosterAddMembersDialog(
            state = dialog,
            onTextChange = actions.onAddTextChange,
            onConfirm = actions.onConfirmAdd,
            onDismiss = actions.onDismissAdd,
        )
    }
    content.rolePicker?.let { picker ->
        RosterRolePickerDialog(
            state = picker,
            onSelectRole = actions.onSelectRole,
            onDismiss = actions.onDismissRolePicker,
        )
    }
    content.removeConfirm?.let { confirm ->
        RosterRemoveConfirmDialog(
            state = confirm,
            onConfirm = actions.onConfirmRemove,
            onDismiss = actions.onDismissRemove,
        )
    }
    content.batchUpdate?.let { batch ->
        RosterBatchUpdateDialog(
            state = batch,
            onTextChange = actions.onBatchTextChange,
            onPreview = actions.onPreviewBatch,
            onApply = actions.onApplyBatch,
            onBackToEdit = actions.onBatchBackToEdit,
            onDismiss = actions.onDismissBatchUpdate,
            screenshotState = screenshotState,
            onPickScreenshots = actions.onOpenScreenshotPicker,
            onReturnDecision = actions.onBatchReturnDecision,
            onEditEntry = actions.onBatchEditEntry,
            onOpenTrace = actions.onOpenTraceBatchTrace,
        )
    }
    if (screenshotState.pickerVisible) {
        RosterScreenshotPickerDialog(
            state = screenshotState,
            onSelect = actions.onSelectScreenshotBatch,
            onDismiss = actions.onDismissScreenshotPicker,
        )
    }
}
