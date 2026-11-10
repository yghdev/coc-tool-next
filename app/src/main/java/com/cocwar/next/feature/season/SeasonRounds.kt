package com.cocwar.next.feature.season

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material3.Icon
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
 * 场次总览的一行（PRD FR-5.3）——无卡行，行间由调用方画 1px 分隔线。
 *
 * 两行结构：第 N 场 + 满场状态胶囊 / 总星与出刀两组等宽数字（左起点对齐、右端点对齐）。
 * 「满场」是常态，用中性胶囊；只有「未满」用 Warning 胶囊，避免一屏 7 个绿标（v2.0 去满屏彩色）。
 * 行高下限 [LocalCocWarSizes.rowTwoLine]；点击进入该场详情，右侧箭头提示可点。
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
            .heightIn(min = sizes.rowTwoLine)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = spacing.x1),
        verticalArrangement = Arrangement.spacedBy(spacing.x1),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing.x2),
        ) {
            Text(
                text = stringResource(R.string.season_round_label, round.round),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                modifier = Modifier.weight(1f),
            )
            StatusChip(
                label = stringResource(
                    if (round.isFull) R.string.season_round_full else R.string.season_round_not_full,
                ),
                tone = if (round.isFull) StatusTone.Neutral else StatusTone.Warning,
            )
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                contentDescription = null,
                tint = colors.textTertiary,
                modifier = Modifier.size(sizes.iconSmall),
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(spacing.x3),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.season_round_stars, round.totalStars, round.maxStars),
                style = CocWarNumericStyles.body,
                color = colors.textSecondary,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = stringResource(
                    R.string.season_round_attacks,
                    round.attackedMemberCount,
                    round.memberCount,
                ),
                style = CocWarNumericStyles.body,
                color = colors.textSecondary,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}
