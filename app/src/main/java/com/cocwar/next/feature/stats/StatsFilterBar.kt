package com.cocwar.next.feature.stats

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.cocwar.next.R
import com.cocwar.next.core.ui.format.DateTimeFormat
import com.cocwar.next.core.ui.theme.LocalCocWarSizes
import com.cocwar.next.core.ui.theme.LocalSpacing
import com.cocwar.next.domain.model.WarType

/**
 * 统计页筛选条（PRD FR-4.1）：
 * - 类型 Tab（部落战 / 联赛，切换时由 ViewModel 把视图重置为总览）；
 * - 月份按钮（打开共享 `MonthPickerDialog`，空月份可选、不回落）；
 * - 三视图 Tab（总览 / 成员数据 / 预警）。
 *
 * 本组件只负责展示与回调，不持有筛选状态；月份弹层由页面统一挂载。
 */
@Composable
internal fun StatsFilterBar(
    filter: StatsFilter,
    selectedTab: StatsTab,
    onSelectType: (WarType) -> Unit,
    onSelectTab: (StatsTab) -> Unit,
    onOpenMonthPicker: () -> Unit,
) {
    val spacing = LocalSpacing.current
    Column(modifier = Modifier.fillMaxWidth()) {
        TabRow(selectedTabIndex = if (filter.type == WarType.WAR) 0 else 1) {
            Tab(
                selected = filter.type == WarType.WAR,
                onClick = { onSelectType(WarType.WAR) },
                text = { Text(text = stringResource(R.string.stats_type_war)) },
            )
            Tab(
                selected = filter.type == WarType.LEAGUE,
                onClick = { onSelectType(WarType.LEAGUE) },
                text = { Text(text = stringResource(R.string.stats_type_league)) },
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = spacing.x4, vertical = spacing.x2),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val monthLabel = DateTimeFormat.formatMonth(filter.year, filter.month)
            val monthDescription = stringResource(R.string.stats_month_bar_description, monthLabel)
            OutlinedButton(
                onClick = onOpenMonthPicker,
                modifier = Modifier
                    .heightIn(min = LocalCocWarSizes.current.minTouchTarget)
                    .semantics { contentDescription = monthDescription },
            ) {
                Text(text = monthLabel)
                Spacer(modifier = Modifier.width(spacing.x1))
                Icon(
                    imageVector = Icons.Outlined.KeyboardArrowDown,
                    contentDescription = null,
                )
            }
        }
        TabRow(selectedTabIndex = selectedTab.ordinal) {
            StatsTab.entries.forEach { tab ->
                Tab(
                    selected = tab == selectedTab,
                    onClick = { onSelectTab(tab) },
                    text = { Text(text = statsTabLabel(tab)) },
                )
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
