package com.cocwar.next.feature.eventdetail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.cocwar.next.R
import com.cocwar.next.core.ui.components.SectionCard
import com.cocwar.next.core.ui.components.SectionDivider
import com.cocwar.next.core.ui.theme.CocWarNumericStyles
import com.cocwar.next.core.ui.theme.LocalCocWarColors
import com.cocwar.next.core.ui.theme.LocalCocWarSizes
import com.cocwar.next.core.ui.theme.LocalSpacing
import com.cocwar.next.domain.rule.stats.SingleEventStats

/**
 * 单场统计卡（PRD FR-3.2 / 6.3 全字段）。
 *
 * v2.0 结构：**一张页面级白卡 + 无卡行 + 1px 分隔线**（最后一行不画线）。
 * 每行并排放两组「标签 → 数字」，把 9 个字段压到 5 行（行高 [LocalCocWarSizes.rowSingleLine]），
 * 避免统计卡把成员表挤到首屏之外。
 *
 * 数字一律 `CocWarNumericStyles` + 右对齐 + 固定最小列宽：列宽用 `widthIn(min = …)` 而不是死宽度，
 * 字号放大时列可以长宽，右对齐锚点不变——既保证纵向对齐，也保证字体缩放不截断数字。
 * 百分比统一走 [EventDetailFormat]（分母为 0 时 domain 已归零，界面不会出现 NaN）。
 */
@Composable
internal fun EventDetailStatsCard(
    stats: SingleEventStats,
    modifier: Modifier = Modifier,
) {
    val items = listOf(
        stringResource(R.string.eventdetail_stat_members) to stats.memberCount.toString(),
        stringResource(R.string.eventdetail_stat_attacked) to stats.attackedMemberCount.toString(),
        stringResource(R.string.eventdetail_stat_empty) to stats.emptyAttackMemberCount.toString(),
        stringResource(R.string.eventdetail_stat_used_attacks) to stats.usedAttackCount.toString(),
        stringResource(R.string.eventdetail_stat_three_star) to stats.threeStarCount.toString(),
        stringResource(R.string.eventdetail_stat_three_star_rate) to
            EventDetailFormat.formatRatio(stats.threeStarRate),
        stringResource(R.string.eventdetail_stat_avg_destruction) to
            EventDetailFormat.formatPercent(stats.averageDestruction),
        stringResource(R.string.eventdetail_stat_participation_rate) to
            EventDetailFormat.formatRatio(stats.participationRate),
        stringResource(R.string.eventdetail_stat_member_stars) to stats.memberStarsSum.toString(),
    )
    val rows = items.chunked(STATS_PER_ROW)

    SectionCard(
        modifier = modifier,
        title = stringResource(R.string.eventdetail_stats_title),
    ) {
        rows.forEachIndexed { index, row ->
            StatsRow(
                left = row.first(),
                right = row.getOrNull(1),
                showDivider = index != rows.lastIndex,
            )
        }
    }
}

/** 一行统计：一行放两组「标签 + 数字」，右侧数字列右对齐。 */
@Composable
private fun StatsRow(
    left: Pair<String, String>,
    right: Pair<String, String>?,
    showDivider: Boolean,
) {
    val spacing = LocalSpacing.current
    val sizes = LocalCocWarSizes.current
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = sizes.rowSingleLine),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing.x3),
        ) {
            StatPair(
                label = left.first,
                value = left.second,
                modifier = Modifier.weight(1f),
            )
            if (right != null) {
                StatPair(
                    label = right.first,
                    value = right.second,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        if (showDivider) SectionDivider()
    }
}

/**
 * 一组「标签（可折两行）→ 数字（等宽、右对齐、最小列宽）」。
 *
 * 合并成一个语义节点：读屏念「场均摧毁率：87.5%」，而不是标签、数字两个碎片。
 */
@Composable
private fun StatPair(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    val colors = LocalCocWarColors.current
    val spacing = LocalSpacing.current
    val description = buildString {
        append(label)
        append("：")
        append(value)
    }
    Row(
        modifier = modifier.clearAndSetSemantics { contentDescription = description },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(spacing.x2),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = colors.textTertiary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = value,
            style = CocWarNumericStyles.body,
            color = colors.textSecondary,
            textAlign = TextAlign.End,
            maxLines = 1,
            softWrap = false,
            // 关键数字不允许静默裁切（LA-08）。
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(min = STAT_VALUE_MIN_WIDTH),
        )
    }
}

/** 每行并排的统计组数：2 组 = 5 行装下 9 个字段。 */
private const val STATS_PER_ROW = 2

/** 统计数字列的最小宽度：容得下 `100.0%`，放大字号时允许继续长宽。 */
private val STAT_VALUE_MIN_WIDTH: Dp = 56.dp
