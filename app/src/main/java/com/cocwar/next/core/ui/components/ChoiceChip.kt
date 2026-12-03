package com.cocwar.next.core.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import com.cocwar.next.core.ui.theme.LocalCocWarColors
import com.cocwar.next.core.ui.theme.LocalCocWarMotion
import com.cocwar.next.core.ui.theme.LocalCocWarShapes
import com.cocwar.next.core.ui.theme.LocalCocWarSizes
import com.cocwar.next.core.ui.theme.LocalSpacing

/**
 * 单选胶囊（UI-DESIGN-SPEC v3.0 §8）。
 *
 * - 视觉高度 36dp，触控高度仍为 48dp：筛选条不再被 48dp 药丸撑高；
 * - 选中 = 浅玉容器 + 墨玉文字 + 1px 墨玉描边；未选中 = 白底 + 可见 border；
 * - 160ms 颜色过渡 + 0.98 按压缩放，替代整块墨黑填充的沉重感；
 * - 按下反馈只发生在胶囊内（内层换 surfaceSecondary），不使用 48dp 触控盒的矩形 ripple。
 * 用于所有同一时刻只选一个的胶囊：类型切换、月份入口、筛选条件。
 */
@Composable
fun ChoiceChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val colors = LocalCocWarColors.current
    val shapes = LocalCocWarShapes.current
    val sizes = LocalCocWarSizes.current
    val spacing = LocalSpacing.current
    val motion = LocalCocWarMotion.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val backgroundColor by animateColorAsState(
        targetValue = when {
            // 禁用项必须看起来不可点：与可选态拉开面差，而不是只关掉点击。
            !enabled -> colors.surfaceSecondary
            selected -> colors.accentContainer
            pressed -> colors.surfaceSecondary
            else -> MaterialTheme.colorScheme.surface
        },
        animationSpec = tween(motion.state, easing = motion.enterEasing),
        label = "chip-background",
    )
    val contentColor by animateColorAsState(
        targetValue = when {
            !enabled -> colors.textTertiary
            selected -> colors.onAccentContainer
            else -> colors.textSecondary
        },
        animationSpec = tween(motion.state, easing = motion.enterEasing),
        label = "chip-content",
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected && enabled) colors.accent else colors.border,
        animationSpec = tween(motion.state, easing = motion.enterEasing),
        label = "chip-border",
    )
    Box(
        modifier = modifier
            .heightIn(min = sizes.minTouchTarget)
            .selectable(
                selected = selected,
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                role = Role.RadioButton,
                onClick = onClick,
            )
            .pressScale(interactionSource),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .heightIn(min = sizes.chipVisualHeight)
                .clip(shapes.tag)
                .background(backgroundColor)
                .border(sizes.borderWidth, borderColor, shapes.tag)
                .padding(horizontal = spacing.x3, vertical = spacing.x2),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = contentColor,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
