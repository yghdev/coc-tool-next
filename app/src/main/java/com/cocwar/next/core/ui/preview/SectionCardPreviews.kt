package com.cocwar.next.core.ui.preview

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.cocwar.next.core.ui.components.InsetContainer
import com.cocwar.next.core.ui.components.SectionCard
import com.cocwar.next.core.ui.components.SectionDivider
import com.cocwar.next.core.ui.components.StatItem
import com.cocwar.next.core.ui.components.StatTone
import com.cocwar.next.core.ui.theme.CocWarNumericStyles
import com.cocwar.next.core.ui.theme.LocalCocWarColors
import com.cocwar.next.core.ui.theme.LocalSpacing

/**
 * `SectionCard` / `InsetContainer` 的 Preview（UI-DESIGN-SPEC v2.0 §4.4）。
 *
 * 这两个组件是 v2.0「白卡贴灰底」的唯一合法容器：页面级白卡 + 卡内填充容器，
 * **全项目卡片最多两层**。Preview 里刻意展示「白卡 → 分隔线行 → 内嵌填充容器」
 * 这套结构，方便在浅/深与 320dp 三种条件下检查层级是否还看得见。
 */

@Composable
private fun SectionCardSample() {
    val spacing = LocalSpacing.current
    val colors = LocalCocWarColors.current

    Column(verticalArrangement = Arrangement.spacedBy(spacing.x3)) {
        SectionCard(
            title = "本月概况",
            trailing = {
                TextButton(onClick = {}) { Text(text = "全部") }
            },
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                StatItem(label = "已录场次", value = "3", tone = StatTone.Default)
                StatItem(label = "总星数", value = "78", tone = StatTone.Positive)
                StatItem(label = "待处理", value = "2", tone = StatTone.Warning)
            }
            SectionDivider(modifier = Modifier.padding(vertical = spacing.x3))
            Text(
                text = "有效贡献 68 · 原始攻击 78",
                style = CocWarNumericStyles.body,
                color = colors.textTertiary,
            )
        }

        SectionCard(title = "卡内二级分组") {
            Text(
                text = "第二层只用 InsetContainer（填充不描边），不再套一张白卡。",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary,
            )
            InsetContainer(modifier = Modifier.padding(top = spacing.x3)) {
                Text(
                    text = "内嵌容器 · surfaceSecondary 底 + 12dp 圆角",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                )
            }
        }

        SectionCard(contentPadding = PaddingValues()) {
            Text(
                text = "行间分隔线内缩 16dp",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary,
                modifier = Modifier.padding(horizontal = spacing.x4, vertical = spacing.x2),
            )
            SectionDivider(inset = true)
            Text(
                text = "行自带内边距、容器零内边距的列表用 inset = true；页面级分割线保持默认拉满",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textTertiary,
                modifier = Modifier.padding(horizontal = spacing.x4, vertical = spacing.x2),
            )
        }
    }
}

@Preview(name = "SectionCard 浅色", widthDp = 411, heightDp = 720, showBackground = true)
@Composable
private fun SectionCardLightPreview() {
    PreviewScaffold(darkTheme = false) { SectionCardSample() }
}

@Preview(name = "SectionCard 深色", widthDp = 411, heightDp = 720, showBackground = true)
@Composable
private fun SectionCardDarkPreview() {
    PreviewScaffold(darkTheme = true) { SectionCardSample() }
}

@Preview(name = "SectionCard 320dp", widthDp = 320, heightDp = 720, showBackground = true)
@Composable
private fun SectionCardCompactPreview() {
    PreviewScaffold(darkTheme = false) { SectionCardSample() }
}
