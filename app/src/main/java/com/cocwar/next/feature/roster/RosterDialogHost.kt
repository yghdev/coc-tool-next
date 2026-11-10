package com.cocwar.next.feature.roster

import androidx.compose.runtime.Composable
import com.cocwar.next.feature.roster.cloud.CloudRosterImportUiState

/**
 * 花名册页的弹层宿主（从 RosterScreen 拆出以控制单文件行数）。
 *
 * 所有弹层都由 [RosterUiState.Content] 的派生状态驱动；批量更新弹层额外接收
 * 云识别状态（M4 收尾）——识别结果仍写回同一个批量输入框。
 */
@Composable
internal fun RosterDialogHost(
    content: RosterUiState.Content,
    actions: RosterActions,
    cloudState: CloudRosterImportUiState,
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
    content.memberDetail?.let { detail ->
        RosterMemberDetailDialog(
            state = detail,
            onDismiss = actions.onDismissMemberDetail,
            onRequestRemove = actions.onRequestRemoveFromDetail,
        )
    }
    content.batchUpdate?.let { batch ->
        RosterBatchUpdateDialog(
            state = batch,
            onTextChange = actions.onBatchTextChange,
            onPreview = actions.onPreviewBatch,
            onApply = actions.onApplyBatch,
            onDismiss = actions.onDismissBatchUpdate,
            cloudState = cloudState,
            onCloudPick = actions.onCloudPickScreenshots,
            onCloudPrivacyConfirm = actions.onCloudPrivacyConfirm,
            onCloudPrivacyCancel = actions.onCloudPrivacyCancel,
            onOpenCloudSettings = actions.onOpenCloudSettings,
            onCloudErrorDismiss = actions.onCloudErrorDismiss,
        )
    }
}
