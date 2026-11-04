package com.cocwar.next.feature.season

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import com.cocwar.next.R
import com.cocwar.next.core.ui.components.StatusChip
import com.cocwar.next.core.ui.components.StatusTone
import com.cocwar.next.core.ui.theme.CocWarNumericStyles
import com.cocwar.next.core.ui.theme.LocalCocWarColors
import com.cocwar.next.core.ui.theme.LocalSpacing
import com.cocwar.next.domain.rule.stats.SeasonMemberStats

/**
 * 成员出战轮换的一行（PRD FR-5.4）。
 *
 * 一行含：成员名、出战/出刀/缺阵/总星/三星五项数据；已离队成员保留并显示中性「已离队」标签
 * （赛季视图是历史回顾，不按在册过滤）。排序由 use case 输出保证：总星数↓ → 出刀场次↓ → 名字↑。
 */
@Composable
internal fun SeasonMemberRow(
    member: SeasonMemberStats,
    modifier: Modifier = Modifier,
) {
    val colors = LocalCocWarColors.current
    val spacing = LocalSpacing.current

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = spacing.x2),
        verticalArrangement = Arrangement.spacedBy(spacing.x2),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = member.displayName,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (!member.inRoster) {
                Spacer(modifier = Modifier.width(spacing.x2))
                StatusChip(
                    label = stringResource(R.string.season_members_departed),
                    tone = StatusTone.Neutral,
                )
            }
        }
        Row(modifier = Modifier.fillMaxWidth()) {
            MemberMetric(
                label = stringResource(R.string.season_member_appeared),
                value = stringResource(R.string.season_value_rounds, member.appearedRounds),
                modifier = Modifier.weight(1f),
            )
            MemberMetric(
                label = stringResource(R.string.season_member_attacked),
                value = stringResource(R.string.season_value_rounds, member.attackedRounds),
                modifier = Modifier.weight(1f),
            )
            MemberMetric(
                label = stringResource(R.string.season_member_absent),
                value = stringResource(R.string.season_value_rounds, member.absentRounds),
                modifier = Modifier.weight(1f),
            )
            MemberMetric(
                label = stringResource(R.string.season_member_total_stars),
                value = member.totalStars.toString(),
                modifier = Modifier.weight(1f),
            )
            MemberMetric(
                label = stringResource(R.string.season_member_three_star),
                value = stringResource(R.string.season_value_times, member.threeStarCount),
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun MemberMetric(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    val colors = LocalCocWarColors.current
    Column(modifier = modifier) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = value,
            style = CocWarNumericStyles.body,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
