package com.cocwar.next.feature.roster

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.cocwar.next.R
import com.cocwar.next.core.ui.components.SectionCard
import com.cocwar.next.core.ui.components.SectionDivider
import com.cocwar.next.domain.model.RosterMember
import com.cocwar.next.domain.roster.RosterBatchEntry
import com.cocwar.next.domain.roster.RosterRoleChange

internal sealed interface ReviewItem {
    val key: String

    data class Return(val entry: RosterBatchEntry) : ReviewItem {
        override val key: String get() = "return-" + entry.sourceIndex + "-" + entry.name
    }

    data class New(val entry: RosterBatchEntry) : ReviewItem {
        override val key: String get() = "new-" + entry.sourceIndex + "-" + entry.name
    }

    data class RoleChange(val change: RosterRoleChange) : ReviewItem {
        override val key: String get() = "role-" + change.member.id
    }

    data class Removed(val member: RosterMember) : ReviewItem {
        override val key: String get() = "removed-" + member.member.id
    }
}

internal data class ReviewSection(
    val key: String,
    val titleRes: Int,
    val items: List<ReviewItem>,
)

@Composable
internal fun ReviewSectionCard(
    section: ReviewSection,
    onReturnDecision: (Int, Boolean) -> Unit,
    onEditEntry: (RosterBatchEntry) -> Unit,
) {
    SectionCard(title = stringResource(section.titleRes)) {
        section.items.forEachIndexed { index, item ->
            ReviewLine(
                item = item,
                onReturnDecision = onReturnDecision,
                onEditEntry = onEditEntry,
            )
            if (index != section.items.lastIndex) SectionDivider(inset = true)
        }
    }
}