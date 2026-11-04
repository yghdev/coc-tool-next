package com.cocwar.next.core.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextOverflow
import com.cocwar.next.core.ui.theme.CocWarNumericStyles
import com.cocwar.next.core.ui.theme.LocalCocWarColors
import com.cocwar.next.core.ui.theme.LocalSpacing

/** 统计项数值语义色（UI-DESIGN-SPEC 2.2 规则 3/4/5）。 */
enum class StatTone {
    Default,
    Positive,
    Warning,
    Danger,
}

/**
 * 统计数字单元（UI-DESIGN-SPEC 8 / 3.3）。
 *
 * 统一处理「标签 + 大数字 + 单位 + 说明」的层级：
 * 数字使用等宽数字 Token，标签 bodySmall、单位与数字留白，
 * 避免各页面自行拼字号与颜色。
 *
 * @param emphasis true 时使用 Headline Large（重点模块），否则 Title Large
 * @param caption 统计口径说明（如「有效贡献」「已使用进攻」），必须能区分口径时使用
 */
@Composable
fun StatItem(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    unit: String? = null,
    caption: String? = null,
    emphasis: Boolean = false,
    tone: StatTone = StatTone.Default,
) {
    val colors = LocalCocWarColors.current
    val spacing = LocalSpacing.current
    val valueStyle = if (emphasis) CocWarNumericStyles.headline else CocWarNumericStyles.title
    val valueColor = tone.valueColor(colors, MaterialTheme.colorScheme.onSurface)
    val description = buildString {
        append(label)
        append("：")
        append(value)
        if (unit != null) append(unit)
        if (caption != null) {
            append("，")
            append(caption)
        }
    }
    Column(
        modifier = modifier.clearAndSetSemantics { contentDescription = description },
        verticalArrangement = Arrangement.spacedBy(spacing.x1),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary,
        )
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                text = value,
                style = valueStyle,
                color = valueColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (unit != null) {
                Spacer(modifier = Modifier.width(spacing.x1))
                Text(
                    text = unit,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                )
            }
        }
        if (caption != null) {
            Text(
                text = caption,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textTertiary,
            )
        }
    }
}

private fun StatTone.valueColor(colors: com.cocwar.next.core.ui.theme.CocWarColors, fallback: Color): Color =
    when (this) {
        StatTone.Default -> fallback
        StatTone.Positive -> colors.success
        StatTone.Warning -> colors.warning
        StatTone.Danger -> colors.error
    }
