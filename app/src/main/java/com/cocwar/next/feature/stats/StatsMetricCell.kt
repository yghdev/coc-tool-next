package com.cocwar.next.feature.stats

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import com.cocwar.next.core.ui.theme.CocWarNumericStyles
import com.cocwar.next.core.ui.theme.LocalCocWarColors
import com.cocwar.next.core.ui.theme.LocalSpacing

/**
 * 统计表格里的一个数字格（总览逐场行 / 成员数据行共用）。
 *
 * 层级按 v2.0「一屏一个焦点」压平：标签 [MaterialTheme.typography.bodySmall] + 第三档灰，
 * 数字 [CocWarNumericStyles.label]（等宽）+ 第二档灰，**右对齐**并与同行其它格子共用等宽列，
 * 因此数字纵向自然成列，且不会因为某个标签变长而错位。
 *
 * 值不带单位（单位已在标签里，例如「总星数」而非「78 星」）：数字列因此更窄，
 * 屏幕字体放大到 150% 仍然放得下，不会被列宽截断。
 *
 * 可访问性：整格合并成一个语义节点（`clearAndSetSemantics`，与 `StatItem` 同一套读法），
 * 读屏只念一次「总星数：78」，也不会让同名字段（如「进攻率」）在语义树里出现两次。
 */
@Composable
internal fun StatsMetricCell(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    val colors = LocalCocWarColors.current
    val spacing = LocalSpacing.current
    val description = buildString {
        append(label)
        append("：")
        append(value)
    }
    Column(
        modifier = modifier.clearAndSetSemantics { contentDescription = description },
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(spacing.x1),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = colors.textTertiary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.End,
        )
        Text(
            text = value,
            style = CocWarNumericStyles.label,
            color = colors.textSecondary,
            maxLines = 1,
            softWrap = false,
            textAlign = TextAlign.End,
            // 极端字号/窄屏下至少给出省略号，不允许静默裁掉数字尾部（LA-08）。
            overflow = TextOverflow.Ellipsis,
        )
    }
}
