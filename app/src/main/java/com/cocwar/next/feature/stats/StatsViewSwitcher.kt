package com.cocwar.next.feature.stats

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import com.cocwar.next.R
import com.cocwar.next.core.ui.components.pressScale
import com.cocwar.next.core.ui.theme.LocalCocWarColors
import com.cocwar.next.core.ui.theme.LocalCocWarShapes
import com.cocwar.next.core.ui.theme.LocalCocWarSizes
import com.cocwar.next.core.ui.theme.LocalSpacing
import com.cocwar.next.core.ui.theme.pageHorizontalPadding

/**
 * 统计三视图切换（总览 / 成员数据 / 预警）——这是**视图切换**，不是筛选，
 * 因此留在页面上；类型/月份筛选已收进顶栏「筛选」打开的弹层（[StatsFilterSheet]）。
 *
 * v3.0：改成轻量轨道——选中段是白底 + 1px 描边 + 主文字，不再用整块墨黑填充。
 * 轨道视觉高 40dp，外层点击区 48dp；三段等宽，避免文字长度造成跳动。
 */
@Composable
internal fun StatsViewSwitcher(
    selectedTab: StatsTab,
    onSelectTab: (StatsTab) -> Unit,
) {
    val spacing = LocalSpacing.current
    val sizes = LocalCocWarSizes.current
    val shapes = LocalCocWarShapes.current
    val colors = LocalCocWarColors.current
    val horizontalPadding = pageHorizontalPadding(LocalConfiguration.current.screenWidthDp)
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPadding, vertical = spacing.x2),
        shape = shapes.tag,
        color = colors.surfaceSecondary,
    ) {
        Row(
            modifier = Modifier
                .padding(spacing.x1)
                .height(spacing.x8),
        ) {
            StatsTab.entries.forEach { tab ->
                val selected = tab == selectedTab
                val interactionSource = remember { MutableInteractionSource() }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(shapes.tag)
                        .then(
                            if (selected) {
                                Modifier
                                    .background(MaterialTheme.colorScheme.surface)
                                    .border(sizes.borderWidth, colors.border, shapes.tag)
                            } else {
                                Modifier
                            },
                        )
                        .selectable(
                            selected = selected,
                            interactionSource = interactionSource,
                            indication = null,
                            role = Role.Tab,
                            onClick = { onSelectTab(tab) },
                        )
                        .pressScale(interactionSource),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = statsTabLabel(tab),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (selected) colors.textPrimary else colors.textSecondary,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun statsTabLabel(tab: StatsTab): String = stringResource(
    when (tab) {
        StatsTab.OVERVIEW -> R.string.stats_tab_overview
        StatsTab.MEMBERS -> R.string.stats_tab_members
        StatsTab.ALERTS -> R.string.stats_tab_alerts
    },
)
