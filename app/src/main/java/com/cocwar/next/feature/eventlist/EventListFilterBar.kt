package com.cocwar.next.feature.eventlist

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.cocwar.next.R
import com.cocwar.next.core.ui.format.DateTimeFormat
import com.cocwar.next.domain.model.WarType

/**
 * 筛选条：类型 Tab + 月份按钮（PRD FR-2.2）。
 *
 * 类型互斥、默认部落战；月份按钮只负责打开选择弹层，**不会自动跳到有数据的月份**。
 */
@Composable
internal fun EventListFilterBar(
    filter: EventListFilter,
    onSelectType: (WarType) -> Unit,
    onOpenMonthPicker: () -> Unit,
) {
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
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val monthLabel = DateTimeFormat.formatMonth(filter.year, filter.month)
            val monthDescription = stringResource(R.string.eventlist_month_bar_description, monthLabel)
            OutlinedButton(
                onClick = onOpenMonthPicker,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .semantics { contentDescription = monthDescription },
            ) {
                Text(text = monthLabel)
                Spacer(modifier = Modifier.width(4.dp))
                Icon(
                    imageVector = Icons.Outlined.KeyboardArrowDown,
                    contentDescription = null,
                )
            }
        }
    }
}

/**
 * 月份选择弹层：年份上下翻 + 1–12 网格。
 *
 * 12 个月**全部可选**，空月份不隐藏、不禁用；选中即应用并关闭，不做任何回落修正（PRD FR-2.2 / 6.10）。
 */
@Composable
internal fun EventListMonthPickerDialog(
    initialYear: Int,
    initialMonth: Int,
    onMonthSelected: (year: Int, month: Int) -> Unit,
    onDismiss: () -> Unit,
) {
    var year by remember(initialYear) { mutableIntStateOf(initialYear) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = stringResource(R.string.eventlist_month_picker_title)) },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    IconButton(onClick = { year -= 1 }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowLeft,
                            contentDescription = stringResource(R.string.eventlist_month_picker_previous_year),
                        )
                    }
                    Text(
                        text = stringResource(R.string.eventlist_month_picker_year, year),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    IconButton(onClick = { year += 1 }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                            contentDescription = stringResource(R.string.eventlist_month_picker_next_year),
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                (1..MONTHS_PER_YEAR).chunked(MONTH_COLUMNS).forEach { rowMonths ->
                    Row(modifier = Modifier.fillMaxWidth()) {
                        rowMonths.forEach { month ->
                            EventListMonthCell(
                                month = month,
                                selected = year == initialYear && month == initialMonth,
                                modifier = Modifier.weight(1f),
                                onClick = { onMonthSelected(year, month) },
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.eventlist_month_picker_close))
            }
        },
    )
}

@Composable
private fun EventListMonthCell(
    month: Int,
    selected: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val label = stringResource(R.string.eventlist_month_picker_month, month)
    val cellModifier = modifier
        .heightIn(min = 48.dp)
        .padding(2.dp)
    if (selected) {
        FilledTonalButton(onClick = onClick, modifier = cellModifier) {
            Text(text = label)
        }
    } else {
        TextButton(onClick = onClick, modifier = cellModifier) {
            Text(text = label)
        }
    }
}

private const val MONTHS_PER_YEAR = 12
private const val MONTH_COLUMNS = 3
