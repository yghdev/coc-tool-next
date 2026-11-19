package com.cocwar.next.core.ui.components

import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.cocwar.next.core.ui.theme.LocalCocWarColors
import com.cocwar.next.core.ui.theme.LocalCocWarShapes
import com.cocwar.next.core.ui.theme.LocalCocWarSizes

/**
 * 二次确认弹层（UI-DESIGN-SPEC 9「Destructive」/ 10.4「危险操作」）。
 *
 * 危险操作（删除战报、清空数据、恢复备份、成员合并…）必须先确认。
 * **本组件只负责确认交互与危险语气，不判断危险程度**：
 * 调用方负责用 [title]/[message] 写清「操作对象 + 影响范围 + 是否可撤销」，
 * 例如「删除这场战报？」「将删除 2 名成员记录与 3 次进攻，且不能直接恢复」。
 * 仅靠一个红色按钮不足以阻止误触，文案必须说明影响面（spec 10.4）。
 *
 * 交互语义：
 * - [onDismiss] 同时用于「取消」按钮与外部点击/返回键（保持 Material 3 默认行为）；
 *   需要「危险操作不可由外部点击关闭」的页面应在业务层自行拦截，不放进本组件。
 * - [destructive] 只切换确认按钮语气（错误容器色），不改变业务逻辑；
 * - [confirmEnabled] 为 false 时确认按钮禁用（例如危险操作前的校验未通过）。
 *
 * 触控区域：确认按钮 ≥48dp、取消按钮 ≥48dp。
 */
@Composable
fun ConfirmDialog(
    title: String,
    message: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    dismissLabel: String = "取消",
    destructive: Boolean = false,
    confirmEnabled: Boolean = true,
) {
    val colors = LocalCocWarColors.current
    val sizes = LocalCocWarSizes.current
    val scheme = MaterialTheme.colorScheme

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = modifier,
        containerColor = LocalCocWarColors.current.surfaceElevated,
        titleContentColor = scheme.onSurface,
        textContentColor = colors.textSecondary,
        title = {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                enabled = confirmEnabled,
                modifier = Modifier.heightIn(min = sizes.buttonHeight),
                shape = LocalCocWarShapes.current.button,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (destructive) scheme.error else scheme.secondary,
                    contentColor = if (destructive) scheme.onError else scheme.onSecondary,
                ),
            ) {
                Text(
                    text = confirmLabel,
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = sizes.minTouchTarget),
            ) {
                Text(
                    text = dismissLabel,
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        },
    )
}
