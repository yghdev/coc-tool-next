package com.cocwar.next.feature.eventdetail

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.cocwar.next.core.ui.components.StarRating
import com.cocwar.next.core.ui.theme.CocWarNumericStyles
import com.cocwar.next.core.ui.theme.LocalCocWarSizes
import com.cocwar.next.core.ui.theme.LocalSpacing
import com.cocwar.next.R
import com.cocwar.next.domain.model.LinkStatus
import com.cocwar.next.domain.model.Role
import com.cocwar.next.domain.rule.stats.OpponentRelation
import com.cocwar.next.domain.rule.stats.SingleEventStats

/**
 * 统计卡片：`SingleEventStats` 全字段（PRD FR-3.2 / 6.3）。
 *
 * 百分比统一走 [EventDetailFormat]，分母为 0 时 domain 已返回 0，界面不会出现 NaN。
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

    Card(modifier = modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(LocalSpacing.current.x4)) {
            Text(
                text = stringResource(R.string.eventdetail_stats_title),
                style = MaterialTheme.typography.titleMedium,
            )
            Spacer(modifier = Modifier.height(LocalSpacing.current.x3))
            items.chunked(2).forEach { pair ->
                Row(modifier = Modifier.fillMaxWidth()) {
                    pair.forEach { (label, value) ->
                        StatCell(
                            label = label,
                            value = value,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (pair.size == 1) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
            }
        }
    }
}

@Composable
private fun StatCell(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        Text(text = value, style = MaterialTheme.typography.titleMedium)
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** 成员表列头（PRD 6.5：行序 = rank 升序，不再重排）。 */
@Composable
internal fun EventMemberTableHeader(modifier: Modifier = Modifier) {
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.eventdetail_members_title),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(LocalSpacing.current.x2))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = LocalSpacing.current.x1),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.eventdetail_column_rank),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.width(LocalSpacing.current.x7),
            )
            Text(
                text = stringResource(R.string.eventdetail_column_name),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = stringResource(R.string.eventdetail_column_stars),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        HorizontalDivider()
    }
}

/**
 * 成员表一行（FR-3.3）：
 * - 第一行可点击 → 成员操作弹层（本场改名 / 关联身份 / 查看原始名）；
 * - 第二行是进攻槽，点击可编辑（FR-3.4）。
 */
@Composable
internal fun EventMemberTableRow(
    row: EventMemberRow,
    onOpenMemberActions: () -> Unit,
    onEditAttack: (EventAttackSlot) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = LocalCocWarSizes.current.minTouchTarget)
                .clickable(onClick = onOpenMemberActions)
                .padding(horizontal = LocalSpacing.current.x1),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = row.warMember.rank.toString(),
                style = CocWarNumericStyles.label,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.width(LocalSpacing.current.x7),
            )
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = row.warMember.playerName,
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    if (row.warMember.linkStatus == LinkStatus.PENDING) {
                        Spacer(modifier = Modifier.width(6.dp))
                        PendingMark()
                    }
                }
                Text(
                    text = roleLabel(row.displayRole),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            // 星数统一用 StarRating（spec 5.3）；成员总星数为 6 分制（两刀 × 3 星）。
            StarRating(
                stars = row.warMember.totalStars,
                maxStars = TOTAL_STARS_MAX,
                starSize = LocalCocWarSizes.current.starSizeCompact,
                showCount = false,
            )
            Text(
                text = row.warMember.totalStars.toString(),
                style = CocWarNumericStyles.title,
            )
        }
        Row(
            modifier = Modifier.padding(start = 36.dp, end = LocalSpacing.current.x1, bottom = LocalSpacing.current.x2),
            horizontalArrangement = Arrangement.spacedBy(LocalSpacing.current.x2),
        ) {
            row.attacks.forEach { slot ->
                AttackSlotCell(
                    slot = slot,
                    onEdit = { onEditAttack(slot) },
                )
            }
        }
    }
}

/** 待确认标记：小圆点 + 文案（PRD FR-1.10：启发式匹配不得静默）。 */
@Composable
private fun PendingMark() {
    val description = stringResource(R.string.eventdetail_member_pending_content_description)
    Row(
        modifier = Modifier.semantics(mergeDescendants = true) { contentDescription = description },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(LocalSpacing.current.x2)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.tertiary),
        )
        Spacer(modifier = Modifier.width(LocalSpacing.current.x1))
        Text(
            text = stringResource(R.string.eventdetail_pending_mark),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.tertiary,
        )
    }
}

/**
 * 一个进攻槽位：
 * - `destruction == 0` 或没有进攻行 → 「空刀」（PRD 4.5：有进攻行 ≠ 出刀）；
 * - 否则显示摧毁率 + 对手序号关系箭头（PRD FR-3.3：↑越位 / —对位 / ↓下位）。
 */
@Composable
private fun AttackSlotCell(
    slot: EventAttackSlot,
    onEdit: () -> Unit,
) {
    val attack = slot.attack
    val hasUsedAttack = attack != null && attack.destruction > 0
    val destructionText = if (hasUsedAttack) {
        stringResource(R.string.eventdetail_attack_percent, attack!!.destruction)
    } else {
        stringResource(R.string.eventdetail_attack_empty)
    }
    val arrowText = if (hasUsedAttack) relationArrow(slot.relation, attack!!.opponentRank) else ""
    val relationText = if (hasUsedAttack) relationDescription(slot.relation, attack!!.opponentRank) else ""
    val cellDescription = if (hasUsedAttack) {
        stringResource(
            R.string.eventdetail_attack_cell_content_description,
            slot.order,
            attack!!.destruction,
            relationText,
        )
    } else {
        stringResource(R.string.eventdetail_attack_cell_empty_content_description, slot.order)
    }

    Surface(
        modifier = Modifier
            .widthIn(min = 84.dp)
            .heightIn(min = LocalCocWarSizes.current.minTouchTarget)
            .clip(MaterialTheme.shapes.small)
            .clickable(enabled = slot.isPersisted, onClick = onEdit)
            .semantics { contentDescription = cellDescription },
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = LocalSpacing.current.x3, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = destructionText,
                style = MaterialTheme.typography.labelLarge,
                color = if (hasUsedAttack) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
            if (hasUsedAttack) {
                Text(
                    text = arrowText,
                    style = MaterialTheme.typography.labelSmall,
                    color = relationColor(slot.relation),
                )
            }
        }
    }
}

/** 关系箭头：↑N 越位 / —N 对位 / ↓N 下位；未记录对手序号按「对位」处理（PRD FR-3.3）。 */
@Composable
private fun relationArrow(relation: OpponentRelation?, opponentRank: Int?): String = when {
    opponentRank == null -> stringResource(R.string.eventdetail_attack_arrow_unknown)
    relation == OpponentRelation.OUT_OF_POSITION ->
        stringResource(R.string.eventdetail_attack_arrow_out, opponentRank)
    relation == OpponentRelation.DOWN_POSITION ->
        stringResource(R.string.eventdetail_attack_arrow_down, opponentRank)
    else -> stringResource(R.string.eventdetail_attack_arrow_same, opponentRank)
}

/** 无障碍读法：越位/对位/下位 + 对手序号。 */
@Composable
private fun relationDescription(relation: OpponentRelation?, opponentRank: Int?): String = when {
    opponentRank == null -> stringResource(R.string.eventdetail_relation_same_unknown)
    relation == OpponentRelation.OUT_OF_POSITION ->
        stringResource(R.string.eventdetail_relation_out, opponentRank)
    relation == OpponentRelation.DOWN_POSITION ->
        stringResource(R.string.eventdetail_relation_down, opponentRank)
    else -> stringResource(R.string.eventdetail_relation_same, opponentRank)
}

/**
 * 关系颜色：越位 = 金（tertiary/黄铜）、对位 = 绿（primary/墨绿）、下位 = 红（error）。
 * 只用主题色，不写死色值，深浅色都跟随主题。
 */
@Composable
private fun relationColor(relation: OpponentRelation?): Color = when (relation) {
    OpponentRelation.OUT_OF_POSITION -> MaterialTheme.colorScheme.tertiary
    OpponentRelation.SAME_POSITION -> MaterialTheme.colorScheme.primary
    OpponentRelation.DOWN_POSITION -> MaterialTheme.colorScheme.error
    null -> MaterialTheme.colorScheme.onSurfaceVariant
}

/** 空刀公示（FR-3.5）：按 rank 升序；0 人时用主题绿底提示。 */
@Composable
internal fun EmptyAttackersSection(
    emptyAttackers: List<EmptyAttacker>,
    modifier: Modifier = Modifier,
) {
    val isEmpty = emptyAttackers.isEmpty()
    val colors = if (isEmpty) {
        CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        )
    } else {
        CardDefaults.cardColors()
    }

    Card(modifier = modifier.fillMaxWidth(), colors = colors) {
        Column(modifier = Modifier.padding(LocalSpacing.current.x4)) {
            Text(
                text = stringResource(R.string.eventdetail_empty_attackers_title),
                style = MaterialTheme.typography.titleMedium,
            )
            Spacer(modifier = Modifier.height(LocalSpacing.current.x2))
            if (isEmpty) {
                Text(
                    text = stringResource(R.string.eventdetail_empty_attackers_none),
                    style = MaterialTheme.typography.bodyMedium,
                )
            } else {
                emptyAttackers.forEach { attacker ->
                    Text(
                        text = stringResource(
                            R.string.eventdetail_empty_attackers_item,
                            attacker.rank,
                            attacker.memberName,
                        ),
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.padding(vertical = 2.dp),
                    )
                }
            }
        }
    }
}

/** 职位文案（PRD 附录 A：首领 / 副首领 / 长老 / 成员）。 */
@Composable
internal fun roleLabel(role: Role): String = when (role) {
    Role.LEADER -> stringResource(R.string.eventdetail_role_leader)
    Role.CO_LEADER -> stringResource(R.string.eventdetail_role_co_leader)
    Role.ELDER -> stringResource(R.string.eventdetail_role_elder)
    Role.MEMBER -> stringResource(R.string.eventdetail_role_member)
}

/** 成员本场总星数满分：两刀各 3 星。 */
private const val TOTAL_STARS_MAX = 6
