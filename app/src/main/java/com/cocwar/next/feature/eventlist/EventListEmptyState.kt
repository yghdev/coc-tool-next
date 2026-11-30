package com.cocwar.next.feature.eventlist

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.List
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.cocwar.next.R
import com.cocwar.next.core.ui.components.EmptyState
import com.cocwar.next.core.ui.components.ErrorState
import com.cocwar.next.core.ui.components.LoadingState
import com.cocwar.next.core.ui.format.DateTimeFormat
import com.cocwar.next.core.ui.theme.LocalSpacing
import com.cocwar.next.domain.model.WarType

/** 首次读取库内数据的加载态；统一复用 [LoadingState]，不再自绘 spinner。 */
@Composable
internal fun EventListLoading() {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        LoadingState(message = stringResource(R.string.eventlist_loading))
    }
}

/**
 * 读取失败态：与空态严格区分（「读不出来」不是「没有数据」），并给出重试。
 */
@Composable
internal fun EventListErrorState(
    message: String,
    onRetry: () -> Unit,
) {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        ErrorState(
            title = stringResource(R.string.eventlist_load_failed),
            message = message,
            onRetry = onRetry,
        )
    }
}

/**
 * 三类空态的中性呈现（PRD FR-2.2 / FR-4.5）：
 * 统一复用 [EmptyState]：56dp 圆底图标 + 说明 + 最多两个引导动作。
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
    val icon = when (emptyState) {
        EventListEmptyState.NoEventsAnywhere -> Icons.Outlined.DateRange
        is EventListEmptyState.NoEventsInMonth -> Icons.Outlined.DateRange
        is EventListEmptyState.NoEventsOfType -> Icons.AutoMirrored.Outlined.List
    }
    val actionLabel = when (emptyState) {
        EventListEmptyState.NoEventsAnywhere ->
            stringResource(R.string.eventlist_empty_action_import)
        is EventListEmptyState.NoEventsInMonth ->
            stringResource(R.string.eventlist_empty_action_switch_month)
        is EventListEmptyState.NoEventsOfType ->
            stringResource(
                R.string.eventlist_empty_action_switch_type,
                typeLabel(otherType(emptyState.type)),
            )
    }
    val onAction = when (emptyState) {
        EventListEmptyState.NoEventsAnywhere -> onImport
        is EventListEmptyState.NoEventsInMonth -> onSwitchMonth
        is EventListEmptyState.NoEventsOfType -> onSwitchType
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = LocalSpacing.current.x7, vertical = LocalSpacing.current.x6),
        contentAlignment = Alignment.Center,
    ) {
        EmptyState(
            title = title,
            description = description,
            icon = icon,
            actionLabel = actionLabel,
            onAction = onAction,
            primaryAction = true,
            secondaryActionLabel = if (emptyState is EventListEmptyState.NoEventsInMonth) {
                stringResource(R.string.eventlist_empty_action_import)
            } else {
                null
            },
            onSecondaryAction = if (emptyState is EventListEmptyState.NoEventsInMonth) onImport else null,
        )
    }
}

@Composable
private fun typeLabel(type: WarType): String = stringResource(
    when (type) {
        WarType.WAR -> R.string.eventlist_type_war
        WarType.LEAGUE -> R.string.eventlist_type_league
    },
)
