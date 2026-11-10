package com.cocwar.next.feature.stats

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import com.cocwar.next.R
import com.cocwar.next.core.ui.components.SectionDivider
import com.cocwar.next.core.ui.format.DateTimeFormat
import com.cocwar.next.core.ui.theme.CocWarNumericStyles
import com.cocwar.next.core.ui.theme.LocalCocWarColors
import com.cocwar.next.core.ui.theme.LocalSpacing
import com.cocwar.next.domain.model.Attack
import com.cocwar.next.domain.rule.naming.WarNameFormatter
import com.cocwar.next.domain.rule.stats.MemberEventBreakdown
import com.cocwar.next.domain.rule.stats.MemberMonthlyStats
import com.cocwar.next.domain.rule.stats.OpponentRelation

/**
 * 成员逐场明细弹层（FR-4.3：战报名、日期、rank、每次进攻、星数）。
 *
 * 浮层用 M3 `AlertDialog` 默认表面（深色走 `surfaceElevated` 一档抬升面 + 28dp 圆角），
 * 卡内不再套卡：逐场之间用 1px [SectionDivider] 分组。
 * 「原始 N 星」标注口径，避免与有效贡献混读（PRD 4.7 / 6.12）。
 */
@Composable
internal fun MemberBreakdownDialog(
    member: MemberMonthlyStats,
    onDismiss: () -> Unit,
) {
    val spacing = LocalSpacing.current
    val colors = LocalCocWarColors.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(R.string.stats_member_detail_title, member.displayName),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                if (member.eventBreakdown.isEmpty()) {
                    Text(
                        text = stringResource(R.string.stats_member_detail_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary,
                    )
                    return@Column
                }
                member.eventBreakdown.forEachIndexed { index, breakdown ->
                    BreakdownBlock(breakdown = breakdown)
                    if (index != member.eventBreakdown.lastIndex) {
                        SectionDivider(modifier = Modifier.padding(vertical = spacing.x3))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(
                    text = stringResource(R.string.stats_member_detail_close),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        },
    )
}

/** 单场明细块：战报名 + 星数，日期 + 排名，随后逐刀。 */
@Composable
private fun BreakdownBlock(breakdown: MemberEventBreakdown) {
    val spacing = LocalSpacing.current
    val colors = LocalCocWarColors.current
    Column(verticalArrangement = Arrangement.spacedBy(spacing.x1)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing.x2),
        ) {
            Text(
                text = WarNameFormatter.displayName(breakdown.eventName),
                style = MaterialTheme.typography.titleMedium,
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
            AttackLine(ownRank = breakdown.rank, attack = attack)
        }
    }
}

/** 一刀一行：摧毁率（等宽）/ 对手关系 / 原始星数（口径标注）。 */
@Composable
private fun AttackLine(ownRank: Int, attack: Attack) {
    val colors = LocalCocWarColors.current
    val spacing = LocalSpacing.current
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
                text = opponentLabel(ownRank = ownRank, opponentRank = attack.opponentRank),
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
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

@Composable
private fun opponentLabel(ownRank: Int, opponentRank: Int?): String {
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
