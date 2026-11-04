package com.cocwar.next.feature.stats

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.List
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import com.cocwar.next.R
import com.cocwar.next.core.ui.components.EmptyState
import com.cocwar.next.core.ui.components.SecondaryButton
import com.cocwar.next.core.ui.format.DateTimeFormat
import com.cocwar.next.core.ui.theme.LocalCocWarColors
import com.cocwar.next.core.ui.theme.LocalCocWarShapes
import com.cocwar.next.core.ui.theme.LocalCocWarSizes
import com.cocwar.next.core.ui.theme.LocalSpacing
import com.cocwar.next.core.ui.theme.pageHorizontalPadding
import com.cocwar.next.domain.model.WarType

/**
 * 统计页空态矩阵（PRD FR-4.5）：无数据 ≠ 加载失败。
 *
 * 五类空态：
 * - 全库无事件：去导入；
 * - 所选月份整月无数据：切换月份 + 去导入；
 * - 本月有数据但该类型无：切换类型；
 * - 成员数据无人；
 * - 预警无记录（中性完成态，用 CheckCircle 而非错误色）。
 */
@Composable
internal fun StatsEmptyStateView(
    emptyState: StatsEmptyState,
    onOpenImport: () -> Unit,
    onSwitchMonth: () -> Unit,
    onSwitchType: (WarType) -> Unit,
) {
    val spacing = LocalSpacing.current
    val configuration = LocalConfiguration.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(
                horizontal = pageHorizontalPadding(configuration.screenWidthDp),
                vertical = spacing.x4,
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        when (emptyState) {
            StatsEmptyState.GlobalEmpty -> EmptyState(
                title = stringResource(R.string.stats_empty_global_title),
                description = stringResource(R.string.stats_empty_global_description),
                icon = Icons.Outlined.DateRange,
                actionLabel = stringResource(R.string.stats_empty_action_import),
                onAction = onOpenImport,
            )

            is StatsEmptyState.MonthEmpty -> Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(spacing.x3),
            ) {
                EmptyState(
                    title = stringResource(
                        R.string.stats_empty_month_title,
                        DateTimeFormat.formatMonth(emptyState.year, emptyState.month),
                    ),
                    description = stringResource(R.string.stats_empty_month_description),
                    icon = Icons.Outlined.DateRange,
                    actionLabel = stringResource(R.string.stats_empty_action_switch_month),
                    onAction = onSwitchMonth,
                )
                SecondaryButton(
                    text = stringResource(R.string.stats_empty_action_import),
                    onClick = onOpenImport,
                )
            }

            is StatsEmptyState.TypeEmpty -> EmptyState(
                title = stringResource(R.string.stats_empty_type_title),
                description = stringResource(R.string.stats_empty_type_description),
                icon = Icons.AutoMirrored.Outlined.List,
                actionLabel = stringResource(
                    R.string.stats_empty_action_switch_type,
                    typeLabel(otherType(emptyState.type)),
                ),
                onAction = { onSwitchType(otherType(emptyState.type)) },
            )

            StatsEmptyState.MembersEmpty -> EmptyState(
                title = stringResource(R.string.stats_empty_members_title),
                description = stringResource(R.string.stats_empty_members_description),
                icon = Icons.Outlined.Info,
            )

            StatsEmptyState.AlertsEmpty -> EmptyState(
                title = stringResource(R.string.stats_alerts_empty_title),
                description = stringResource(R.string.stats_alerts_empty_description),
                icon = Icons.Outlined.CheckCircle,
            )
        }
    }
}

/**
 * 待确认身份横幅（PRD FR-4.6）。
 *
 * 中性提示、不阻断使用、不改变任何数字口径；按钮跳到首个 pending 事件的详情去核对。
 */
@Composable
internal fun StatsPendingBanner(
    pendingCount: Int,
    onOpenPendingCorrection: () -> Unit,
) {
    val spacing = LocalSpacing.current
    val shapes = LocalCocWarShapes.current
    val colors = LocalCocWarColors.current
    val sizes = LocalCocWarSizes.current
    val configuration = LocalConfiguration.current
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = pageHorizontalPadding(configuration.screenWidthDp),
                end = pageHorizontalPadding(configuration.screenWidthDp),
                top = spacing.x2,
            ),
        shape = shapes.card,
        color = colors.infoContainer,
        contentColor = colors.onInfoContainer,
    ) {
        Row(
            modifier = Modifier.padding(
                horizontal = spacing.x3,
                vertical = spacing.x2,
            ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing.x2),
        ) {
            Icon(
                imageVector = Icons.Outlined.Info,
                contentDescription = null,
                tint = colors.info,
            )
            Text(
                text = stringResource(R.string.stats_pending_banner, pendingCount),
                style = MaterialTheme.typography.bodySmall,
                color = colors.onInfoContainer,
                modifier = Modifier.weight(1f),
            )
            SecondaryButton(
                text = stringResource(R.string.stats_pending_action),
                onClick = onOpenPendingCorrection,
            )
        }
    }
}

@Composable
private fun typeLabel(type: WarType): String = stringResource(
    when (type) {
        WarType.WAR -> R.string.stats_type_war
        WarType.LEAGUE -> R.string.stats_type_league
    },
)

/** 另一种类型：类型空态里的「切换到部落战 / 联赛」。 */
private fun otherType(type: WarType): WarType = when (type) {
    WarType.WAR -> WarType.LEAGUE
    WarType.LEAGUE -> WarType.WAR
}
