package com.cocwar.next.feature.eventdetail

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.cocwar.next.R
import com.cocwar.next.core.ui.components.SectionCard
import com.cocwar.next.core.ui.components.SectionDivider
import com.cocwar.next.core.ui.components.StarRating
import com.cocwar.next.core.ui.components.StatusChip
import com.cocwar.next.core.ui.components.StatusTone
import com.cocwar.next.core.ui.theme.CocWarNumericStyles
import com.cocwar.next.core.ui.theme.LocalCocWarColors
import com.cocwar.next.core.ui.theme.LocalCocWarSizes
import com.cocwar.next.core.ui.theme.LocalSpacing
import com.cocwar.next.domain.model.LinkStatus
import com.cocwar.next.domain.model.Role
import com.cocwar.next.domain.rule.stats.OpponentRelation

/**
 * 成员表（PRD FR-3.3 / 6.5）。
 *
 * v2.0 结构：**一张页面级白卡 + 无卡行 + 1px 分隔线**（最后一行不画），
 * 行高：成员行 [LocalCocWarSizes.rowTwoLine]（姓名 + 职位两行），
 * 进攻槽位行 [LocalCocWarSizes.rowSingleLine]（每格仍满足 48dp 触控高度）。
 *
 * 320dp 约束：姓名 `maxLines = 1` + Ellipsis；星数、序号走「固定最小列宽 + 右对齐」，
 * 名称列用 `weight(1f)` 吸收剩余宽度，因此窄屏只会截断姓名，不会横向溢出。
 */
@Composable
internal fun EventMemberTable(
    rows: List<EventMemberRow>,
    onOpenMemberActions: (EventMemberRow) -> Unit,
    onEditAttack: (EventMemberRow, EventAttackSlot) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalCocWarColors.current
    SectionCard(
        modifier = modifier,
        title = stringResource(R.string.eventdetail_members_title),
    ) {
        if (rows.isEmpty()) {
            Text(
                text = stringResource(R.string.eventdetail_members_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textTertiary,
            )
            return@SectionCard
        }
        EventMemberTableHeader()
        SectionDivider()
        rows.forEachIndexed { index, row ->
            EventMemberTableRow(
                row = row,
                onOpenMemberActions = { onOpenMemberActions(row) },
                onEditAttack = { slot -> onEditAttack(row, slot) },
            )
            if (index != rows.lastIndex) SectionDivider()
        }
    }
}

/** 成员表列头（PRD 6.5：行序 = rank 升序，不再重排）。 */
@Composable
internal fun EventMemberTableHeader(modifier: Modifier = Modifier) {
    val spacing = LocalSpacing.current
    val colors = LocalCocWarColors.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(bottom = spacing.x2),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(spacing.x2),
    ) {
        Text(
            text = stringResource(R.string.eventdetail_column_rank),
            style = MaterialTheme.typography.labelSmall,
            color = colors.textTertiary,
            maxLines = 1,
            modifier = Modifier.width(RANK_COLUMN_MIN_WIDTH),
        )
        Text(
            text = stringResource(R.string.eventdetail_column_name),
            style = MaterialTheme.typography.labelSmall,
            color = colors.textTertiary,
            maxLines = 1,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = stringResource(R.string.eventdetail_column_role),
            style = MaterialTheme.typography.labelSmall,
            color = colors.textTertiary,
            textAlign = TextAlign.End,
            maxLines = 1,
        )
    }
}

/**
 * 成员表一行（v3.2 图3）：
 * - 第一行：序号 + 昵称（待确认标记）+ 职位，整行可点 → 成员操作；
 * - 第二块：左侧竖排两次进攻（标签 / 摧毁率 / 关系箭头），右侧大号星数；
 * - 每次进攻仍是独立 48dp 点击区（FR-3.4），行间不再放两个并排灰格。
 */
@Composable
internal fun EventMemberTableRow(
    row: EventMemberRow,
    onOpenMemberActions: () -> Unit,
    onEditAttack: (EventAttackSlot) -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = LocalSpacing.current
    val sizes = LocalCocWarSizes.current
    val colors = LocalCocWarColors.current
    val starsDescription = stringResource(
        R.string.eventdetail_member_stars_content_description,
        row.warMember.totalStars,
    )
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = sizes.minTouchTarget)
                .clickable(onClick = onOpenMemberActions)
                .padding(vertical = spacing.x1),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing.x2),
        ) {
            Text(
                text = row.warMember.rank.toString(),
                style = CocWarNumericStyles.body,
                color = colors.textTertiary,
                maxLines = 1,
                modifier = Modifier.width(RANK_COLUMN_MIN_WIDTH),
            )
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(spacing.x1),
            ) {
                Text(
                    text = row.warMember.playerName,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (row.warMember.linkStatus == LinkStatus.PENDING) {
                    PendingMark()
                }
            }
            Text(
                text = roleLabel(row.displayRole),
                style = MaterialTheme.typography.labelSmall,
                color = colors.textTertiary,
                textAlign = TextAlign.End,
                maxLines = 1,
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = RANK_COLUMN_MIN_WIDTH + spacing.x2, bottom = spacing.x2),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(spacing.x1),
            ) {
                if (row.attacks.isEmpty()) {
                    Text(
                        text = stringResource(R.string.eventdetail_member_no_attacks),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textTertiary,
                        maxLines = 1,
                    )
                } else {
                    row.attacks.forEach { slot ->
                        AttackLine(
                            slot = slot,
                            onEdit = { onEditAttack(slot) },
                        )
                    }
                }
            }
            Row(
                modifier = Modifier
                    .padding(start = spacing.x2)
                    .clearAndSetSemantics { contentDescription = starsDescription },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = row.warMember.totalStars.toString(),
                    style = CocWarNumericStyles.headline,
                    color = colors.textPrimary,
                    maxLines = 1,
                    softWrap = false,
                )
                Spacer(modifier = Modifier.width(spacing.x1))
                // 单颗星只做图形符号，数字由左侧 6 分制总星数承担。
                StarRating(
                    stars = 1,
                    maxStars = 1,
                    starSize = sizes.starSize,
                    showCount = false,
                )
            }
        }
    }
}

/** 待确认标记（PRD FR-1.10：启发式匹配不得静默）：语义 Warning 容器色胶囊。 */
@Composable
private fun PendingMark() {
    val description = stringResource(R.string.eventdetail_member_pending_content_description)
    Column(modifier = Modifier.semantics(mergeDescendants = true) { contentDescription = description }) {
        StatusChip(
            label = stringResource(R.string.eventdetail_pending_mark),
            tone = StatusTone.Warning,
        )
    }
}

/**
 * 一条进攻记录（v3.2 图3）：
 * - 横向「第一次进攻 / 第二次进攻」+ 摧毁率 + 关系箭头；
 * - 没有实际出刀（`destruction == 0` 或 null）显示「空刀」，不画灰底块；
 * - 整行仍是独立可点区域（48dp），点击进入第 N 次进攻编辑。
 */
@Composable
private fun AttackLine(
    slot: EventAttackSlot,
    onEdit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = LocalSpacing.current
    val sizes = LocalCocWarSizes.current
    val colors = LocalCocWarColors.current
    val attack = slot.attack
    val destruction = attack?.destruction ?: 0
    val hasUsedAttack = destruction > 0
    val orderLabel = when (slot.order) {
        1 -> stringResource(R.string.eventdetail_attack_first)
        2 -> stringResource(R.string.eventdetail_attack_second)
        else -> stringResource(R.string.eventdetail_attack_order, slot.order)
    }
    val destructionText = if (hasUsedAttack) {
        stringResource(R.string.eventdetail_attack_percent, destruction)
    } else {
        stringResource(R.string.eventdetail_attack_empty)
    }
    val arrowText = if (hasUsedAttack) {
        relationArrow(slot.relation, attack?.opponentRank)
    } else {
        ""
    }
    val relationText = if (hasUsedAttack) {
        relationDescription(slot.relation, attack?.opponentRank)
    } else {
        ""
    }
    val cellDescription = if (hasUsedAttack) {
        stringResource(
            R.string.eventdetail_attack_cell_content_description,
            slot.order,
            destruction,
            relationText,
        )
    } else {
        stringResource(R.string.eventdetail_attack_cell_empty_content_description, slot.order)
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = sizes.minTouchTarget)
            .clickable(
                enabled = slot.isPersisted,
                onClickLabel = stringResource(R.string.eventdetail_dialog_edit_attack_title_order, slot.order),
                onClick = onEdit,
            )
            .semantics { contentDescription = cellDescription }
            .padding(vertical = spacing.x1),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(spacing.x2),
    ) {
        Text(
            text = orderLabel,
            style = MaterialTheme.typography.labelSmall,
            color = colors.textTertiary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.width(sizes.attackLabelWidth),
        )
        Text(
            text = destructionText,
            style = CocWarNumericStyles.label,
            color = if (hasUsedAttack) colors.textPrimary else colors.textTertiary,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.width(sizes.attackPercentWidth),
        )
        if (hasUsedAttack) {
            Text(
                text = arrowText,
                style = MaterialTheme.typography.labelSmall,
                color = relationColor(slot.relation),
                maxLines = 1,
                softWrap = false,
            )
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
 * 关系颜色（v2.0 收敛到语义色）：越位 = Warning、对位 = 第二档灰（中性）、下位 = Error。
 * 只用 Token，深浅色都跟随主题；对位是常态，不给颜色，避免一屏 100 个彩色箭头。
 */
@Composable
private fun relationColor(relation: OpponentRelation?): Color {
    val colors = LocalCocWarColors.current
    return when (relation) {
        OpponentRelation.OUT_OF_POSITION -> colors.warning
        OpponentRelation.SAME_POSITION -> colors.textSecondary
        OpponentRelation.DOWN_POSITION -> colors.error
        null -> colors.textTertiary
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

/** 序号列最小宽度：容得下两位排名（50 人单部落）。 */
private val RANK_COLUMN_MIN_WIDTH: Dp = 28.dp

