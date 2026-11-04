package com.cocwar.next.feature.identity

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import com.cocwar.next.R
import com.cocwar.next.core.ui.components.SecondaryButton
import com.cocwar.next.core.ui.theme.LocalCocWarColors
import com.cocwar.next.core.ui.theme.LocalCocWarShapes
import com.cocwar.next.core.ui.theme.LocalCocWarSizes
import com.cocwar.next.core.ui.theme.LocalSpacing
import com.cocwar.next.domain.identity.MergeSuggestion
import java.util.Locale

/**
 * 合并建议 tab（PRD FR-6.10）：
 * 只列出「名字相似且从未同场」的身份对；点合并后仍要走 FR-6.7 的完整校验与确认。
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

    val spacing = LocalSpacing.current
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = identityContentPadding(),
        verticalArrangement = Arrangement.spacedBy(spacing.x2),
    ) {
        items(
            items = content.suggestions,
            key = { "${it.first.id}-${it.second.id}" },
        ) { suggestion ->
            MergeSuggestionRow(
                suggestion = suggestion,
                onMerge = { actions.onOpenSuggestionMerge(suggestion) },
            )
        }
    }
}

@Composable
private fun MergeSuggestionRow(
    suggestion: MergeSuggestion,
    onMerge: () -> Unit,
) {
    val colors = LocalCocWarColors.current
    val shapes = LocalCocWarShapes.current
    val sizes = LocalCocWarSizes.current
    val spacing = LocalSpacing.current
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = shapes.card,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(sizes.borderWidth, colors.border),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(spacing.x3),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing.x2),
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(spacing.x1),
            ) {
                Text(
                    text = stringResource(
                        R.string.identity_suggestion_pair,
                        suggestion.first.canonicalName,
                        suggestion.second.canonicalName,
                    ),
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = stringResource(
                        R.string.identity_suggestion_similarity,
                        formatSimilarity(suggestion.similarity),
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                )
            }
            SecondaryButton(
                text = stringResource(R.string.identity_suggestion_action_merge),
                onClick = onMerge,
            )
        }
    }
}

private fun formatSimilarity(similarity: Double): String =
    String.format(Locale.ROOT, "%.0f%%", similarity.coerceIn(0.0, 1.0) * 100)
