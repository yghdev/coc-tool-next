package com.cocwar.next.feature.identity

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.cocwar.next.R
import com.cocwar.next.core.ui.components.SectionDivider
import com.cocwar.next.core.ui.components.StatusChip
import com.cocwar.next.core.ui.components.StatusTone
import com.cocwar.next.core.ui.theme.LocalCocWarColors
import com.cocwar.next.core.ui.theme.LocalCocWarSizes
import com.cocwar.next.core.ui.theme.LocalSpacing
import com.cocwar.next.domain.model.Member

/**
 * 全部成员 tab（PRD FR-6.6 / 6.7 的入口）：无卡行列表。
 *
 * 搜索不再是常驻控件：顶栏搜索图标进入 [IdentitySearchPage]（同一路由内的搜索态），
 * tab 正文只留列表，首屏高度全部让给数据。
 */
@Composable
internal fun IdentityMemberTab(
    content: IdentityUiState.Content,
    actions: IdentityActions,
    modifier: Modifier = Modifier,
) {
    if (content.members.isEmpty()) {
        IdentityTabEmpty(
            title = stringResource(R.string.identity_member_list_empty_title),
            description = stringResource(R.string.identity_member_list_empty_description),
            modifier = modifier,
        )
    } else {
        IdentityMemberList(
            members = content.members,
            rosterMemberIds = content.rosterMemberIds,
            onOpenRename = actions.onOpenRename,
            onOpenMergeTargetPicker = actions.onOpenMergeTargetPicker,
            modifier = modifier,
        )
    }
}

/**
 * 成员身份行列表：全部成员 tab 与搜索页共用同一渲染（搜索只换数据来源，样式不变）。
 *
 * @param members 已过滤的成员列表
 * @param rosterMemberIds 在册成员 id（行内「在册 / 已离队」chip）
 */
@Composable
internal fun IdentityMemberList(
    members: List<Member>,
    rosterMemberIds: Set<Long>,
    onOpenRename: (Member) -> Unit,
    onOpenMergeTargetPicker: (Member) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = identityContentPadding(),
    ) {
        itemsIndexed(
            items = members,
            key = { _, member -> member.id },
        ) { index, member ->
            Column {
                if (index > 0) SectionDivider()
                MemberRow(
                    member = member,
                    inRoster = member.id in rosterMemberIds,
                    onRename = { onOpenRename(member) },
                    onMerge = { onOpenMergeTargetPicker(member) },
                )
            }
        }
    }
}

@Composable
private fun MemberRow(
    member: Member,
    inRoster: Boolean,
    onRename: () -> Unit,
    onMerge: () -> Unit,
) {
    val colors = LocalCocWarColors.current
    val sizes = LocalCocWarSizes.current
    val spacing = LocalSpacing.current
    var menuOpen by remember { mutableStateOf(false) }

    IdentityListRow(
        icon = Icons.Outlined.Person,
        title = member.canonicalName,
        trailing = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(spacing.x1),
            ) {
                StatusChip(
                    label = stringResource(
                        if (inRoster) {
                            R.string.identity_member_in_roster
                        } else {
                            R.string.identity_member_departed
                        },
                    ),
                    tone = if (inRoster) StatusTone.Positive else StatusTone.Neutral,
                )
                Box {
                    IconButton(
                        onClick = { menuOpen = true },
                        modifier = Modifier.size(sizes.minTouchTarget),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.MoreVert,
                            contentDescription = stringResource(R.string.identity_member_more_actions),
                            tint = colors.textTertiary,
                        )
                    }
                    DropdownMenu(
                        expanded = menuOpen,
                        onDismissRequest = { menuOpen = false },
                    ) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.identity_member_action_rename)) },
                            onClick = {
                                menuOpen = false
                                onRename()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.identity_member_action_merge)) },
                            onClick = {
                                menuOpen = false
                                onMerge()
                            },
                        )
                    }
                }
            }
        },
    )
}
