package com.cocwar.next.feature.cloudsettings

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
 * 设置型分组列表的标准行（UI-DESIGN-SPEC v2.0 §4.1.1 / §4.4）。
 *
 * v2.0 的设置页不再是「一屏一堆卡片」，而是「每组的白卡 + 组内行 + 1px 分隔线」：
 * - 行高走 Token：单行 [com.cocwar.next.core.ui.theme.CocWarSizes.rowSingleLine]、
 *   双行 [com.cocwar.next.core.ui.theme.CocWarSizes.rowTwoLine]；
 * - 左侧 32dp 图标容器（`surfaceSecondary` 填充 + `inset` 圆角），右侧控件或 chevron；
 * - 行间分隔线由调用方用 [com.cocwar.next.core.ui.components.SectionDivider] 插入，
 *   首行与末行不画线。
 *
 * @param icon 左侧语义图标（装饰性，读屏语义由标签承担）
 * @param label 主文案（单行，超长省略）
 * @param secondary 副文案（`bodySmall` + `textTertiary`，非空时行高升到双行档）
 * @param danger 危险动作行：图标与文字改用 error 语义色，不填充整行背景
 * @param onClick 整行点击；非空时右侧自动补 chevron
 * @param trailing 右侧控件槽（状态 chip、开关等），排在 chevron 之前
 */
@Composable
internal fun CloudSettingsRow(
    icon: ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    secondary: String? = null,
    danger: Boolean = false,
    onClick: (() -> Unit)? = null,
    showChevron: Boolean = onClick != null,
    trailing: (@Composable () -> Unit)? = null,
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
        CloudSettingsIconBox(icon = icon, danger = danger)
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(spacing.x1),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge,
                color = if (danger) colors.error else MaterialTheme.colorScheme.onSurface,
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

/** 行首 32dp 图标容器：`surfaceSecondary` 填充 + `inset` 圆角，危险行换 errorContainer。 */
@Composable
internal fun CloudSettingsIconBox(
    icon: ImageVector,
    modifier: Modifier = Modifier,
    danger: Boolean = false,
) {
    val colors = LocalCocWarColors.current
    val sizes = LocalCocWarSizes.current
    val spacing = LocalSpacing.current
    Box(
        modifier = modifier
            .size(spacing.x7)
            .background(
                color = if (danger) colors.errorContainer else colors.surfaceSecondary,
                shape = LocalCocWarShapes.current.inset,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (danger) colors.error else colors.textSecondary,
            modifier = Modifier.size(sizes.iconSmall),
        )
    }
}
