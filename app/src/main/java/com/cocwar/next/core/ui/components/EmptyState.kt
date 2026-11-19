package com.cocwar.next.core.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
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
 * 中性空状态（UI-DESIGN-SPEC 9「Empty」）。
 *
 * 空态不是错误态：用户只是「当前没有数据」，所以视觉必须保持中性——
 * 图标容器用次级表面色 [com.cocwar.next.core.ui.theme.CocWarColors.surfaceSecondary]、
 * 图标用辅助文字色 [com.cocwar.next.core.ui.theme.CocWarColors.textTertiary]，
 * 不使用红色/错误色（错误态请用 [ErrorState]）。
 *
 * 空态必须同时说明「为什么没有数据」与「接下来能做什么」：
 * - [title]：一句话结论（如「还没有战报」）；
 * - [description]：原因与下一步引导（如「导入第一场战报后，这里会显示统计」）；
 * - [actionLabel] + [onAction]：可选的主要引导动作（渲染为 [SecondaryButton]，不抢页面主操作）。
 *
 * 组件自身不填充剩余空间、不设置页面边距，调用方可放进页面任意容器并保持居中。
 *
 * @param icon 语义图标，默认信息图标；纯装饰（读屏语义由标题与说明承担）
 * @param secondaryActionLabel 第二个出路（如「切换月份」旁边的「去导入」）；可为空
 */
@Composable
fun EmptyState(
    title: String,
    description: String,
    modifier: Modifier = Modifier,
    icon: ImageVector = Icons.Outlined.Info,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    /** 主操作用主按钮（墨黑胶囊）：只给「页面唯一出路」的空态用，例如「去导入」。 */
    primaryAction: Boolean = false,
    secondaryActionLabel: String? = null,
    onSecondaryAction: (() -> Unit)? = null,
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
                    color = colors.surfaceSecondary,
                    shape = LocalCocWarShapes.current.circle,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                // 装饰性图标：状态语义由标题与说明文本承担，避免读屏重复播报。
                contentDescription = null,
                modifier = Modifier.size(sizes.iconLarge),
                tint = colors.textTertiary,
            )
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )
        Text(
            text = description,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textSecondary,
            textAlign = TextAlign.Center,
        )
        if (actionLabel != null && onAction != null) {
            if (primaryAction) {
                PrimaryButton(text = actionLabel, onClick = onAction)
            } else {
                SecondaryButton(text = actionLabel, onClick = onAction)
            }
        }
        if (secondaryActionLabel != null && onSecondaryAction != null) {
            SecondaryButton(text = secondaryActionLabel, onClick = onSecondaryAction)
        }
    }
}
