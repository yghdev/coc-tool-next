package com.cocwar.next.core.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import com.cocwar.next.core.ui.theme.LocalCocWarColors
import com.cocwar.next.core.ui.theme.LocalCocWarShapes
import com.cocwar.next.core.ui.theme.LocalCocWarSizes
import com.cocwar.next.core.ui.theme.LocalSpacing

/**
 * 错误状态（UI-DESIGN-SPEC 9「Error」）。
 *
 * 与 [EmptyState] 的视觉区分（避免用户把「没数据」误读成「坏了」）：
 * - 图标容器用错误容器色 [com.cocwar.next.core.ui.theme.CocWarColors.errorContainer]；
 * - 图标与标题用错误语义色 [com.cocwar.next.core.ui.theme.CocWarColors.error]；
 * - 空态标题用正文主色、图标用辅助灰色。
 *
 * 错误信息必须具体、可读：调用方不得只传「发生错误」，应说明失败对象与可能原因
 * （如「备份文件缺少 events.csv，无法导入」）。
 * 尽量提供 [onRetry] 恢复操作，让用户不必退出页面重来。
 *
 * @param message 具体错误原因与影响的说明
 * @param title 错误标题，默认「加载失败」
 * @param icon 语义图标，默认警告图标；纯装饰（语义由标题与说明承担）
 * @param retryLabel 重试按钮文案
 * @param onRetry 非空时显示重试按钮（[SecondaryButton]）
 */
@Composable
fun ErrorState(
    message: String,
    modifier: Modifier = Modifier,
    title: String = "加载失败",
    icon: ImageVector = Icons.Outlined.Warning,
    retryLabel: String = "重试",
    onRetry: (() -> Unit)? = null,
) {
    val colors = LocalCocWarColors.current
    val spacing = LocalSpacing.current
    val sizes = LocalCocWarSizes.current

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(spacing.x3),
    ) {
        Box(
            modifier = Modifier
                .size(sizes.stateIconSize)
                .background(
                    color = colors.errorContainer,
                    shape = LocalCocWarShapes.current.circle,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                // 装饰性图标：错误语义由标题与说明文本承担，避免读屏重复播报。
                contentDescription = null,
                modifier = Modifier.size(sizes.iconLarge),
                tint = colors.error,
            )
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = colors.error,
            textAlign = TextAlign.Center,
        )
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textSecondary,
            textAlign = TextAlign.Center,
        )
        if (onRetry != null) {
            SecondaryButton(
                text = retryLabel,
                onClick = onRetry,
            )
        }
    }
}
