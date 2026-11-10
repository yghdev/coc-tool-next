package com.cocwar.next.feature.eventlist

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import com.cocwar.next.R
import com.cocwar.next.core.ui.components.FilterSheet
import com.cocwar.next.core.ui.format.DateTimeFormat
import com.cocwar.next.core.ui.theme.LocalCocWarShapes
import com.cocwar.next.core.ui.theme.LocalCocWarSizes
import com.cocwar.next.core.ui.theme.LocalSpacing
import com.cocwar.next.domain.model.WarType

/**
 * 战报列表的筛选弹层（PRD FR-2.2）：类型 + 月份。
 *
 * 2026-11-08 用户决定：筛选不再常驻页面顶部，收进顶栏「筛选」按钮打开的弹层；
 * 类型互斥、默认部落战；月份胶囊只负责打开共享 MonthPickerDialog，
 * **不会自动跳到有数据的月份**（PRD 6.10）。
 */
@Composable
internal fun EventListFilterSheet(
    filter: EventListFilter,
    onSelectType: (WarType) -> Unit,
    onOpenMonthPicker: () -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit,
) {
    FilterSheet(
        title = stringResource(R.string.filter_sheet_title),
        resetLabel = stringResource(R.string.filter_reset),
        doneLabel = stringResource(R.string.filter_done),
        onReset = onReset,
        onDismiss = onDismiss,
    ) {
        FilterSection(title = stringResource(R.string.filter_type_label)) {
            Row(horizontalArrangement = Arrangement.spacedBy(LocalSpacing.current.x2)) {
                WarTypeChip(
                    label = stringResource(R.string.eventlist_type_war),
                    selected = filter.type == WarType.WAR,
                    onClick = { onSelectType(WarType.WAR) },
                )
                WarTypeChip(
                    label = stringResource(R.string.eventlist_type_league),
                    selected = filter.type == WarType.LEAGUE,
                    onClick = { onSelectType(WarType.LEAGUE) },
                )
            }
        }
        FilterSection(title = stringResource(R.string.filter_month_label)) {
            MonthChip(
                year = filter.year,
                month = filter.month,
                onOpenMonthPicker = onOpenMonthPicker,
            )
        }
    }
}

/** 一个筛选项：小标题 + 一行控件（竖排，弹层里比横排更好扫读）。 */
@Composable
private fun FilterSection(title: String, content: @Composable () -> Unit) {
    val spacing = LocalSpacing.current
    androidx.compose.foundation.layout.Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(spacing.x2),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        content()
    }
}

/** 类型胶囊：选中态用强调色容器，未选中只用描边（同一时刻只有一个选中）。 */
@Composable
private fun WarTypeChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                softWrap = false,
            )
        },
        shape = LocalCocWarShapes.current.tag,
        modifier = Modifier.heightIn(min = LocalCocWarSizes.current.minTouchTarget),
    )
}

/** 月份胶囊：只负责打开共享 `MonthPickerDialog`，不代用户猜「有数据的月份」。 */
@Composable
private fun MonthChip(
    year: Int,
    month: Int,
    onOpenMonthPicker: () -> Unit,
) {
    // 大字号（fontScale > 1.15）或窄屏（<360dp）降级为紧凑月份（P0 复查项 + LA-05）。
    val monthLabel = if (LocalDensity.current.fontScale > 1.15f ||
        LocalConfiguration.current.screenWidthDp < 360
    ) {
        DateTimeFormat.formatMonthCompact(year, month)
    } else {
        DateTimeFormat.formatMonth(year, month)
    }
    val monthDescription = stringResource(
        R.string.eventlist_month_bar_description,
        DateTimeFormat.formatMonth(year, month),
    )
    AssistChip(
        onClick = onOpenMonthPicker,
        label = {
            Text(
                text = monthLabel,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
        },
        shape = LocalCocWarShapes.current.tag,
        modifier = Modifier
            .heightIn(min = LocalCocWarSizes.current.minTouchTarget)
            .semantics { contentDescription = monthDescription },
    )
}
