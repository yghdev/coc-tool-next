package com.cocwar.next.feature.eventlist

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.List
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.cocwar.next.core.ui.theme.LocalCocWarSizes
import com.cocwar.next.core.ui.theme.LocalSpacing
import com.cocwar.next.R
import com.cocwar.next.core.ui.format.DateTimeFormat
import com.cocwar.next.domain.model.WarType

/** 首次读取库内数据的加载态；不是错误态，也绝不显示「加载失败」。 */
@Composable
internal fun EventListLoading() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(LocalSpacing.current.x6),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        CircularProgressIndicator()
        Spacer(modifier = Modifier.height(LocalSpacing.current.x4))
        Text(
            text = stringResource(R.string.eventlist_loading),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * 三类空态的中性呈现（PRD FR-2.2 / FR-4.5）：
 * 灰图标 + 说明 + 引导动作，视觉与文案都和「加载失败」区分开。
 */
@Composable
internal fun EventListEmptyStateView(
    emptyState: EventListEmptyState,
    onImport: () -> Unit,
    onSwitchMonth: () -> Unit,
    onSwitchType: () -> Unit,
) {
    val title = when (emptyState) {
        EventListEmptyState.NoEventsAnywhere ->
            stringResource(R.string.eventlist_empty_all_title)
        is EventListEmptyState.NoEventsInMonth ->
            stringResource(
                R.string.eventlist_empty_month_title,
                DateTimeFormat.formatMonth(emptyState.year, emptyState.month),
            )
        is EventListEmptyState.NoEventsOfType ->
            stringResource(R.string.eventlist_empty_type_title)
    }
    val description = when (emptyState) {
        EventListEmptyState.NoEventsAnywhere ->
            stringResource(R.string.eventlist_empty_all_description)
        is EventListEmptyState.NoEventsInMonth ->
            stringResource(R.string.eventlist_empty_month_description)
        is EventListEmptyState.NoEventsOfType ->
            stringResource(R.string.eventlist_empty_type_description)
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = LocalSpacing.current.x7, vertical = LocalSpacing.current.x6),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = when (emptyState) {
                EventListEmptyState.NoEventsAnywhere -> Icons.Outlined.DateRange
                is EventListEmptyState.NoEventsInMonth -> Icons.Outlined.DateRange
                is EventListEmptyState.NoEventsOfType -> Icons.AutoMirrored.Outlined.List
            },
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(LocalCocWarSizes.current.minTouchTarget),
        )
        Spacer(modifier = Modifier.height(LocalSpacing.current.x4))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(LocalSpacing.current.x2))
        Text(
            text = description,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(LocalSpacing.current.x6))
        when (emptyState) {
            EventListEmptyState.NoEventsAnywhere -> {
                Button(onClick = onImport) {
                    Text(text = stringResource(R.string.eventlist_empty_action_import))
                }
            }
            is EventListEmptyState.NoEventsInMonth -> {
                Row(horizontalArrangement = Arrangement.spacedBy(LocalSpacing.current.x3)) {
                    Button(onClick = onSwitchMonth) {
                        Text(text = stringResource(R.string.eventlist_empty_action_switch_month))
                    }
                    OutlinedButton(onClick = onImport) {
                        Text(text = stringResource(R.string.eventlist_empty_action_import))
                    }
                }
            }
            is EventListEmptyState.NoEventsOfType -> {
                Button(onClick = onSwitchType) {
                    Text(
                        text = stringResource(
                            R.string.eventlist_empty_action_switch_type,
                            typeLabel(otherType(emptyState.type)),
                        ),
                    )
                }
            }
        }
    }
}

@Composable
private fun typeLabel(type: WarType): String = stringResource(
    when (type) {
        WarType.WAR -> R.string.eventlist_type_war
        WarType.LEAGUE -> R.string.eventlist_type_league
    },
)
