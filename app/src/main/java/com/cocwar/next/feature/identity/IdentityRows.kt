package com.cocwar.next.feature.identity

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import com.cocwar.next.core.ui.theme.LocalCocWarColors
import com.cocwar.next.core.ui.theme.LocalCocWarShapes
import com.cocwar.next.core.ui.theme.LocalCocWarSizes
import com.cocwar.next.core.ui.theme.LocalSpacing

/**
 * 成员身份页的标准列表行（UI-DESIGN-SPEC v2.0 §4.1.1）。
 *
 * 身份四类列表都是**无卡行 + 1px 分隔线**（不是每项一张卡）：
 * - 行高走 Token：单行 56 / 双行 72；
 * - 左侧 32dp 图标容器，或调用方传入的勾选框（待确认批量选择）；
 * - 右侧只放一个状态 chip / 溢出菜单，批量动作统一沉到页面底部。
 *
 * @param icon 左侧语义图标；与 [leading] 二选一，[leading] 优先
 * @param secondary 副文案（`bodySmall` + `textTertiary`）
 * @param onClick 整行点击
 * @param showChevron 是否显示右侧 chevron（导航/进入确认语义）
 */
@Composable
internal fun IdentityListRow(
    title: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    secondary: String? = null,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    showChevron: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    val colors = LocalCocWarColors.current
    val sizes = LocalCocWarSizes.current
    val spacing = LocalSpacing.current

    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = if (secondary == null) sizes.rowSingleLine else sizes.rowTwoLine)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(vertical = spacing.x2),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(spacing.x3),
    ) {
        when {
            leading != null -> leading()
            icon != null -> IdentityIconBox(icon = icon)
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(spacing.x1),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (secondary != null) {
                Text(
                    text = secondary,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textTertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        trailing?.invoke()
        if (showChevron) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = colors.textTertiary,
                modifier = Modifier.size(sizes.iconMedium),
            )
        }
    }
}

/** 行首 32dp 图标容器：`surfaceSecondary` 填充 + `inset` 圆角。 */
@Composable
internal fun IdentityIconBox(
    icon: ImageVector,
    modifier: Modifier = Modifier,
) {
    val colors = LocalCocWarColors.current
    val sizes = LocalCocWarSizes.current
    val spacing = LocalSpacing.current
    Box(
        modifier = modifier
            .size(spacing.x7)
            .background(color = colors.surfaceSecondary, shape = LocalCocWarShapes.current.inset),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = colors.textSecondary,
            modifier = Modifier.size(sizes.iconSmall),
        )
    }
}
