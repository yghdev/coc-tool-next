package com.cocwar.next.feature.roster

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import com.cocwar.next.R
import com.cocwar.next.core.ui.theme.LocalCocWarColors
import com.cocwar.next.core.ui.theme.LocalCocWarSizes
import com.cocwar.next.core.ui.theme.LocalSpacing
import com.cocwar.next.domain.model.Role
import com.cocwar.next.domain.roster.RosterBatchEntry

@Composable
internal fun ReviewLine(
    item: ReviewItem,
    onReturnDecision: (Int, Boolean) -> Unit,
    onEditEntry: (RosterBatchEntry) -> Unit,
) {
    val spacing = LocalSpacing.current
    when (item) {
        is ReviewItem.Return -> ReviewLineLayout(
            name = item.entry.name,
            trailing = roleLabel(item.entry.role),
            subtitle = stringResource(
                R.string.roster_batch_review_return_old,
                item.entry.returnCandidateName ?: "—",
            ),
            onClick = if (item.entry.sourceIndex >= 0) {
                { onEditEntry(item.entry) }
            } else {
                null
            },
        ) {
            if (item.entry.sourceIndex >= 0) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(spacing.x2),
                ) {
                    ReviewChoice(
                        text = stringResource(R.string.roster_batch_review_bind_old),
                        selected = item.entry.existingMemberId != null,
                        onClick = { onReturnDecision(item.entry.sourceIndex, true) },
                        modifier = Modifier.weight(1f),
                    )
                    ReviewChoice(
                        text = stringResource(R.string.roster_batch_review_create_new),
                        selected = item.entry.existingMemberId == null,
                        onClick = { onReturnDecision(item.entry.sourceIndex, false) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        is ReviewItem.New -> ReviewLineLayout(
            name = item.entry.name,
            trailing = roleLabel(item.entry.role),
            onClick = if (item.entry.sourceIndex >= 0) {
                { onEditEntry(item.entry) }
            } else {
                null
            },
        )

        is ReviewItem.RoleChange -> ReviewLineLayout(
            name = item.change.member.canonicalName,
            trailing = stringResource(
                R.string.roster_batch_review_role_change,
                roleLabel(item.change.from),
                roleLabel(item.change.to),
            ),
            onClick = if (item.change.sourceIndex >= 0) {
                {
                    onEditEntry(
                        RosterBatchEntry(
                            name = item.change.member.canonicalName,
                            role = item.change.to,
                            sourceIndex = item.change.sourceIndex,
                        ),
                    )
                }
            } else {
                null
            },
        )

        is ReviewItem.Removed -> ReviewLineLayout(
            name = item.member.member.canonicalName,
            trailing = roleLabel(item.member.entry.role),
            onClick = {
                onEditEntry(
                    RosterBatchEntry(
                        name = item.member.member.canonicalName,
                        role = item.member.entry.role,
                        sourceIndex = -1,
                    ),
                )
            },
        )
    }
}

@Composable
private fun ReviewLineLayout(
    name: String,
    trailing: String,
    subtitle: String? = null,
    onClick: (() -> Unit)? = null,
    footer: @Composable (() -> Unit)? = null,
) {
    val spacing = LocalSpacing.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (onClick != null) {
                    Modifier.clickable(onClick = onClick)
                } else {
                    Modifier
                },
            )
            .padding(vertical = spacing.x3),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = name,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.weight(0.05f))
            Text(
                text = trailing,
                style = MaterialTheme.typography.bodyMedium,
                color = LocalCocWarColors.current.textSecondary,
                textAlign = TextAlign.End,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        subtitle?.let {
            Text(
                text = it,
                style = MaterialTheme.typography.bodySmall,
                color = LocalCocWarColors.current.textSecondary,
                modifier = Modifier.padding(top = spacing.x1),
            )
        }
        footer?.invoke()
    }
}

@Composable
private fun ReviewChoice(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        modifier = modifier.heightIn(min = LocalCocWarSizes.current.minTouchTarget),
        label = {
            Text(
                text = text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
    )
}