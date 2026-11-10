package com.cocwar.next.core.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import com.cocwar.next.core.ui.theme.LocalSpacing
import com.cocwar.next.core.ui.theme.pageHorizontalPadding

/**
 * 通用筛选弹层（底部抽屉）。
 *
 * 2026-11-08 用户决定：筛选控件不再常驻页面顶部（占掉一整条首屏高度），
 * 改为顶栏「筛选」按钮打开本弹层；具体筛选项由调用方通过 [content] 传入，
 * 本组件只负责容器、标题、重置/完成两个动作与统一间距。
 *
 * @param title 弹层标题（如「筛选」）
 * @param onDismiss 关闭（点完成、点遮罩、下滑都走这里）
 * @param resetLabel 重置按钮文案
 * @param doneLabel 完成按钮文案
 * @param onReset 重置筛选条件（恢复页面默认值，不关闭弹层）
 * @param content 具体筛选项
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FilterSheet(
    title: String,
    resetLabel: String,
    doneLabel: String,
    onReset: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val spacing = LocalSpacing.current
    val horizontalPadding = pageHorizontalPadding(LocalConfiguration.current.screenWidthDp)
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = horizontalPadding)
                .padding(bottom = spacing.x4),
            verticalArrangement = Arrangement.spacedBy(spacing.x4),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            content()
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(spacing.x3),
            ) {
                SecondaryButton(
                    text = resetLabel,
                    onClick = onReset,
                    fillMaxWidth = true,
                    modifier = Modifier.weight(1f),
                )
                PrimaryButton(
                    text = doneLabel,
                    onClick = onDismiss,
                    fillMaxWidth = true,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}
