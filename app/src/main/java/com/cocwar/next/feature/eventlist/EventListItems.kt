package com.cocwar.next.feature.eventlist

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cocwar.next.R
import com.cocwar.next.core.ui.format.DateTimeFormat
import com.cocwar.next.core.ui.theme.LocalCocWarSizes
import com.cocwar.next.core.ui.theme.LocalSpacing
import com.cocwar.next.domain.model.WarType
import com.cocwar.next.domain.rule.naming.WarNameFormatter

/**
 * 当前筛选的列表（PRD FR-2.1 / FR-5.1）：
 * 联赛先按月分组头（可点击进入赛季视图），再由 `createdAt` 倒序的行组成。
 */
@Composable
internal fun EventListRows(
    items: List<EventListItem>,
    leagueGroup: EventListLeagueGroup?,
    onOpenDetail: (String) -> Unit,
    onRequestDelete: (EventListItem) -> Unit,
    onOpenSeason: (year: Int, month: Int) -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(vertical = 8.dp),
    ) {
        leagueGroup?.let { group ->
            item(key = "league-group") {
                EventListLeagueHeader(
                    group = group,
                    onOpenSeason = { onOpenSeason(group.year, group.month) },
                )
            }
        }
        items(items = items, key = { item -> item.event.id }) { item ->
            EventListRow(
                item = item,
                onClick = { onOpenDetail(item.event.id) },
                onDelete = { onRequestDelete(item) },
            )
        }
    }
}

/**
 * 联赛按月分组头：`YYYY年M月 · 联赛（已录 N / 7 场）`，点击进入该月赛季视图（PRD FR-5.1）。
 *
 * 触控区域 ≥48dp，语义角色为 Button；读屏描述包含「YYYY年M月」与「赛季」，不只靠视觉暗示。
 */
@Composable
private fun EventListLeagueHeader(
    group: EventListLeagueGroup,
    onOpenSeason: () -> Unit,
) {
    val spacing = LocalSpacing.current
    val sizes = LocalCocWarSizes.current
    val monthLabel = DateTimeFormat.formatMonth(group.year, group.month)
    val openDescription = stringResource(R.string.eventlist_league_group_open, monthLabel)
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = spacing.x4, vertical = spacing.x2)
            .heightIn(min = sizes.minTouchTarget)
            .clickable(role = Role.Button, onClick = onOpenSeason)
            .semantics { contentDescription = openDescription },
        shape = MaterialTheme.shapes.small,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = spacing.x3, vertical = spacing.x2),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(
                    R.string.eventlist_league_group_header,
                    monthLabel,
                    group.recordedCount,
                ),
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.weight(1f),
            )
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                contentDescription = null,
            )
        }
    }
}

/**
 * 列表行：战报名（标准名转「第 X 场」）、类型徽标、日期、总星数、成员数、示例角标，
 * 行尾删除按钮（触控区 48dp，PRD 8.7）。
 */
@Composable
private fun EventListRow(
    item: EventListItem,
    onClick: () -> Unit,
    onDelete: () -> Unit,
) {
    val event = item.event
    val displayName = WarNameFormatter.displayName(event.name)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 72.dp)
            .clickable(onClick = onClick)
            .padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = displayName,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.width(8.dp))
                EventListTypeBadge(type = event.type)
                if (event.isSample) {
                    Spacer(modifier = Modifier.width(4.dp))
                    EventListSampleBadge()
                }
            }
            Spacer(modifier = Modifier.size(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = DateTimeFormat.formatDate(event.createdAt),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                EventListRowSeparator()
                Text(
                    text = stringResource(R.string.eventlist_row_stars, event.clanTotalStars),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                EventListRowSeparator()
                Text(
                    text = item.memberCount?.let { count ->
                        stringResource(R.string.eventlist_row_members, count)
                    } ?: stringResource(R.string.eventlist_row_members_unknown),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        IconButton(
            onClick = onDelete,
            modifier = Modifier.size(48.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.Delete,
                contentDescription = stringResource(R.string.eventlist_delete_description, displayName),
            )
        }
    }
}

@Composable
private fun EventListRowSeparator() {
    Text(
        text = stringResource(R.string.eventlist_row_separator),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun EventListTypeBadge(type: WarType) {
    val label = stringResource(
        when (type) {
            WarType.WAR -> R.string.eventlist_type_war
            WarType.LEAGUE -> R.string.eventlist_type_league
        },
    )
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        shape = MaterialTheme.shapes.extraSmall,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}

@Composable
private fun EventListSampleBadge() {
    Surface(
        color = MaterialTheme.colorScheme.tertiaryContainer,
        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
        shape = MaterialTheme.shapes.extraSmall,
    ) {
        Text(
            text = stringResource(R.string.eventlist_badge_sample),
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}
