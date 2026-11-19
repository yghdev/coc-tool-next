package com.cocwar.next.core.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import com.cocwar.next.core.ui.theme.LocalCocWarColors
import com.cocwar.next.core.ui.theme.LocalCocWarMotion
import com.cocwar.next.core.ui.theme.LocalCocWarShapes
import com.cocwar.next.core.ui.theme.LocalCocWarSizes
import com.cocwar.next.core.ui.theme.LocalSpacing

/**
 * 两段式模式切换（UI-DESIGN-SPEC v3.0 §8）：一次只在两个互斥模式里选一个。
 *
 * 轨道 surfaceSecondary；选中段白底 + 1px border + 主文字，未选中透明。
 * 视觉高度 36dp、触控 48dp，与 [ChoiceChip] 同一套规则，不再使用整块墨黑填充；
 * 按下只做 0.98 缩放，不画 48dp 触控盒的矩形 ripple。
 * 三段及以上请勿复用本组件（那时应改用页面内分组或筛选弹层）。
 */
@Composable
fun SegmentedModeSwitcher(
    labels: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    require(labels.size == 2) { "分段切换只支持两段：$labels" }
    val spacing = LocalSpacing.current
    val shapes = LocalCocWarShapes.current
    val sizes = LocalCocWarSizes.current
    val colors = LocalCocWarColors.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = shapes.tag,
        color = colors.surfaceSecondary,
    ) {
        Row(
            modifier = Modifier.padding(spacing.x1),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            labels.forEachIndexed { index, label ->
                val selected = index == selectedIndex
                val interactionSource = remember { MutableInteractionSource() }
                val motion = LocalCocWarMotion.current
                val backgroundColor by animateColorAsState(
                    targetValue = if (selected) MaterialTheme.colorScheme.surface else Color.Transparent,
                    animationSpec = tween(motion.state, easing = motion.enterEasing),
                    label = "segment-background-$index",
                )
                val contentColor by animateColorAsState(
                    targetValue = if (selected) MaterialTheme.colorScheme.onSurface else colors.textSecondary,
                    animationSpec = tween(motion.state, easing = motion.enterEasing),
                    label = "segment-content-$index",
                )
                val borderColor by animateColorAsState(
                    targetValue = if (selected) colors.border else Color.Transparent,
                    animationSpec = tween(motion.state, easing = motion.enterEasing),
                    label = "segment-border-$index",
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = sizes.minTouchTarget)
                        .selectable(
                            selected = selected,
                            interactionSource = interactionSource,
                            indication = null,
                            role = Role.RadioButton,
                            onClick = { if (!selected) onSelect(index) },
                        )
                        .pressScale(interactionSource),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = sizes.chipVisualHeight)
                            .clip(shapes.tag)
                            .background(backgroundColor)
                            .border(sizes.borderWidth, borderColor, shapes.tag)
                            .padding(vertical = spacing.x2),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelLarge,
                            color = contentColor,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }
    }
}
