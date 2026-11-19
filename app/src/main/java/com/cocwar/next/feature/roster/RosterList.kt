package com.cocwar.next.feature.roster

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role as SemanticsRole
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import com.cocwar.next.R
import com.cocwar.next.core.ui.components.SectionCard
import com.cocwar.next.core.ui.components.SectionDivider
import com.cocwar.next.core.ui.components.pressScale
import com.cocwar.next.core.ui.components.SectionHeader
import com.cocwar.next.core.ui.components.StatusChip
import com.cocwar.next.core.ui.components.StatusTone
import com.cocwar.next.core.ui.theme.LocalCocWarColors
import com.cocwar.next.core.ui.theme.LocalCocWarShapes
import com.cocwar.next.core.ui.theme.LocalCocWarSizes
import com.cocwar.next.core.ui.theme.LocalSpacing
import com.cocwar.next.core.ui.theme.pageHorizontalPadding
import com.cocwar.next.domain.model.Role
import com.cocwar.next.domain.model.RosterMember

/**
 * 花名册列表（PRD FR-6.1）。
 *
 * v2.0 形态（UI-DESIGN-SPEC 4.1.1）：**一张白卡内的行 + 1px 分隔线**，最后一行不画线。
 * 排序由 domain `RosterOrdering.sorted` 决定（职位等级 → sortOrder → memberId），本组件不重排。
 *
 * 50 人上限（PRD FR-6.2）下整卡一次成组：不用 LazyColumn（白卡视觉需要整体圆角描边，
 * 且嵌套滚动会与左滑手势冲突），50 行全量组合的重组成本可接受。
 * 真正的风险是**多行同时滑开**——用 `swipingMemberId` 锁保证同一时刻只有一行可滑
 * （一行开始滑动时其它行 `enableDismissFromEndToStart = false`），复位时序因此收敛。
 *
 * 行内交互：点行看成员详情；点职位标签改职位；**左滑（EndToStart）移出**。
 * 行内不再常驻垃圾桶图标——移出的可见入口在「成员详情」弹层（手势不是唯一路径）。
 */
@Composable
internal fun RosterList(
    members: List<RosterMember>,
    onOpenDetail: (RosterMember) -> Unit,
    onOpenRolePicker: (RosterMember) -> Unit,
    onRequestRemove: (RosterMember) -> Unit,
) {
    // 一次只允许一行滑开：记下当前正在滑的成员 id，其它行把手势关掉。
    var swipingMemberId by remember { mutableStateOf<Long?>(null) }
    SectionCard(contentPadding = PaddingValues()) {
        members.forEachIndexed { index, row ->
            SwipeToRemoveRow(
                row = row,
                swipingEnabled = swipingMemberId == null || swipingMemberId == row.member.id,
                onSwipeStart = { swipingMemberId = row.member.id },
                onSwipeEnd = { if (swipingMemberId == row.member.id) swipingMemberId = null },
                onOpenDetail = { onOpenDetail(row) },
                onOpenRolePicker = { onOpenRolePicker(row) },
                onRequestRemove = { onRequestRemove(row) },
            )
            if (index != members.lastIndex) {
                SectionDivider(inset = true)
            }
        }
    }
}

/**
 * 左滑移出行（M3 `SwipeToDismissBox`）。
 *
 * - 只开放 EndToStart，从右往左；阈值到达后不直接删，而是回调页面弹移出确认框。
 * - `confirmValueChange` 拦住锚点，`LaunchedEffect` 里复位行并回调，取消后不留残影。
 * - 背景只在滑动时露出危险色 + 删除图标 + 文字，平时完全不可见。
 */
@Composable
private fun SwipeToRemoveRow(
    row: RosterMember,
    swipingEnabled: Boolean,
    onSwipeStart: () -> Unit,
    onSwipeEnd: () -> Unit,
    onOpenDetail: () -> Unit,
    onOpenRolePicker: () -> Unit,
    onRequestRemove: () -> Unit,
) {
    val colors = LocalCocWarColors.current
    val sizes = LocalCocWarSizes.current
    val spacing = LocalSpacing.current
    var pendingConfirm by remember(row.member.id) { mutableStateOf(false) }
    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            if (value == SwipeToDismissBoxValue.EndToStart) {
                pendingConfirm = true
                onSwipeStart()
                false
            } else {
                if (value == SwipeToDismissBoxValue.Settled) onSwipeEnd()
                true
            }
        },
    )

    LaunchedEffect(pendingConfirm) {
        if (!pendingConfirm) return@LaunchedEffect
        onRequestRemove()
        // reset() 是 suspend 动画，被新手势打断会抛 CancellationException（LA-06）；
        // 必须用 finally 保证状态清理与滑动锁释放，否则滑动功能永久卡死。
        try {
            dismissState.reset()
        } finally {
            pendingConfirm = false
            onSwipeEnd()
        }
    }

    SwipeToDismissBox(
        state = dismissState,
        enableDismissFromStartToEnd = false,
        enableDismissFromEndToStart = swipingEnabled,
        backgroundContent = {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .background(colors.errorContainer)
                    .padding(horizontal = spacing.x4),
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
                    text = stringResource(R.string.roster_swipe_remove_hint),
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.onErrorContainer,
                )
            }
        },
    ) {
        RosterRow(
            row = row,
            onOpenDetail = onOpenDetail,
            onOpenRolePicker = onOpenRolePicker,
        )
    }
}

/**
 * 成员行：名称 + 职位标签（可点改职位），行尾 chevron 指示可进详情。
 *
 * 行高 `rowTwoLine`（72dp）；**没有常驻移出按钮**（见 [SwipeToRemoveRow]）。
 * chevron 是纯装饰（读屏语义由行点击承担）。
 */
@Composable
private fun RosterRow(
    row: RosterMember,
    onOpenDetail: () -> Unit,
    onOpenRolePicker: () -> Unit,
) {
    val spacing = LocalSpacing.current
    val sizes = LocalCocWarSizes.current
    val colors = LocalCocWarColors.current
    val memberName = row.member.canonicalName
    // v2.5：头像 + 姓名 + 职位同行，单行 56dp（稿子形态）；职位改到行尾，不再占第二行。
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = sizes.rowSingleLine)
            .background(MaterialTheme.colorScheme.surface)
            .clickable(role = SemanticsRole.Button, onClick = onOpenDetail)
            .padding(horizontal = spacing.x4, vertical = spacing.x2),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(spacing.x3),
    ) {
        MemberAvatar(name = memberName)
        Text(
            text = memberName,
            style = MaterialTheme.typography.titleMedium,
            color = colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (row.entry.role != Role.MEMBER) {
            RoleChip(
                role = row.entry.role,
                memberName = memberName,
                onClick = onOpenRolePicker,
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
            contentDescription = null,
            modifier = Modifier.size(sizes.chevronSize),
            tint = colors.textTertiary,
        )
    }
}

/** 首字头像（稿子形态）：姓名的第一个字，圆形浅底；纯装饰，不参与读屏。 */
@Composable
private fun MemberAvatar(name: String) {
    val colors = LocalCocWarColors.current
    val shapes = LocalCocWarShapes.current
    val spacing = LocalSpacing.current
    val sizes = LocalCocWarSizes.current
    val diameter = sizes.iconLarge + spacing.x1
    Box(
        modifier = Modifier
            .size(diameter)
            .background(color = colors.surfaceSecondary, shape = shapes.circle),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = name.take(1),
            style = MaterialTheme.typography.labelLarge,
            color = colors.textSecondary,
        )
    }
}

/** 职位标签：同时用文字与颜色表达，点击打开改职位弹层（FR-6.3）。按下只缩放，不画矩形 ripple。 */
@Composable
internal fun RoleChip(
    role: Role,
    memberName: String,
    onClick: () -> Unit,
) {
    val description = stringResource(R.string.roster_role_picker_action, memberName)
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .heightIn(min = LocalCocWarSizes.current.minTouchTarget)
            .semantics { contentDescription = description }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = SemanticsRole.Button,
                onClick = onClick,
            )
            .pressScale(interactionSource),
        contentAlignment = Alignment.Center,
    ) {
        StatusChip(
            label = roleLabel(role),
            tone = roleTone(role),
        )
    }
}

/** 职位文案（PRD 附录 A：首领 / 副首领 / 长老 / 成员）。 */
@Composable
internal fun roleLabel(role: Role): String = stringResource(
    when (role) {
        Role.LEADER -> R.string.roster_role_leader
        Role.CO_LEADER -> R.string.roster_role_co_leader
        Role.ELDER -> R.string.roster_role_elder
        Role.MEMBER -> R.string.roster_role_member
    },
)

/** 职位语气色：文字始终在位，颜色只做辅助（UI-DESIGN-SPEC 2.2 规则 7）。 */
internal fun roleTone(role: Role): StatusTone = StatusTone.Neutral // v2.5：职位只做中性标签，颜色噪音留给数据

/**
 * 分组列表：分组头「在册 N / 50 人」+ 白卡内的成员行（PRD FR-6.1）。
 *
 * 移出后成员不再留在花名册里（历史保留在战报），因此页面只有「在册」一个分组；
 * 分组头同时承担在册人数，避免页头再单独占一行。
 */
@Composable
internal fun RosterGroupedList(
    rosterCount: Int,
    members: List<RosterMember>,
    onOpenDetail: (RosterMember) -> Unit,
    onOpenRolePicker: (RosterMember) -> Unit,
    onRequestRemove: (RosterMember) -> Unit,
) {
    val spacing = LocalSpacing.current
    val horizontalPadding = pageHorizontalPadding(LocalConfiguration.current.screenWidthDp)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = horizontalPadding, vertical = spacing.x3),
        verticalArrangement = Arrangement.spacedBy(spacing.x2),
    ) {
        SectionHeader(title = stringResource(R.string.roster_subtitle, rosterCount))
        RosterList(
            members = members,
            onOpenDetail = onOpenDetail,
            onOpenRolePicker = onOpenRolePicker,
            onRequestRemove = onRequestRemove,
        )
    }
}
