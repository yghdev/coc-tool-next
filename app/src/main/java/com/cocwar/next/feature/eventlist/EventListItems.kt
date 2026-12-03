package com.cocwar.next.feature.eventlist

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import com.cocwar.next.R
import com.cocwar.next.core.ui.components.StatusChip
import com.cocwar.next.core.ui.components.StatusTone
import com.cocwar.next.core.ui.format.DateTimeFormat
import com.cocwar.next.core.ui.theme.CocWarNumericStyles
import com.cocwar.next.core.ui.theme.LocalCocWarColors
import com.cocwar.next.core.ui.theme.LocalCocWarShapes
import com.cocwar.next.core.ui.theme.LocalCocWarSizes
import com.cocwar.next.core.ui.theme.LocalSpacing
import com.cocwar.next.core.ui.theme.pageHorizontalPadding
import com.cocwar.next.domain.model.WarType
import com.cocwar.next.domain.rule.naming.WarNameFormatter

/**
 * 当前筛选的列表（PRD FR-2.1 / FR-5.1）：
 * 联赛先按月分组头（可点击进入赛季视图），再由 `createdAt` 倒序的行组成。
 *
 * v3.1 列表形态（UI-DESIGN-SPEC 4.1.1）：页面底上每场一张独立圆角白卡，卡间 8dp；
 * 不再用通栏白行 + 1px 分隔线，避免首屏出现白/灰/白/灰的模块拼接感。
 *
 * 删除入口（v2.0 设备复核后按用户决定调整）：行内**不再常驻垃圾桶图标**，改为
 * **EndToStart 左滑**；滑过阈值即回调页面弹确认框。手势只是加速器——
 * **详情页顶栏另有可见的「删除战报」入口**，满足「手势不能是唯一入口」的无障碍红线。
 */
@Composable
internal fun EventListRows(
    items: List<EventListItem>,
    leagueGroup: EventListLeagueGroup?,
    onOpenDetail: (String) -> Unit,
    onRequestDelete: (EventListItem) -> Unit,
    onOpenSeason: (year: Int, month: Int) -> Unit,
) {
    val horizontalPadding = pageHorizontalPadding(LocalConfiguration.current.screenWidthDp)
    val spacing = LocalSpacing.current
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = spacing.x2, bottom = spacing.x7),
        verticalArrangement = Arrangement.spacedBy(spacing.x2),
    ) {
        leagueGroup?.let { group ->
            item(key = "league-group") {
                EventListLeagueHeader(
                    group = group,
                    onOpenSeason = { onOpenSeason(group.year, group.month) },
                )
            }
        }
        itemsIndexed(
            items = items,
            key = { _, item -> item.event.id },
        ) { _, item ->
            Box(modifier = Modifier.padding(horizontal = horizontalPadding)) {
                SwipeToDeleteRow(
                    item = item,
                    horizontalPadding = spacing.x4,
                    onClick = { onOpenDetail(item.event.id) },
                    onRequestDelete = { onRequestDelete(item) },
                )
            }
        }
    }
}

/**
 * 左滑删除行（M3 `SwipeToDismissBox`）。
 *
 * - 只开放 EndToStart（从右往左），StartToEnd 关闭，避免与「点行进详情」抢方向。
 * - 阈值到达后**不直接删**：`confirmValueChange` 拦住锚点并置 `pendingConfirm`，
 *   由 `LaunchedEffect` 回调页面弹 `ConfirmDialog`，同时把行复位（取消后不会停在滑开状态）。
 * - 背景只在滑动过程中露出危险色 + 删除图标，平时完全不可见，列表因此变干净。
 */
@Composable
private fun SwipeToDeleteRow(
    item: EventListItem,
    horizontalPadding: Dp,
    onClick: () -> Unit,
    onRequestDelete: () -> Unit,
) {
    val colors = LocalCocWarColors.current
    val sizes = LocalCocWarSizes.current
    val shapes = LocalCocWarShapes.current
    val spacing = LocalSpacing.current
    var pendingConfirm by remember(item.event.id) { mutableStateOf(false) }
    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            if (value == SwipeToDismissBoxValue.EndToStart) {
                pendingConfirm = true
                false
            } else {
                true
            }
        },
    )

    LaunchedEffect(pendingConfirm) {
        if (!pendingConfirm) return@LaunchedEffect
        onRequestDelete()
        // reset() 被新手势打断会抛 CancellationException（LA-06）；finally 保证行能复位。
        try {
            dismissState.reset()
        } finally {
            pendingConfirm = false
        }
    }

    val deleteActionLabel = stringResource(R.string.eventlist_delete_action)
    SwipeToDismissBox(
        state = dismissState,
        modifier = Modifier
            .fillMaxWidth()
            .clip(shapes.card)
            .border(sizes.borderWidth, colors.border, shapes.card)
            // 左滑不是唯一入口：读屏用户通过语义动作删除，不必先进详情页。
            .semantics {
                customActions = listOf(
                    CustomAccessibilityAction(deleteActionLabel) {
                        onRequestDelete()
                        true
                    },
                )
            },
        enableDismissFromStartToEnd = false,
        enableDismissFromEndToStart = true,
        backgroundContent = {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .background(colors.errorContainer)
                    .padding(horizontal = horizontalPadding + spacing.x4),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.End,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Delete,
                    contentDescription = null,
                    tint = colors.error,
                    modifier = Modifier.size(sizes.iconMedium),
                )
                Text(
                    text = stringResource(R.string.eventlist_swipe_delete_hint),
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.onErrorContainer,
                )
            }
        },
    ) {
        EventListRow(
            item = item,
            onClick = onClick,
        )
    }
}

/**
 * 联赛按月分组头：`YYYY年M月 · 联赛（已录 N / 7 场）`，点击进入该月赛季视图（PRD FR-5.1）。
 *
 * 触控区域 ≥48dp，语义角色为 Button；读屏描述包含「YYYY年M月」与「赛季」，不只靠视觉暗示。
 * 视觉上用中性文字 + chevron 表达「可跳转」，不用填充底色块或强调色大面积涂色。
 */
@Composable
private fun EventListLeagueHeader(
    group: EventListLeagueGroup,
    onOpenSeason: () -> Unit,
) {
    val spacing = LocalSpacing.current
    val sizes = LocalCocWarSizes.current
    val colors = LocalCocWarColors.current
    val horizontalPadding = pageHorizontalPadding(LocalConfiguration.current.screenWidthDp)
    val monthLabel = DateTimeFormat.formatMonth(group.year, group.month)
    val openDescription = stringResource(R.string.eventlist_league_group_open, monthLabel)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = sizes.minTouchTarget)
            .clickable(role = Role.Button, onClick = onOpenSeason)
            .semantics { contentDescription = openDescription }
            .padding(horizontal = horizontalPadding, vertical = spacing.x2),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(spacing.x2),
    ) {
        Text(
            text = stringResource(
                R.string.eventlist_league_group_header,
                monthLabel,
                group.recordedCount,
            ),
            style = MaterialTheme.typography.labelLarge,
            color = colors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Icon(
            imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
            contentDescription = null,
            modifier = Modifier.size(sizes.chevronSize),
            tint = colors.textTertiary,
        )
    }
}

/**
 * 列表行（v3.1）：独立圆角白卡内左侧战报名 + 类型/示例标签，下方日期与规模；右侧结果星数（等宽数字右对齐）。
 *
 * 行高 `rowTwoLine`（72dp）；**没有常驻删除按钮**——删除由左滑（本行）或详情页顶栏触发。
 * v3.1 起本行是独立圆角白卡，左右留白由外层页面边距（`pageHorizontalPadding`）收口，卡间 8dp。
 */
@Composable
private fun EventListRow(
    item: EventListItem,
    onClick: () -> Unit,
) {
    val event = item.event
    val displayName = WarNameFormatter.displayName(event.name)
    val spacing = LocalSpacing.current
    val sizes = LocalCocWarSizes.current
    val colors = LocalCocWarColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = sizes.rowTwoLine)
            .background(MaterialTheme.colorScheme.surface)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(spacing.x4),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(spacing.x2),
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(spacing.x1),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(spacing.x2),
            ) {
                Text(
                    text = displayName,
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                EventListTypeBadge(type = event.type)
                if (event.isSample) {
                    StatusChip(
                        label = stringResource(R.string.eventlist_badge_sample),
                        tone = StatusTone.Neutral,
                    )
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(spacing.x1),
            ) {
                Text(
                    text = DateTimeFormat.formatDate(event.createdAt),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                    maxLines = 1,
                )
                EventListRowSeparator()
                Text(
                    text = item.memberCount?.let { count ->
                        stringResource(R.string.eventlist_row_members, count)
                    } ?: stringResource(R.string.eventlist_row_members_unknown),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                    maxLines = 1,
                )
            }
        }
        EventListStarsResult(stars = event.clanTotalStars)
    }
}

/**
 * 右侧结果：本场总星数（有效贡献，PRD 4.7）用等宽数字右对齐，单位单独成标签。
 *
 * 数值是列表里的第二视觉层级，不抢战报名，也不占用左侧信息位。
 */
@Composable
private fun EventListStarsResult(stars: Int) {
    val colors = LocalCocWarColors.current
    Column(horizontalAlignment = Alignment.End) {
        Text(
            text = stars.toString(),
            style = CocWarNumericStyles.title,
            color = colors.textPrimary,
            textAlign = TextAlign.End,
        )
        Text(
            text = stringResource(R.string.eventlist_row_stars_unit),
            style = MaterialTheme.typography.labelSmall,
            color = colors.textSecondary,
            textAlign = TextAlign.End,
        )
    }
}

@Composable
private fun EventListRowSeparator() {
    Text(
        text = stringResource(R.string.eventlist_row_separator),
        style = MaterialTheme.typography.bodySmall,
        color = LocalCocWarColors.current.textTertiary,
    )
}

/** 类型标签：胶囊 tag，中性语气；类型已由筛选条选中态表达，这里只做行内识别标记。 */
@Composable
private fun EventListTypeBadge(type: WarType) {
    val label = stringResource(
        when (type) {
            WarType.WAR -> R.string.eventlist_type_war
            WarType.LEAGUE -> R.string.eventlist_type_league
        },
    )
    StatusChip(label = label, tone = StatusTone.Neutral)
}
