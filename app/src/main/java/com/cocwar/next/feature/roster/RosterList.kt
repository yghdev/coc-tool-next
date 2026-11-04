package com.cocwar.next.feature.roster

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role as SemanticsRole
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import com.cocwar.next.R
import com.cocwar.next.core.ui.components.StatusChip
import com.cocwar.next.core.ui.components.StatusTone
import com.cocwar.next.core.ui.theme.LocalCocWarSizes
import com.cocwar.next.core.ui.theme.LocalSpacing
import com.cocwar.next.core.ui.theme.pageHorizontalPadding
import com.cocwar.next.domain.model.Role
import com.cocwar.next.domain.model.RosterMember

/**
 * 花名册列表（PRD FR-6.1）。
 *
 * 排序由 domain `RosterOrdering.sorted` 决定（职位等级 → sortOrder → memberId），本组件不重排。
 * 行内交互：点行看成员详情；点职位标签改职位；行尾移出（确认后执行并支持撤销）。
 */
@Composable
internal fun RosterList(
    members: List<RosterMember>,
    onOpenDetail: (RosterMember) -> Unit,
    onOpenRolePicker: (RosterMember) -> Unit,
    onRequestRemove: (RosterMember) -> Unit,
) {
    val spacing = LocalSpacing.current
    val configuration = LocalConfiguration.current
    val horizontalPadding = pageHorizontalPadding(configuration.screenWidthDp)
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = horizontalPadding,
            end = horizontalPadding,
            top = spacing.x2,
            bottom = spacing.x7,
        ),
        verticalArrangement = Arrangement.spacedBy(spacing.x2),
    ) {
        items(items = members, key = { it.member.id }) { row ->
            RosterRow(
                row = row,
                onOpenDetail = { onOpenDetail(row) },
                onOpenRolePicker = { onOpenRolePicker(row) },
                onRequestRemove = { onRequestRemove(row) },
            )
        }
    }
}

@Composable
private fun RosterRow(
    row: RosterMember,
    onOpenDetail: () -> Unit,
    onOpenRolePicker: () -> Unit,
    onRequestRemove: () -> Unit,
) {
    val spacing = LocalSpacing.current
    val sizes = LocalCocWarSizes.current
    val memberName = row.member.canonicalName
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpenDetail)
            .padding(horizontal = spacing.x3, vertical = spacing.x2),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = memberName,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.size(spacing.x1))
            RoleChip(
                role = row.entry.role,
                memberName = memberName,
                onClick = onOpenRolePicker,
            )
        }
        IconButton(
            onClick = onRequestRemove,
            modifier = Modifier.size(sizes.minTouchTarget),
        ) {
            Icon(
                imageVector = Icons.Outlined.Delete,
                contentDescription = stringResource(R.string.roster_remove_description, memberName),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** 职位标签：同时用文字与颜色表达，点击打开改职位弹层（FR-6.3）。 */
@Composable
internal fun RoleChip(
    role: Role,
    memberName: String,
    onClick: () -> Unit,
) {
    val description = stringResource(R.string.roster_role_picker_action, memberName)
    Box(
        modifier = Modifier
            .semantics { contentDescription = description }
            .clickable(role = SemanticsRole.Button, onClick = onClick),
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
internal fun roleTone(role: Role): StatusTone = when (role) {
    Role.LEADER -> StatusTone.Positive
    Role.CO_LEADER -> StatusTone.Info
    Role.ELDER -> StatusTone.Selected
    Role.MEMBER -> StatusTone.Neutral
}
