package com.cocwar.next.feature.identity

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import com.cocwar.next.R
import com.cocwar.next.core.ui.components.StatusChip
import com.cocwar.next.core.ui.components.StatusTone
import com.cocwar.next.core.ui.theme.LocalSpacing
import com.cocwar.next.domain.model.Member

/**
 * 全部成员 tab（PRD FR-6.6 / 6.7 的入口）：
 * 每个身份一行，提供「改名」「合并到…」；在册/已离队用文字 + 颜色双表达。
 */
@Composable
internal fun IdentityMemberTab(
    content: IdentityUiState.Content,
    actions: IdentityActions,
    modifier: Modifier = Modifier,
) {
    val spacing = LocalSpacing.current
    Column(modifier = modifier.fillMaxSize()) {
        OutlinedTextField(
            value = content.memberSearch,
            onValueChange = actions.onMemberSearchChange,
            label = { Text(stringResource(R.string.identity_member_search_label)) },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .padding(identityContentPadding()),
        )
        if (content.members.isEmpty()) {
            Box(modifier = Modifier.weight(1f)) {
                IdentityTabEmpty(
                    title = stringResource(R.string.identity_member_empty),
                    description = stringResource(R.string.identity_member_empty_description),
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = identityContentPadding(),
            ) {
                items(items = content.members, key = { it.id }) { member ->
                    MemberRow(
                        member = member,
                        inRoster = member.id in content.rosterMemberIds,
                        onRename = { actions.onOpenRename(member) },
                        onMerge = { actions.onOpenMergeTargetPicker(member) },
                    )
                    HorizontalDivider()
                }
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
    val spacing = LocalSpacing.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = spacing.x2),
        verticalArrangement = Arrangement.spacedBy(spacing.x1),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing.x2),
        ) {
            Text(
                text = member.canonicalName,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            StatusChip(
                label = stringResource(
                    if (inRoster) R.string.identity_member_in_roster else R.string.identity_member_departed,
                ),
                tone = if (inRoster) StatusTone.Positive else StatusTone.Neutral,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(spacing.x2)) {
            TextButton(onClick = onRename) {
                Text(stringResource(R.string.identity_member_action_rename))
            }
            TextButton(onClick = onMerge) {
                Text(stringResource(R.string.identity_member_action_merge))
            }
        }
    }
}
