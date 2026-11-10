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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import com.cocwar.next.R
import com.cocwar.next.core.ui.components.EmptyState
import com.cocwar.next.core.ui.components.SectionCard
import com.cocwar.next.core.ui.components.SectionDivider
import com.cocwar.next.core.ui.components.SectionHeader
import com.cocwar.next.core.ui.components.StatItem
import com.cocwar.next.core.ui.components.StatTone
import com.cocwar.next.core.ui.components.StatusChip
import com.cocwar.next.core.ui.components.StatusTone
import com.cocwar.next.core.ui.theme.LocalCocWarColors
import com.cocwar.next.core.ui.theme.LocalCocWarSizes
import com.cocwar.next.core.ui.theme.LocalSpacing
import com.cocwar.next.core.ui.theme.pageHorizontalPadding
import com.cocwar.next.domain.model.Role
import com.cocwar.next.domain.rule.stats.MemberDataView
import com.cocwar.next.domain.rule.stats.MemberMonthlyStats

/**
 * 成员数据视图（PRD FR-4.3）。
 *
 * 成员集合、排序、零参战沉底、已离队隐藏全部由 domain model 决定；本文件只负责展示。
 * 版面 v2.0：汇总白卡（唯一视觉焦点 = 在册人数）→ 区块标题 → 成员白卡 + 无卡行 + 1px 分隔线。
 * 点击成员行 → 弹层列出该成员逐场明细（[MemberMonthlyStats.eventBreakdown]）。
 */
@Composable
internal fun StatsMembersView(
    data: MemberDataView,
    eventCount: Int,
) {
    var selectedMember by remember { mutableStateOf<MemberMonthlyStats?>(null) }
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
        item(key = "summary") { MembersSummary(data = data) }
        item(key = "members") {
            Column(verticalArrangement = Arrangement.spacedBy(spacing.x2)) {
                SectionHeader(
                    title = stringResource(R.string.stats_members_section_title),
                    subtitle = stringResource(R.string.stats_members_section_subtitle),
                )
                MemberListCard(
                    members = data.members,
                    eventCount = eventCount,
                    onSelect = { member -> selectedMember = member },
                )
            }
        }
    }

    selectedMember?.let { member ->
        MemberBreakdownDialog(
            member = member,
            onDismiss = { selectedMember = null },
        )
    }
}

/** 顶部汇总卡：在册人数（焦点）/ 当月已参战 / 未参战（>0 用危险色，FR-4.3）。 */
@Composable
private fun MembersSummary(data: MemberDataView) {
    val spacing = LocalSpacing.current
    SectionCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(spacing.x2),
        ) {
            StatItem(
                label = stringResource(R.string.stats_members_summary_roster),
                value = data.rosterCount.toString(),
                unit = stringResource(R.string.stats_members_summary_unit),
                emphasis = true,
                modifier = Modifier.weight(1f),
            )
            StatItem(
                label = stringResource(R.string.stats_members_summary_participated),
                value = data.participatedCount.toString(),
                unit = stringResource(R.string.stats_members_summary_unit),
                tone = StatTone.Positive,
                modifier = Modifier.weight(1f),
            )
            StatItem(
                label = stringResource(R.string.stats_members_summary_not_participated),
                value = data.notParticipatedCount.toString(),
                unit = stringResource(R.string.stats_members_summary_unit),
                tone = if (data.notParticipatedCount > 0) StatTone.Danger else StatTone.Default,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/** 成员白卡：行与行之间 1px 分隔线，最后一行不画。 */
@Composable
private fun MemberListCard(
    members: List<MemberMonthlyStats>,
    eventCount: Int,
    onSelect: (MemberMonthlyStats) -> Unit,
    modifier: Modifier = Modifier,
) {
    SectionCard(modifier = modifier) {
        if (members.isEmpty()) {
            EmptyState(
                title = stringResource(R.string.stats_empty_members_title),
                description = stringResource(R.string.stats_empty_members_description),
            )
            return@SectionCard
        }
        members.forEachIndexed { index, member ->
            MemberRow(
                member = member,
                eventCount = eventCount,
                onClick = { onSelect(member) },
            )
            if (index != members.lastIndex) SectionDivider()
        }
    }
}

/**
 * 成员行：姓名 + 未参战灰标 + 职位，两排数字列（参战/出刀/空刀、场均星/三星率）。
 *
 * 姓名 `maxLines = 1` + Ellipsis；数字列等宽右对齐，320dp 下只截断姓名不溢出。
 */
@Composable
private fun MemberRow(
    member: MemberMonthlyStats,
    eventCount: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = LocalSpacing.current
    val sizes = LocalCocWarSizes.current
    val colors = LocalCocWarColors.current
    val unknownValue = stringResource(R.string.stats_members_unknown_value)
    val openDetailLabel = stringResource(R.string.stats_members_open_detail, member.displayName)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = sizes.rowTwoLine)
            .clickable(onClickLabel = openDetailLabel, onClick = onClick)
            .padding(vertical = spacing.x2),
        verticalArrangement = Arrangement.spacedBy(spacing.x2),
    ) {
        Row(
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
            if (!member.hasParticipation) {
                StatusChip(
                    label = stringResource(R.string.stats_members_not_participated_chip),
                    tone = StatusTone.Neutral,
                )
            }
            member.role?.let { role ->
                Text(
                    text = roleLabel(role),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textTertiary,
                    maxLines = 1,
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(spacing.x1),
        ) {
            StatsMetricCell(
                label = stringResource(R.string.stats_members_participated),
                value = stringResource(
                    R.string.stats_members_participated_value,
                    member.participated,
                    eventCount,
                ),
                modifier = Modifier.weight(1f),
            )
            StatsMetricCell(
                label = stringResource(R.string.stats_members_attacked),
                value = if (member.hasParticipation) member.attacked.toString() else unknownValue,
                modifier = Modifier.weight(1f),
            )
            StatsMetricCell(
                label = stringResource(R.string.stats_members_missed),
                value = if (member.hasParticipation) member.missedCount.toString() else unknownValue,
                modifier = Modifier.weight(1f),
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(spacing.x1),
        ) {
            StatsMetricCell(
                label = stringResource(R.string.stats_members_avg_stars),
                value = if (member.hasParticipation) {
                    StatsFormat.formatAverage(member.avgStars)
                } else {
                    unknownValue
                },
                modifier = Modifier.weight(1f),
            )
            StatsMetricCell(
                label = stringResource(R.string.stats_members_three_star_rate),
                value = if (member.hasParticipation) {
                    StatsFormat.formatRatio(member.threeStarRate)
                } else {
                    unknownValue
                },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/** 职位文案（PRD 附录 A）；成员明细弹层复用。 */
@Composable
internal fun roleLabel(role: Role): String = stringResource(
    when (role) {
        Role.LEADER -> R.string.stats_members_role_leader
        Role.CO_LEADER -> R.string.stats_members_role_co_leader
        Role.ELDER -> R.string.stats_members_role_elder
        Role.MEMBER -> R.string.stats_members_role_member
    },
)
