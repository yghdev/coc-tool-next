package com.cocwar.next.feature.roster

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import com.cocwar.next.R
import com.cocwar.next.core.ui.components.SectionCard
import com.cocwar.next.core.ui.components.SectionDivider
import com.cocwar.next.core.ui.format.DateTimeFormat
import com.cocwar.next.core.ui.format.PercentFormat
import com.cocwar.next.core.ui.theme.CocWarNumericStyles
import com.cocwar.next.core.ui.theme.LocalCocWarColors
import com.cocwar.next.core.ui.theme.LocalSpacing
import com.cocwar.next.domain.model.Attack
import com.cocwar.next.domain.model.WarType
import com.cocwar.next.domain.rule.naming.WarNameFormatter
import com.cocwar.next.domain.rule.stats.MemberEventBreakdown
import com.cocwar.next.domain.rule.stats.OpponentRelation

/**
 * 成员详情页的月度表现与逐场记录（UI-DESIGN-SPEC §7.5 第 2、3、4、5 段）。
 *
 * 数字一律取自 domain 计算好的字段，本文件只负责排版与文案；
 * 星数标注「有效贡献 / 原始 N 星」口径（PRD 4.7 / 6.12）。
 */

/** 月度表现：月份可前后翻；两个类型各一行（部落战 / 联赛）。 */
@Composable
internal fun MemberMonthCard(
    state: MemberDetailUiState.Content,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
) {
    val spacing = LocalSpacing.current
    val colors = LocalCocWarColors.current
    val monthText = monthLabel(state.month.year, state.month.month)
    SectionCard {
        Column(verticalArrangement = Arrangement.spacedBy(spacing.x2)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.member_detail_section_month, monthText),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onPreviousMonth) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowLeft,
                        contentDescription = stringResource(R.string.member_detail_prev_month),
                        tint = colors.textSecondary,
                    )
                }
                IconButton(onClick = onNextMonth, enabled = state.canGoNextMonth) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                        contentDescription = stringResource(R.string.member_detail_next_month),
                        // 显式 tint 会盖掉 IconButton 的 disabled 颜色，这里自己降一档。
                        tint = if (state.canGoNextMonth) {
                            colors.textSecondary
                        } else {
                            colors.textTertiary
                        },
                    )
                }
            }
            if (!state.monthView.hasEvents) {
                Text(
                    text = stringResource(R.string.member_detail_month_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary,
                )
            } else {
                state.monthView.rows.forEachIndexed { index, row ->
                    MemberMonthTypeRow(row = row)
                    if (index != state.monthView.rows.lastIndex) {
                        SectionDivider(modifier = Modifier.padding(vertical = spacing.x2))
                    }
                }
            }
        }
    }
}

/** 单类型月度行：参战 x/y 场 + 有效贡献星数 · 三星率（空刀另起一行）。 */
@Composable
private fun MemberMonthTypeRow(row: MemberMonthRow) {
    val spacing = LocalSpacing.current
    val colors = LocalCocWarColors.current
    val stats = row.stats
    Column(verticalArrangement = Arrangement.spacedBy(spacing.x1)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing.x2),
        ) {
            Text(
                text = warTypeLabel(row.type),
                style = MaterialTheme.typography.titleSmall,
                color = colors.textPrimary,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = if (stats.participated > 0) {
                    stringResource(
                        R.string.member_detail_row_participated,
                        stats.participated,
                        row.totalEvents,
                    )
                } else {
                    stringResource(R.string.member_detail_month_no_participation)
                },
                style = CocWarNumericStyles.label,
                color = colors.textSecondary,
                maxLines = 1,
                softWrap = false,
            )
        }
        // 没参战就只留「当月未参战」，不摆一屏 0 星 / 0.0% 的噪音。
        if (stats.participated > 0) {
            Text(
                text = stringResource(R.string.member_detail_row_stars, stats.totalStars) +
                    " · " +
                    stringResource(
                        R.string.member_detail_row_three_star,
                        PercentFormat.ratio(stats.threeStarRate),
                    ),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
            )
        }
        if (stats.missedCount > 0) {
            Text(
                text = stringResource(R.string.member_detail_row_missed, stats.missedCount),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textTertiary,
            )
        }
    }
}

/** 逐场记录：战报名 + 星数 + 日期/排名 + 每一刀（口径与统计页成员弹层一致）。 */
@Composable
internal fun MemberRecordsCard(state: MemberDetailUiState.Content) {
    val spacing = LocalSpacing.current
    val colors = LocalCocWarColors.current
    val records = state.monthView.breakdown
    SectionCard {
        Column(verticalArrangement = Arrangement.spacedBy(spacing.x2)) {
            Text(
                text = stringResource(
                    R.string.member_detail_section_records,
                    monthLabel(state.month.year, state.month.month),
                ),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (records.isEmpty()) {
                Text(
                    text = stringResource(R.string.member_detail_records_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary,
                )
            } else {
                Text(
                    text = stringResource(R.string.member_detail_records_count, records.size),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textTertiary,
                )
                records.forEachIndexed { index, record ->
                    MemberRecordBlock(record = record)
                    if (index != records.lastIndex) {
                        SectionDivider(modifier = Modifier.padding(vertical = spacing.x2))
                    }
                }
            }
        }
    }
}

/** 一条逐场记录：类型 + 战报名 + 星数；日期 + 排名；随后逐刀。 */
@Composable
private fun MemberRecordBlock(record: MemberMonthEvent) {
    val spacing = LocalSpacing.current
    val colors = LocalCocWarColors.current
    val breakdown: MemberEventBreakdown = record.breakdown
    Column(verticalArrangement = Arrangement.spacedBy(spacing.x1)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing.x2),
        ) {
            Text(
                text = warTypeLabel(record.type),
                style = MaterialTheme.typography.labelSmall,
                color = colors.textTertiary,
                maxLines = 1,
            )
            Text(
                text = WarNameFormatter.displayName(breakdown.eventName),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = stringResource(R.string.stats_member_detail_stars, breakdown.totalStars),
                style = CocWarNumericStyles.label,
                color = colors.textSecondary,
                maxLines = 1,
                softWrap = false,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(spacing.x2)) {
            Text(
                text = DateTimeFormat.formatDate(breakdown.createdAt),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textTertiary,
                maxLines = 1,
            )
            Text(
                text = stringResource(R.string.stats_member_detail_rank, breakdown.rank),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textTertiary,
                maxLines = 1,
            )
        }
        breakdown.attacks.forEach { attack ->
            MemberAttackLine(ownRank = breakdown.rank, attack = attack)
        }
    }
}

/** 一刀一行：摧毁率（等宽）/ 对手关系 / 原始星数（口径标注，PRD 4.7）。 */
@Composable
private fun MemberAttackLine(ownRank: Int, attack: Attack) {
    val spacing = LocalSpacing.current
    val colors = LocalCocWarColors.current
    Column(verticalArrangement = Arrangement.spacedBy(spacing.x1)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing.x2),
        ) {
            Text(
                text = if (attack.destruction == 0) {
                    stringResource(R.string.stats_member_attack_empty, attack.order)
                } else {
                    stringResource(
                        R.string.stats_member_attack_percent,
                        attack.order,
                        attack.destruction,
                    )
                },
                style = CocWarNumericStyles.body,
                color = colors.textSecondary,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = memberOpponentLabel(ownRank = ownRank, opponentRank = attack.opponentRank),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textTertiary,
                maxLines = 1,
                softWrap = false,
            )
        }
        attack.rawStars?.let { rawStars ->
            Text(
                text = stringResource(R.string.stats_member_raw_stars, rawStars),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textTertiary,
            )
        }
    }
}

// ---- 小工具 ---------------------------------------------------------------

@Composable
internal fun warTypeLabel(type: WarType): String = stringResource(
    when (type) {
        WarType.WAR -> R.string.member_detail_type_war
        WarType.LEAGUE -> R.string.member_detail_type_league
    },
)

@Composable
private fun memberOpponentLabel(ownRank: Int, opponentRank: Int?): String {
    if (opponentRank == null) return stringResource(R.string.stats_member_opponent_unknown)
    return when (OpponentRelation.of(ownRank, opponentRank)) {
        OpponentRelation.OUT_OF_POSITION ->
            stringResource(R.string.stats_member_opponent_out, opponentRank)
        OpponentRelation.SAME_POSITION ->
            stringResource(R.string.stats_member_opponent_same, opponentRank)
        OpponentRelation.DOWN_POSITION ->
            stringResource(R.string.stats_member_opponent_down, opponentRank)
    }
}

/** 月份标签（东八区自然月）：2026-11。 */
@Composable
private fun monthLabel(year: Int, month: Int): String =
    stringResource(R.string.member_detail_month_label, year, month)
