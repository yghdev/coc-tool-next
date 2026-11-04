package com.cocwar.next.feature.stats

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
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
import com.cocwar.next.core.ui.components.StatItem
import com.cocwar.next.core.ui.format.DateTimeFormat
import com.cocwar.next.core.ui.theme.CocWarNumericStyles
import com.cocwar.next.core.ui.theme.LocalCocWarColors
import com.cocwar.next.core.ui.theme.LocalCocWarShapes
import com.cocwar.next.core.ui.theme.LocalSpacing
import com.cocwar.next.core.ui.theme.pageHorizontalPadding
import com.cocwar.next.domain.rule.naming.WarNameFormatter
import com.cocwar.next.domain.rule.stats.EventStatsSummary
import com.cocwar.next.domain.rule.stats.MonthlyOverviewStats

/**
 * 总览视图（PRD FR-4.2）。
 *
 * Hero：场数 + 进攻率环 + 三星率 / 场均摧毁率；
 * 战报情况：逐场卡片（编号 01 = 当月最早一场，model 已按 createdAt 升序），点击进详情。
 *
 * 这里只做展示；所有数字来自 [MonthlyOverviewStats]（domain 纯计算），不重算口径。
 */
@Composable
internal fun StatsOverviewView(
    data: MonthlyOverviewStats,
    onOpenEventDetail: (String) -> Unit,
) {
    val spacing = LocalSpacing.current
    val configuration = LocalConfiguration.current
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = pageHorizontalPadding(configuration.screenWidthDp),
            end = pageHorizontalPadding(configuration.screenWidthDp),
            top = spacing.x4,
            bottom = spacing.x7,
        ),
        verticalArrangement = Arrangement.spacedBy(spacing.x3),
    ) {
        item(key = "hero") { OverviewHero(data = data) }
        item(key = "section") {
            SectionHeader(
                title = stringResource(R.string.stats_overview_section_title),
                subtitle = stringResource(R.string.stats_overview_section_subtitle, data.eventCount),
            )
        }
        // 编号 01 = 当月最早一场：model 已按 createdAt 升序，这里的下标就是展示编号。
        itemsIndexed(items = data.events, key = { _, event -> event.eventId }) { index, event ->
            OverviewEventCard(
                number = index + 1,
                event = event,
                onClick = { onOpenEventDetail(event.eventId) },
            )
        }
    }
}

/** Hero：场数 + 进攻率环 + 下排三星率 / 场均摧毁率（FR-4.2）。 */
@Composable
private fun OverviewHero(data: MonthlyOverviewStats) {
    val spacing = LocalSpacing.current
    val shapes = LocalCocWarShapes.current
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = shapes.cardEmphasis,
        color = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier.padding(spacing.x4),
            verticalArrangement = Arrangement.spacedBy(spacing.x3),
        ) {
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
}

/** 逐场卡片：编号、战报名、日期、总星数 / 三星次数 / 使用进攻 / 三星率 / 进攻率（FR-4.2）。 */
@Composable
private fun OverviewEventCard(
    number: Int,
    event: EventStatsSummary,
    onClick: () -> Unit,
) {
    val spacing = LocalSpacing.current
    val shapes = LocalCocWarShapes.current
    val colors = LocalCocWarColors.current
    val displayName = WarNameFormatter.displayName(event.eventName)
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = shapes.card,
        color = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier.padding(spacing.x4),
            verticalArrangement = Arrangement.spacedBy(spacing.x3),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = StatsFormat.eventNumber(number),
                    style = CocWarNumericStyles.title,
                    color = MaterialTheme.colorScheme.primary,
                )
                Spacer(modifier = Modifier.width(spacing.x3))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = displayName,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = DateTimeFormat.formatDate(event.createdAt),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(spacing.x2),
            ) {
                StatItem(
                    label = stringResource(R.string.stats_overview_event_stars),
                    value = event.totalStars.toString(),
                    unit = stringResource(R.string.stats_overview_event_star_unit),
                    modifier = Modifier.weight(1f),
                )
                StatItem(
                    label = stringResource(R.string.stats_overview_event_three_star),
                    value = event.threeStarCount.toString(),
                    unit = stringResource(R.string.stats_overview_event_times_unit),
                    modifier = Modifier.weight(1f),
                )
                StatItem(
                    label = stringResource(R.string.stats_overview_event_used_attacks),
                    value = event.usedAttackCount.toString(),
                    unit = stringResource(R.string.stats_overview_event_times_unit),
                    modifier = Modifier.weight(1f),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(spacing.x2),
            ) {
                StatItem(
                    label = stringResource(R.string.stats_overview_three_star_rate),
                    value = StatsFormat.formatRatio(event.threeStarRate),
                    modifier = Modifier.weight(1f),
                )
                StatItem(
                    label = stringResource(R.string.stats_overview_attack_rate),
                    value = StatsFormat.formatRatio(event.attackRate),
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}
