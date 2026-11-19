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
 * 层级（v3.2）：标签 [MaterialTheme.typography.bodySmall] + 第三档灰，
 * 数字 [CocWarNumericStyles.title]（等宽）+ 第一档灰；标签与值都**左对齐**，
 * 四格/三格等宽，扫读时从每格左缘起读，避免右对齐造成的参差。
 *
 * 值不带单位（单位已在标签里）：数字列更窄，字体放大到 150% 仍放得下。
 *
 * 可访问性：整格合并成一个语义节点，读屏只念一次「总星数：78」。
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
        horizontalAlignment = Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(spacing.x1),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Start,
        )
        Text(
            text = value,
            style = CocWarNumericStyles.title,
            color = colors.textPrimary,
            maxLines = 1,
            softWrap = false,
            textAlign = TextAlign.Start,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
