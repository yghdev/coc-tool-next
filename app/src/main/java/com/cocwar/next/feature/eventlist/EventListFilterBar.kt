package com.cocwar.next.feature.eventlist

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
 * 列表筛选条：类型 Tab + 月份按钮（PRD FR-2.2）。
 *
 * 类型互斥、默认部落战；月份按钮只负责打开选择弹层，**不会自动跳到有数据的月份**。
 * 月份弹层本身复用 `core/ui/components/MonthPickerDialog`（列表/统计共用同一个交互）。
 */
@Composable
internal fun EventListFilterBar(
    filter: EventListFilter,
    onSelectType: (WarType) -> Unit,
    onOpenMonthPicker: () -> Unit,
) {
    val spacing = LocalSpacing.current
    Column(modifier = Modifier.fillMaxWidth()) {
        TabRow(selectedTabIndex = if (filter.type == WarType.WAR) 0 else 1) {
            Tab(
                selected = filter.type == WarType.WAR,
                onClick = { onSelectType(WarType.WAR) },
                text = { Text(text = stringResource(R.string.eventlist_type_war)) },
            )
            Tab(
                selected = filter.type == WarType.LEAGUE,
                onClick = { onSelectType(WarType.LEAGUE) },
                text = { Text(text = stringResource(R.string.eventlist_type_league)) },
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = spacing.x4, vertical = spacing.x2),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val monthLabel = DateTimeFormat.formatMonth(filter.year, filter.month)
            val monthDescription = stringResource(R.string.eventlist_month_bar_description, monthLabel)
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
    }
}
