package com.cocwar.next.feature.stats

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import com.cocwar.next.R
import com.cocwar.next.core.ui.components.SectionCard
import com.cocwar.next.core.ui.components.SectionDivider
import com.cocwar.next.core.ui.components.SectionHeader
import com.cocwar.next.core.ui.components.StatusChip
import com.cocwar.next.core.ui.components.StatusTone
import com.cocwar.next.core.ui.theme.LocalCocWarColors
import com.cocwar.next.core.ui.theme.LocalCocWarSizes
import com.cocwar.next.core.ui.theme.LocalSpacing
import com.cocwar.next.core.ui.theme.pageHorizontalPadding
import com.cocwar.next.domain.rule.stats.AlertMemberStats

/**
 * 预警视图（PRD FR-4.4）：范围内容与但一次都没出刀的在册成员。
 *
 * 名单与排序（空刀场次数 ↓、同值按排名/名字升序）由 domain 决定。
 * 版面 v2.0：区块标题 + 一张白卡 + 无卡行 + 1px 分隔线（最后一行不画）；
 * 只有「空刀场次」这一处用语义 `errorContainer` 胶囊，其余文字全是中性灰，不整屏红。
 */
@Composable
internal fun StatsAlertsView(alerts: List<AlertMemberStats>) {
    val spacing = LocalSpacing.current
    val horizontalPadding = pageHorizontalPadding(LocalConfiguration.current.screenWidthDp)
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = horizontalPadding,
            end = horizontalPadding,
            top = spacing.x4,
            bottom = spacing.x7,
        ),
        verticalArrangement = Arrangement.spacedBy(spacing.x2),
    ) {
        item(key = "section") {
            SectionHeader(
                title = stringResource(R.string.stats_alerts_section_title),
                subtitle = stringResource(R.string.stats_alerts_section_subtitle),
            )
        }
        item(key = "alerts") { AlertListCard(alerts = alerts) }
    }
}

/** 预警白卡：行间 1px 分隔线，最后一行不画。 */
@Composable
private fun AlertListCard(
    alerts: List<AlertMemberStats>,
    modifier: Modifier = Modifier,
) {
    SectionCard(modifier = modifier) {
        if (alerts.isEmpty()) return@SectionCard
        alerts.forEachIndexed { index, alert ->
            AlertRow(alert = alert)
            if (index != alerts.lastIndex) SectionDivider()
        }
    }
}

/** 预警行：姓名（单行省略）+ 参战场次（第三档灰）+ 空刀场次胶囊（语义 errorContainer）。 */
@Composable
private fun AlertRow(
    alert: AlertMemberStats,
    modifier: Modifier = Modifier,
) {
    val spacing = LocalSpacing.current
    val sizes = LocalCocWarSizes.current
    val colors = LocalCocWarColors.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = sizes.rowTwoLine)
            .padding(vertical = spacing.x1),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(spacing.x2),
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(spacing.x1),
        ) {
            Text(
                text = alert.displayName,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = stringResource(R.string.stats_alerts_participated, alert.participatedCount),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textTertiary,
                maxLines = 1,
                softWrap = false,
            )
        }
        StatusChip(
            label = stringResource(R.string.stats_alerts_missed, alert.missedCount),
            tone = StatusTone.Danger,
        )
    }
}
