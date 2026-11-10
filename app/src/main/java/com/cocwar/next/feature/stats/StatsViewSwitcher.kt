package com.cocwar.next.feature.stats

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import com.cocwar.next.R
import com.cocwar.next.core.ui.theme.LocalCocWarSizes
import com.cocwar.next.core.ui.theme.LocalSpacing
import com.cocwar.next.core.ui.theme.pageHorizontalPadding

/**
 * 统计三视图切换（总览 / 成员数据 / 预警）——这是**视图切换**，不是筛选，
 * 因此留在页面上；类型/月份筛选已收进顶栏「筛选」打开的弹层（[StatsFilterSheet]）。
 */
@Composable
internal fun StatsViewSwitcher(
    selectedTab: StatsTab,
    onSelectTab: (StatsTab) -> Unit,
) {
    val sizes = LocalCocWarSizes.current
    val spacing = LocalSpacing.current
    val horizontalPadding = pageHorizontalPadding(LocalConfiguration.current.screenWidthDp)
    SingleChoiceSegmentedButtonRow(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = sizes.minTouchTarget)
            .padding(horizontal = horizontalPadding, vertical = spacing.x2),
    ) {
        StatsTab.entries.forEachIndexed { index, tab ->
            SegmentedButton(
                selected = tab == selectedTab,
                onClick = { onSelectTab(tab) },
                shape = SegmentedButtonDefaults.itemShape(index, StatsTab.entries.size),
                icon = {},
                label = {
                    Text(
                        text = statsTabLabel(tab),
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                    )
                },
            )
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
