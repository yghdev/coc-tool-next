package com.cocwar.next.feature.roster

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import com.cocwar.next.R
import com.cocwar.next.core.ui.components.SectionCard
import com.cocwar.next.core.ui.components.SecondaryButton
import com.cocwar.next.core.ui.theme.LocalCocWarColors
import com.cocwar.next.core.ui.theme.LocalCocWarSizes
import com.cocwar.next.core.ui.theme.LocalSpacing

/**
 * 成员详情页的页头 / 基本信息 / 成员管理三块（UI-DESIGN-SPEC §7.5 第 1、6 段）。
 *
 * 只渲染 [MemberDetailUiState.Content]；不重算任何口径。
 */

/** 页头：名字 + 职位 / 在册状态。不加卡片，避免与下面的基本信息卡重复占位。 */
@Composable
internal fun MemberDetailHeader(state: MemberDetailUiState.Content) {
    val spacing = LocalSpacing.current
    val colors = LocalCocWarColors.current
    Column(verticalArrangement = Arrangement.spacedBy(spacing.x1)) {
        Text(
            text = state.member.canonicalName,
            style = MaterialTheme.typography.headlineSmall,
            color = colors.textPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing.x2),
        ) {
            Text(
                text = state.role?.let { roleLabel(it) }
                    ?: stringResource(R.string.member_detail_role_unknown),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary,
            )
            Text(
                text = if (state.inRoster) {
                    stringResource(R.string.member_detail_status_in_roster)
                } else {
                    stringResource(R.string.member_detail_status_left)
                },
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textTertiary,
            )
        }
    }
}

/** 基本信息：职位 / 入册时间（含推导标注）/ 历史累计参战 / 待确认记录（FR-6.5）。 */
@Composable
internal fun MemberBasicCard(state: MemberDetailUiState.Content) {
    val spacing = LocalSpacing.current
    SectionCard(title = stringResource(R.string.member_detail_section_basic)) {
        Column(verticalArrangement = Arrangement.spacedBy(spacing.x2)) {
            MemberInfoRow(
                label = stringResource(R.string.roster_detail_role),
                value = state.role?.let { roleLabel(it) }
                    ?: stringResource(R.string.roster_detail_role_unknown),
            )
            MemberInfoRow(
                label = stringResource(R.string.roster_detail_joined),
                value = joinedAtText(state.joinedAt),
            )
            MemberInfoRow(
                label = stringResource(R.string.roster_detail_war_count),
                value = stringResource(R.string.roster_detail_war_count_value, state.totalWarCount),
            )
            MemberInfoRow(
                label = stringResource(R.string.roster_detail_pending_count),
                value = stringResource(
                    R.string.roster_detail_pending_count_value,
                    state.pendingCount,
                ),
            )
        }
    }
}

/** 成员管理：改职位 / 移出（左滑之外的可见入口，FR-6.3 / 6.4 红线）。 */
@Composable
internal fun MemberManageCard(
    state: MemberDetailUiState.Content,
    onOpenRolePicker: () -> Unit,
    onRequestRemove: () -> Unit,
) {
    val spacing = LocalSpacing.current
    val colors = LocalCocWarColors.current
    val sizes = LocalCocWarSizes.current
    SectionCard(title = stringResource(R.string.member_detail_section_manage)) {
        if (state.inRoster) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(spacing.x3),
            ) {
                SecondaryButton(
                    text = stringResource(R.string.member_detail_change_role),
                    onClick = onOpenRolePicker,
                    fillMaxWidth = true,
                    modifier = Modifier.weight(1f),
                )
                TextButton(
                    onClick = onRequestRemove,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = sizes.buttonHeight),
                ) {
                    Text(
                        text = stringResource(R.string.member_detail_remove),
                        color = colors.error,
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        } else {
            Text(
                text = stringResource(R.string.member_detail_removed_hint),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
            )
        }
    }
}

/** 「标签 — 值」一行：标签次要色，值右对齐（等宽数字由调用方给）。 */
@Composable
private fun MemberInfoRow(label: String, value: String) {
    val spacing = LocalSpacing.current
    val colors = LocalCocWarColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(spacing.x3),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
            textAlign = TextAlign.End,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun joinedAtText(joinedAt: RosterJoinedAtDisplay): String = when (joinedAt) {
    is RosterJoinedAtDisplay.Recorded -> RosterFormat.formatInstant(joinedAt.epochMillis)
    is RosterJoinedAtDisplay.DerivedFromFirstWar -> stringResource(
        R.string.roster_detail_joined_derived,
        RosterFormat.formatInstant(joinedAt.epochMillis),
    )
    RosterJoinedAtDisplay.None -> stringResource(R.string.roster_detail_joined_unknown)
}
