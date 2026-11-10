package com.cocwar.next.feature.stats

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.cocwar.next.R
import com.cocwar.next.core.ui.components.SectionCard
import com.cocwar.next.core.ui.components.SectionDivider
import com.cocwar.next.core.ui.components.SectionHeader
import com.cocwar.next.core.ui.components.StatItem
import com.cocwar.next.core.ui.format.DateTimeFormat
import com.cocwar.next.core.ui.theme.CocWarNumericStyles
import com.cocwar.next.core.ui.theme.LocalCocWarColors
import com.cocwar.next.core.ui.theme.LocalCocWarSizes
import com.cocwar.next.core.ui.theme.LocalSpacing
import com.cocwar.next.core.ui.theme.pageHorizontalPadding
import com.cocwar.next.domain.rule.naming.WarNameFormatter
import com.cocwar.next.domain.rule.stats.EventStatsSummary
import com.cocwar.next.domain.rule.stats.MonthlyOverviewStats

/**
 * 总览视图（PRD FR-4.2）。
 *
 * 版面按 v2.0 收成「区块标题 + 白卡」：
 * 1. Hero 白卡 = 全页唯一视觉焦点（场数 + 进攻率环），其余数字降一档；
 * 2. `战报情况` 区块 = 区块标题 + **一张白卡 + 无卡行 + 1px 分隔线**（最后一行不画）。
 *
 * 逐场行的数字列用「等宽 Token + 固定最小宽度 + 右对齐」，删除日期与战报名之间的
 * 冗余分隔；窄屏只截断战报名，不横向溢出。数据全部来自 [MonthlyOverviewStats]。
 */
@Composable
internal fun StatsOverviewView(
    data: MonthlyOverviewStats,
    onOpenEventDetail: (String) -> Unit,
) {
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
        verticalArrangement = Arrangement.spacedBy(spacing.x3),
    ) {
        item(key = "hero") { OverviewHero(data = data) }
        item(key = "events") {
            Column(verticalArrangement = Arrangement.spacedBy(spacing.x2)) {
                SectionHeader(
                    title = stringResource(R.string.stats_overview_section_title),
                    subtitle = stringResource(R.string.stats_overview_section_subtitle, data.eventCount),
                )
                OverviewEventList(
                    events = data.events,
                    onOpenEventDetail = onOpenEventDetail,
                )
            }
        }
    }
}

/** Hero 白卡：场数 + 进攻率环 + 下排三星率 / 场均摧毁率（FR-4.2）。 */
@Composable
private fun OverviewHero(data: MonthlyOverviewStats) {
    val spacing = LocalSpacing.current
    SectionCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            StatItem(
                label = stringResource(R.string.stats_overview_event_count),
                value = data.eventCount.toString(),
                unit = stringResource(R.string.stats_overview_event_count_unit),
                emphasis = true,
                modifier = Modifier.weight(1f),
            )
            val attackRateLabel = stringResource(R.string.stats_overview_attack_rate)
            StatsRateRing(
                rate = data.attackRate,
                label = attackRateLabel,
                contentDescription = stringResource(
                    R.string.stats_rate_ring_description,
                    attackRateLabel,
                    StatsFormat.formatRatio(data.attackRate),
                ),
            )
        }
        SectionDivider(modifier = Modifier.padding(vertical = spacing.x3))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(spacing.x2),
        ) {
            StatItem(
                label = stringResource(R.string.stats_overview_three_star_rate),
                value = StatsFormat.formatRatio(data.threeStarRate),
                modifier = Modifier.weight(1f),
            )
            StatItem(
                label = stringResource(R.string.stats_overview_avg_destruction),
                value = StatsFormat.formatPercent(data.averageDestruction),
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/** 逐场白卡：编号 01 = 当月最早一场（model 已按 createdAt 升序），点击进详情。 */
@Composable
private fun OverviewEventList(
    events: List<EventStatsSummary>,
    onOpenEventDetail: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    SectionCard(modifier = modifier) {
        if (events.isEmpty()) return@SectionCard
        events.forEachIndexed { index, event ->
            OverviewEventRow(
                number = index + 1,
                event = event,
                onClick = { onOpenEventDetail(event.eventId) },
            )
            if (index != events.lastIndex) SectionDivider()
        }
    }
}

/**
 * 逐场行（FR-4.2）：战报名 + 日期 + 五项数据。
 *
 * 五项数据分两排等宽数字列（计数一排 / 比率一排），保证 320dp 下百分比不被挤断；
 * 行高下限取 [LocalCocWarSizes.rowTwoLine]，内容更多时自然长高，不硬压。
 */
@Composable
private fun OverviewEventRow(
    number: Int,
    event: EventStatsSummary,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = LocalSpacing.current
    val sizes = LocalCocWarSizes.current
    val colors = LocalCocWarColors.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = sizes.rowTwoLine)
            .clickable(onClick = onClick)
            .padding(vertical = spacing.x2),
        verticalArrangement = Arrangement.spacedBy(spacing.x2),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing.x2),
        ) {
            Text(
                text = StatsFormat.eventNumber(number),
                style = CocWarNumericStyles.label,
                color = colors.textTertiary,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.widthIn(min = EVENT_NUMBER_MIN_WIDTH),
            )
            Text(
                text = WarNameFormatter.displayName(event.eventName),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = DateTimeFormat.formatDate(event.createdAt),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textTertiary,
                maxLines = 1,
                softWrap = false,
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(spacing.x1),
        ) {
            StatsMetricCell(
                label = stringResource(R.string.stats_overview_event_stars),
                value = event.totalStars.toString(),
                modifier = Modifier.weight(1f),
            )
            StatsMetricCell(
                label = stringResource(R.string.stats_overview_event_three_star),
                value = event.threeStarCount.toString(),
                modifier = Modifier.weight(1f),
            )
            StatsMetricCell(
                label = stringResource(R.string.stats_overview_event_used_attacks),
                value = event.usedAttackCount.toString(),
                modifier = Modifier.weight(1f),
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(spacing.x1),
        ) {
            StatsMetricCell(
                label = stringResource(R.string.stats_overview_three_star_rate),
                value = StatsFormat.formatRatio(event.threeStarRate),
                modifier = Modifier.weight(1f),
            )
            StatsMetricCell(
                label = stringResource(R.string.stats_overview_attack_rate),
                value = StatsFormat.formatRatio(event.attackRate),
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/** 逐场编号列最小宽度：容得下两位编号（01…31）。 */
private val EVENT_NUMBER_MIN_WIDTH: Dp = 24.dp
