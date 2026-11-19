package com.cocwar.next.core.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.cocwar.next.core.ui.theme.LocalCocWarColors
import com.cocwar.next.core.ui.theme.LocalSpacing

/**
 * 模块标题（UI-DESIGN-SPEC 8 / 4.2 页面结构）。
 *
 * 用于「核心信息区 / 内容列表 / 统计区域」之间的层级分隔；
 * v3.0 起标题降为 labelLarge / textSecondary（分组退后、内容前进），副标题 bodySmall，不使用装饰线。
 *
 * @param action 右侧可选操作（如「查看全部」），由页面传入；组件不内置按钮
 */
@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    action: (@Composable () -> Unit)? = null,
) {
    val spacing = LocalSpacing.current
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(spacing.x1),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                color = LocalCocWarColors.current.textSecondary,
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = LocalCocWarColors.current.textSecondary,
                )
            }
        }
        if (action != null) {
            action()
        }
    }
}
