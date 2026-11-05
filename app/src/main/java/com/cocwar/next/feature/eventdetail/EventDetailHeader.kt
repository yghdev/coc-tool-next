package com.cocwar.next.feature.eventdetail

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.cocwar.next.domain.model.WarEvent
import com.cocwar.next.domain.model.WarType

@Composable
internal fun EventHeaderCard(
    event: WarEvent,
    memberCount: Int,
    onRenameEvent: () -> Unit,
    onEditDate: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(LocalSpacing.current.x4),
            verticalArrangement = Arrangement.spacedBy(LocalSpacing.current.x3),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TypeBadge(type = event.type)
            }
            // 战报名可点击修改（标准名会同步 type / round，由 Repository 负责）。
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = LocalCocWarSizes.current.minTouchTarget)
                    .clickable(onClick = onRenameEvent)
                    .padding(horizontal = LocalSpacing.current.x1),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = event.name,
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    imageVector = Icons.Outlined.Edit,
                    contentDescription = stringResource(R.string.eventdetail_edit_event_name),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            // 日期可点击修改（东八区，PRD 6.10）。
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = LocalCocWarSizes.current.minTouchTarget)
                    .clickable(onClick = onEditDate)
                    .padding(horizontal = LocalSpacing.current.x1),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = DateTimeFormat.formatDate(event.createdAt),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    imageVector = Icons.Outlined.Edit,
                    contentDescription = stringResource(R.string.eventdetail_edit_date),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            HorizontalDivider()
            Row(modifier = Modifier.fillMaxWidth()) {
                HeaderMetric(
                    value = event.clanTotalStars.toString(),
                    label = stringResource(R.string.eventdetail_header_total_stars),
                    modifier = Modifier.weight(1f),
                )
                HeaderMetric(
                    value = event.clanTotalDestruction,
                    label = stringResource(R.string.eventdetail_header_total_destruction),
                    modifier = Modifier.weight(1f),
                )
                HeaderMetric(
                    value = memberCount.toString(),
                    label = stringResource(R.string.eventdetail_header_member_count),
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun HeaderMetric(
    value: String,
    label: String,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        Text(text = value, style = MaterialTheme.typography.titleMedium)
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun TypeBadge(type: WarType) {
    val label = when (type) {
        WarType.WAR -> stringResource(R.string.eventdetail_type_war)
        WarType.LEAGUE -> stringResource(R.string.eventdetail_type_league)
    }
    Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(horizontal = LocalSpacing.current.x2, vertical = LocalSpacing.current.x1),
        )
    }
}

/** 待确认提示（FR-1.10）：中性底色，不吓人、不隐藏。 */
@Composable
internal fun PendingBanner(
    pendingCount: Int,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceVariant,
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
    ) {
        Text(
            text = stringResource(R.string.eventdetail_pending_banner, pendingCount),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(LocalSpacing.current.x4),
        )
    }
}

@Composable
internal fun LoadingState(contentPadding: PaddingValues) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(contentPadding),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator()
            Spacer(modifier = Modifier.height(LocalSpacing.current.x3))
            Text(
                text = stringResource(R.string.eventdetail_loading),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** 不存在时用中性空态（PRD 空态原则：不出现「加载失败」）。 */
@Composable
internal fun NotFoundState(
    contentPadding: PaddingValues,
    onNavigateBack: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(contentPadding)
            .padding(LocalSpacing.current.x6),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = stringResource(R.string.eventdetail_not_found),
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(LocalSpacing.current.x2))
            Text(
                text = stringResource(R.string.eventdetail_not_found_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(LocalSpacing.current.x4))
            TextButton(onClick = onNavigateBack) {
                Text(stringResource(R.string.eventdetail_back))
            }
        }
    }
}
