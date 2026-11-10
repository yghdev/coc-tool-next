package com.cocwar.next.feature.identity

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Person
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.cocwar.next.R
import com.cocwar.next.core.ui.components.SectionDivider
import com.cocwar.next.core.ui.components.StatusChip
import com.cocwar.next.core.ui.components.StatusTone
import com.cocwar.next.domain.identity.MergeSuggestion
import java.util.Locale

/**
 * 合并建议 tab（PRD FR-6.10）：
 * 只列出「名字相似且从未同场」的身份对；点行进入 FR-6.7 的完整校验与确认。
 *
 * v2.0 结构：无卡行 + 1px 分隔线，行内只有「身份对 + 相似度」，动作靠整行点击。
 */
@Composable
internal fun IdentitySuggestionTab(
    content: IdentityUiState.Content,
    actions: IdentityActions,
    modifier: Modifier = Modifier,
) {
    if (content.suggestions.isEmpty()) {
        IdentityTabEmpty(
            title = stringResource(R.string.identity_suggestions_empty_title),
            description = stringResource(R.string.identity_suggestions_empty_description),
            modifier = modifier,
        )
        return
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = identityContentPadding(),
    ) {
        itemsIndexed(
            items = content.suggestions,
            key = { _, suggestion -> "${suggestion.first.id}-${suggestion.second.id}" },
        ) { index, suggestion ->
            Column {
                if (index > 0) SectionDivider()
                MergeSuggestionRow(
                    suggestion = suggestion,
                    onMerge = { actions.onOpenSuggestionMerge(suggestion) },
                )
            }
        }
    }
}

@Composable
private fun MergeSuggestionRow(
    suggestion: MergeSuggestion,
    onMerge: () -> Unit,
) {
    IdentityListRow(
        icon = Icons.Outlined.Person,
        title = stringResource(
            R.string.identity_suggestion_pair,
            suggestion.first.canonicalName,
            suggestion.second.canonicalName,
        ),
        secondary = stringResource(
            R.string.identity_suggestion_similarity,
            formatSimilarity(suggestion.similarity),
        ),
        onClick = onMerge,
        showChevron = true,
        trailing = {
            StatusChip(
                label = stringResource(R.string.identity_chip_suggested_merge),
                tone = StatusTone.Info,
            )
        },
    )
}

private fun formatSimilarity(similarity: Double): String =
    String.format(Locale.ROOT, "%.0f%%", similarity.coerceIn(0.0, 1.0) * 100)
