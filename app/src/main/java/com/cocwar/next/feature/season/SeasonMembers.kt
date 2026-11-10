package com.cocwar.next.feature.season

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
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import com.cocwar.next.R
import com.cocwar.next.core.ui.components.StatusChip
import com.cocwar.next.core.ui.components.StatusTone
import com.cocwar.next.core.ui.theme.CocWarNumericStyles
import com.cocwar.next.core.ui.theme.LocalCocWarColors
import com.cocwar.next.core.ui.theme.LocalCocWarSizes
import com.cocwar.next.core.ui.theme.LocalSpacing
import com.cocwar.next.domain.rule.stats.SeasonMemberStats

/**
 * 成员出战轮换的一行（PRD FR-5.4）——无卡行，行间由调用方画 1px 分隔线。
 *
 * 一行含：成员名、出战/出刀/缺阵/总星/三星五项数据；已离队成员保留并显示中性「已离队」胶囊
 * （赛季视图是历史回顾，不按在册过滤）。排序由 use case 输出保证：总星数↓ → 出刀场次↓ → 名字↑。
 *
 * 320dp 约束：姓名单行省略；五项数据是等宽数字列（`weight(1f)` + 右对齐），
 * 标签两字、数字不带单位（单位已由标签表达），窄屏与 150% 字体放大都不会横向溢出。
 */
@Composable
internal fun SeasonMemberRow(
    member: SeasonMemberStats,
    modifier: Modifier = Modifier,
) {
    val colors = LocalCocWarColors.current
    val spacing = LocalSpacing.current
    val sizes = LocalCocWarSizes.current

    Column(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = sizes.rowTwoLine)
            .padding(vertical = spacing.x1),
        verticalArrangement = Arrangement.spacedBy(spacing.x2),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing.x2),
        ) {
            Text(
                text = member.displayName,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (!member.inRoster) {
                StatusChip(
                    label = stringResource(R.string.season_members_departed),
                    tone = StatusTone.Neutral,
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(spacing.x1),
        ) {
            MemberMetric(
                label = stringResource(R.string.season_member_appeared),
                value = member.appearedRounds.toString(),
                modifier = Modifier.weight(1f),
            )
            MemberMetric(
                label = stringResource(R.string.season_member_attacked),
                value = member.attackedRounds.toString(),
                modifier = Modifier.weight(1f),
            )
            MemberMetric(
                label = stringResource(R.string.season_member_absent),
                value = member.absentRounds.toString(),
                modifier = Modifier.weight(1f),
            )
            MemberMetric(
                label = stringResource(R.string.season_member_total_stars),
                value = member.totalStars.toString(),
                modifier = Modifier.weight(1f),
            )
            MemberMetric(
                label = stringResource(R.string.season_member_three_star),
                value = member.threeStarCount.toString(),
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/**
 * 一个数字格：标签（第三档灰，单行省略）+ 数字（等宽、右对齐）。
 *
 * 数字统一第二档灰（不抢 Hero 环的焦点），标签第三档灰；
 * 整格合并成一个语义节点（与 `StatItem` 同一套读法），读屏念「出战：3」而不是两个碎片。
 */
@Composable
private fun MemberMetric(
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
    Column(
        modifier = modifier.clearAndSetSemantics { contentDescription = description },
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(spacing.x1),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = colors.textTertiary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.End,
        )
        Text(
            text = value,
            style = CocWarNumericStyles.label,
            color = colors.textSecondary,
            maxLines = 1,
            softWrap = false,
            textAlign = TextAlign.End,
        )
    }
}
