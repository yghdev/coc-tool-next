package com.cocwar.next.feature.backup

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.window.DialogProperties
import com.cocwar.next.R
import com.cocwar.next.core.ui.theme.LocalSpacing

/**
 * 「清空后导入」二次确认（PRD FR-8.2 / 8.8 的隐藏维护动作）。
 *
 * 必须原样输入 [ClearImportUi.CLEAR_CONFIRM_WORD]（「清空」）；弹层同时显示影响面
 * 「本机 N 场战报将被替换」并说明会先自动导出备份、失败即中止。
 */
@Composable
internal fun ClearImportDialog(
    dialog: ClearImportUi,
    localEventCount: Int,
    onTextChange: (String) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val spacing = LocalSpacing.current
    AlertDialog(
        onDismissRequest = onDismiss,
        // 输入型浮层：要手打「清空」才能确认，不能被误触遮罩重置（spec 坑点九）。
        properties = DialogProperties(dismissOnClickOutside = false),
        title = { Text(text = stringResource(R.string.backup_clear_title)) },
        text = {
            Column(modifier = Modifier.imePadding()) {
                Text(
                    text = stringResource(R.string.backup_clear_message, localEventCount),
                    style = MaterialTheme.typography.bodyMedium,
                )
                OutlinedTextField(
                    value = dialog.confirmText,
                    onValueChange = onTextChange,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = spacing.x3),
                    singleLine = true,
                    label = { Text(text = stringResource(R.string.backup_clear_input_label)) },
                    placeholder = { Text(text = stringResource(R.string.backup_clear_hint)) },
                    isError = dialog.confirmText.isNotEmpty() && !dialog.isConfirmed,
                    supportingText = {
                        if (dialog.confirmText.isNotEmpty() && !dialog.isConfirmed) {
                            Text(text = stringResource(R.string.backup_clear_required))
                        }
                    },
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                enabled = dialog.isConfirmed,
            ) {
                Text(text = stringResource(R.string.backup_clear_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.backup_cancel))
            }
        },
    )
}
