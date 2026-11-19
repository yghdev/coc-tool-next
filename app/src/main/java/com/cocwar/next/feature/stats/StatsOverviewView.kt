package com.cocwar.next.feature.stats

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.cocwar.next.R
import com.cocwar.next.core.ui.components.SectionCard
import com.cocwar.next.core.ui.components.SectionDivider
import com.cocwar.next.core.ui.components.SectionHeader
import com.cocwar.next.core.ui.components.StarRating
import com.cocwar.next.core.ui.components.StatItem
import com.cocwar.next.core.ui.format.DateTimeFormat
import com.cocwar.next.core.ui.theme.CocWarNumericStyles
import com.cocwar.next.core.ui.theme.LocalCocWarColors
import com.cocwar.next.core.ui.theme.LocalCocWarSizes
import com.cocwar.next.core.ui.theme.LocalSpacing
import com.cocwar.next.core.ui.theme.pageHorizontalPadding
import com.cocwar.next.domain.rule.stats.EventStatsSummary
import com.cocwar.next.domain.rule.stats.MonthlyOverviewStats

/**
 * 总览视图（PRD FR-4.2）。
 *
 * 版面（v3.2）：Hero 卡保留；逐场列表改成「编号 + 总星数 + 日期」标题行，
 * 下方四个等宽左对齐指标列（三星次数 / 使用进攻 / 三星率 / 进攻率），
 * 对应 2026-11 设计参考：先扫总星与日期，再扫四项效率。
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
 * 逐场行（FR-4.2）：编号 + 总星数 + 日期，下方四格等宽左对齐指标。
 *
 * 不展示战报名：列表需要的是可比较的数字，不是每条都重复一次的长名称；
 * 战报名仍在详情页标题与无障碍路径中。四格在 320dp 下等宽，标签与值都左对齐，
 * 不做右对齐的「表格尾巴」，视觉上更像一条可扫读的记录。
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
    val openDetailLabel = stringResource(R.string.stats_overview_open_event_detail, number)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = sizes.rowTwoLine)
            .clickable(onClickLabel = openDetailLabel, onClick = onClick)
            .padding(vertical = spacing.x2),
        verticalArrangement = Arrangement.spacedBy(spacing.x2),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = StatsFormat.eventNumber(number),
                style = CocWarNumericStyles.label,
                color = colors.textTertiary,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.widthIn(min = EVENT_NUMBER_MIN_WIDTH),
            )
            Spacer(modifier = Modifier.width(spacing.x2))
            Text(
                text = event.totalStars.toString(),
                style = CocWarNumericStyles.title,
                color = colors.textPrimary,
                maxLines = 1,
                softWrap = false,
            )
            Spacer(modifier = Modifier.width(spacing.x1))
            StarRating(
                stars = 1,
                maxStars = 1,
                starSize = sizes.starSize,
                showCount = false,
                modifier = Modifier.clearAndSetSemantics { },
            )
            Spacer(modifier = Modifier.weight(1f))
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
            horizontalArrangement = Arrangement.spacedBy(spacing.x2),
        ) {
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
