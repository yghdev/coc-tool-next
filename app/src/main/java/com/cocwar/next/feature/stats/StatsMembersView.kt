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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.cocwar.next.core.ui.components.SectionHeader
import com.cocwar.next.core.ui.components.StatItem
import com.cocwar.next.core.ui.components.StatTone
import com.cocwar.next.core.ui.components.StatusChip
import com.cocwar.next.core.ui.components.StatusTone
import com.cocwar.next.core.ui.format.DateTimeFormat
import com.cocwar.next.core.ui.theme.CocWarNumericStyles
import com.cocwar.next.core.ui.theme.LocalCocWarColors
import com.cocwar.next.core.ui.theme.LocalCocWarShapes
import com.cocwar.next.core.ui.theme.LocalSpacing
import com.cocwar.next.core.ui.theme.pageHorizontalPadding
import com.cocwar.next.domain.model.Attack
import com.cocwar.next.domain.model.Role
import com.cocwar.next.domain.rule.naming.WarNameFormatter
import com.cocwar.next.domain.rule.stats.MemberDataView
import com.cocwar.next.domain.rule.stats.MemberEventBreakdown
import com.cocwar.next.domain.rule.stats.MemberMonthlyStats
import com.cocwar.next.domain.rule.stats.OpponentRelation

/**
 * 成员数据视图（PRD FR-4.3）。
 *
 * 成员集合、排序、零参战沉底、已离队隐藏全部由 domain model 决定；本文件只负责展示。
 * 点击成员卡片 → 弹层列出该成员逐场明细（[MemberMonthlyStats.eventBreakdown]，含每次进攻）。
 */
@Composable
internal fun StatsMembersView(
    data: MemberDataView,
    eventCount: Int,
) {
    var selectedMember by remember { mutableStateOf<MemberMonthlyStats?>(null) }
    val spacing = LocalSpacing.current
    val configuration = LocalConfiguration.current
    val horizontalPadding = pageHorizontalPadding(configuration.screenWidthDp)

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
        item(key = "section") {
            SectionHeader(
                title = stringResource(R.string.stats_members_section_title),
                subtitle = stringResource(R.string.stats_members_section_subtitle),
            )
        }
        if (data.members.isEmpty()) {
            item(key = "members-empty") {
                EmptyState(
                    title = stringResource(R.string.stats_empty_members_title),
                    description = stringResource(R.string.stats_empty_members_description),
                )
            }
        }
        items(items = data.members, key = { it.memberId }) { member ->
            MemberCard(
                member = member,
                eventCount = eventCount,
                onClick = { selectedMember = member },
            )
        }
    }

    selectedMember?.let { member ->
        MemberBreakdownDialog(
            member = member,
            onDismiss = { selectedMember = null },
        )
    }
}

/** 顶部汇总条：在册人数 / 当月已参战 / 未参战（>0 用危险色，FR-4.3）。 */
@Composable
private fun MembersSummary(data: MemberDataView) {
    val spacing = LocalSpacing.current
    val shapes = LocalCocWarShapes.current
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = shapes.card,
        color = LocalCocWarColors.current.surfaceSecondary,
    ) {
        Row(
            modifier = Modifier.padding(spacing.x4),
            horizontalArrangement = Arrangement.spacedBy(spacing.x2),
        ) {
            StatItem(
                label = stringResource(R.string.stats_members_summary_roster),
                value = data.rosterCount.toString(),
                unit = stringResource(R.string.stats_members_summary_unit),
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

/** 成员卡片：名字 + 未参战灰标 + 参战/总场 + 出刀/空刀/场均星/三星率（FR-4.3）。 */
@Composable
private fun MemberCard(
    member: MemberMonthlyStats,
    eventCount: Int,
    onClick: () -> Unit,
) {
    val spacing = LocalSpacing.current
    val shapes = LocalCocWarShapes.current
    val colors = LocalCocWarColors.current
    val unknownValue = stringResource(R.string.stats_members_unknown_value)
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = shapes.card,
        color = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier.padding(spacing.x4),
            verticalArrangement = Arrangement.spacedBy(spacing.x2),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = member.displayName,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!member.hasParticipation) {
                    Spacer(modifier = Modifier.width(spacing.x2))
                    StatusChip(
                        label = stringResource(R.string.stats_members_not_participated_chip),
                        tone = StatusTone.Neutral,
                    )
                }
                Spacer(modifier = Modifier.weight(1f))
                member.role?.let { role ->
                    Text(
                        text = roleLabel(role),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textTertiary,
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(spacing.x2),
            ) {
                StatItem(
                    label = stringResource(R.string.stats_members_participated),
                    value = stringResource(
                        R.string.stats_members_participated_value,
                        member.participated,
                        eventCount,
                    ),
                    modifier = Modifier.weight(1f),
                )
                StatItem(
                    label = stringResource(R.string.stats_members_attacked),
                    value = if (member.hasParticipation) member.attacked.toString() else unknownValue,
                    modifier = Modifier.weight(1f),
                )
                StatItem(
                    label = stringResource(R.string.stats_members_missed),
                    value = if (member.hasParticipation) member.missedCount.toString() else unknownValue,
                    modifier = Modifier.weight(1f),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(spacing.x2),
            ) {
                StatItem(
                    label = stringResource(R.string.stats_members_avg_stars),
                    value = if (member.hasParticipation) {
                        StatsFormat.formatAverage(member.avgStars)
                    } else {
                        unknownValue
                    },
                    modifier = Modifier.weight(1f),
                )
                StatItem(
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
}

/** 成员逐场明细弹层（FR-4.3：战报名、日期、rank、每次进攻、星数）。 */
@Composable
private fun MemberBreakdownDialog(
    member: MemberMonthlyStats,
    onDismiss: () -> Unit,
) {
    val spacing = LocalSpacing.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(R.string.stats_member_detail_title, member.displayName),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(spacing.x3),
            ) {
                if (member.eventBreakdown.isEmpty()) {
                    Text(
                        text = stringResource(R.string.stats_member_detail_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = LocalCocWarColors.current.textSecondary,
                    )
                }
                member.eventBreakdown.forEach { breakdown ->
                    BreakdownBlock(breakdown = breakdown)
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

@Composable
private fun BreakdownBlock(breakdown: MemberEventBreakdown) {
    val spacing = LocalSpacing.current
    val colors = LocalCocWarColors.current
    Column(verticalArrangement = Arrangement.spacedBy(spacing.x1)) {
        Text(
            text = WarNameFormatter.displayName(breakdown.eventName),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(spacing.x2)) {
            Text(
                text = DateTimeFormat.formatDate(breakdown.createdAt),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
            )
            Text(
                text = stringResource(R.string.stats_member_detail_rank, breakdown.rank),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
            )
            Text(
                text = stringResource(R.string.stats_member_detail_stars, breakdown.totalStars),
                style = CocWarNumericStyles.body,
                color = colors.textSecondary,
            )
        }
        breakdown.attacks.forEach { attack ->
            AttackLine(ownRank = breakdown.rank, attack = attack)
        }
    }
}

@Composable
private fun AttackLine(ownRank: Int, attack: Attack) {
    val colors = LocalCocWarColors.current
    val spacing = LocalSpacing.current
    Row(horizontalArrangement = Arrangement.spacedBy(spacing.x2)) {
        Text(
            text = if (attack.destruction == 0) {
                stringResource(R.string.stats_member_attack_empty, attack.order)
            } else {
                stringResource(R.string.stats_member_attack_percent, attack.order, attack.destruction)
            },
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary,
        )
        Text(
            text = opponentLabel(ownRank = ownRank, opponentRank = attack.opponentRank),
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary,
        )
        attack.rawStars?.let { rawStars ->
            Text(
                text = stringResource(R.string.stats_member_raw_stars, rawStars),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textTertiary,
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

@Composable
private fun roleLabel(role: Role): String = stringResource(
    when (role) {
        Role.LEADER -> R.string.stats_members_role_leader
        Role.CO_LEADER -> R.string.stats_members_role_co_leader
        Role.ELDER -> R.string.stats_members_role_elder
        Role.MEMBER -> R.string.stats_members_role_member
    },
)
