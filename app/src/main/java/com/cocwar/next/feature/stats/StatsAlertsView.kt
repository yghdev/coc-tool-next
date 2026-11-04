package com.cocwar.next.feature.stats

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import com.cocwar.next.R
import com.cocwar.next.core.ui.components.SectionHeader
import com.cocwar.next.core.ui.components.StatusChip
import com.cocwar.next.core.ui.components.StatusTone
import com.cocwar.next.core.ui.theme.LocalCocWarColors
import com.cocwar.next.core.ui.theme.LocalCocWarShapes
import com.cocwar.next.core.ui.theme.LocalSpacing
import com.cocwar.next.core.ui.theme.pageHorizontalPadding
import com.cocwar.next.domain.rule.stats.AlertMemberStats

/**
 * 预警视图（PRD FR-4.4）：范围内容与但一次都没出刀的在册成员。
 *
 * 名单与排序（空刀场次数 ↓、同值按排名/名字升序）由 domain 决定；
 * 0 条时空态是「中性完成态」（绿色 CheckCircle + 文字），不只用红色表达异常。
 */
@Composable
internal fun StatsAlertsView(alerts: List<AlertMemberStats>) {
    val spacing = LocalSpacing.current
    val configuration = LocalConfiguration.current
    val horizontalPadding = pageHorizontalPadding(configuration.screenWidthDp)
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = horizontalPadding,
            end = horizontalPadding,
            top = spacing.x4,
            bottom = spacing.x7,
        ),
        verticalArrangement = Arrangement.spacedBy(spacing.x3),
    ) {
        item(key = "section") {
            SectionHeader(
                title = stringResource(R.string.stats_alerts_section_title),
                subtitle = stringResource(R.string.stats_alerts_section_subtitle),
            )
        }
        items(items = alerts, key = { it.memberId }) { alert ->
            AlertRow(alert = alert)
        }
    }
}

@Composable
private fun AlertRow(alert: AlertMemberStats) {
    val spacing = LocalSpacing.current
    val shapes = LocalCocWarShapes.current
    val colors = LocalCocWarColors.current
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = shapes.card,
        color = MaterialTheme.colorScheme.surface,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(spacing.x4),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = alert.displayName,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = stringResource(R.string.stats_alerts_participated, alert.participatedCount),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                )
            }
            StatusChip(
                label = stringResource(R.string.stats_alerts_missed, alert.missedCount),
                tone = StatusTone.Danger,
            )
        }
    }
}
