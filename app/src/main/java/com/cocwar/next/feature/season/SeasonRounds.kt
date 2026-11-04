package com.cocwar.next.feature.season

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import com.cocwar.next.R
import com.cocwar.next.core.ui.components.StatusChip
import com.cocwar.next.core.ui.components.StatusTone
import com.cocwar.next.core.ui.theme.CocWarNumericStyles
import com.cocwar.next.core.ui.theme.LocalCocWarColors
import com.cocwar.next.core.ui.theme.LocalCocWarSizes
import com.cocwar.next.core.ui.theme.LocalSpacing
import com.cocwar.next.domain.rule.stats.SeasonRoundStats

/**
 * 场次总览的一行（PRD FR-5.3）。
 *
 * 一行一场：第 N 场、是否满场、总星数 / 理论最大、出刀人数 / 总人数；点击进入该场详情。
 * 列表按 `round` 升序，由 use case 输出保证（[com.cocwar.next.domain.rule.stats.SeasonStatsData] 的 init 约束）。
 */
@Composable
internal fun SeasonRoundRow(
    round: SeasonRoundStats,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalCocWarColors.current
    val spacing = LocalSpacing.current
    val sizes = LocalCocWarSizes.current

    Column(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = sizes.minTouchTarget)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = spacing.x2),
        verticalArrangement = Arrangement.spacedBy(spacing.x1),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.season_round_label, round.round),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f),
            )
            StatusChip(
                label = stringResource(
                    if (round.isFull) R.string.season_round_full else R.string.season_round_not_full,
                ),
                tone = if (round.isFull) StatusTone.Positive else StatusTone.Neutral,
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing.x2),
        ) {
            Text(
                text = stringResource(R.string.season_round_stars, round.totalStars, round.maxStars),
                style = CocWarNumericStyles.body,
                color = colors.textSecondary,
            )
            Text(
                text = stringResource(R.string.season_separator),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textTertiary,
            )
            Text(
                text = stringResource(
                    R.string.season_round_attacks,
                    round.attackedMemberCount,
                    round.memberCount,
                ),
                style = CocWarNumericStyles.body,
                color = colors.textSecondary,
            )
        }
    }
}
