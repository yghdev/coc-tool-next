package com.cocwar.next.feature.identity

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.cocwar.next.R
import com.cocwar.next.core.ui.components.StatusChip
import com.cocwar.next.core.ui.components.StatusTone
import com.cocwar.next.core.ui.format.DateTimeFormat
import com.cocwar.next.core.ui.theme.LocalCocWarColors
import com.cocwar.next.core.ui.theme.LocalSpacing
import com.cocwar.next.domain.identity.IdentityOperation
import com.cocwar.next.domain.identity.IdentityOperationType

/** 操作记录 tab（PRD FR-6.10）：只读历史，便于回查改名/合并/批量纠正。 */
@Composable
internal fun IdentityOperationTab(
    content: IdentityUiState.Content,
    modifier: Modifier = Modifier,
) {
    if (content.operations.isEmpty()) {
        IdentityTabEmpty(
            title = stringResource(R.string.identity_operations_empty_title),
            description = stringResource(R.string.identity_operations_empty_description),
            modifier = modifier,
        )
        return
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = identityContentPadding(),
    ) {
        items(items = content.operations, key = { it.id }) { operation ->
            OperationRow(operation = operation)
            HorizontalDivider()
        }
    }
}

@Composable
private fun OperationRow(operation: IdentityOperation) {
    val colors = LocalCocWarColors.current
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
        ) {
            StatusChip(label = operation.type.label(), tone = StatusTone.Neutral)
            Spacer(modifier = Modifier.weight(1f))
            Text(
                text = DateTimeFormat.formatDateTime(operation.createdAt),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
            )
        }
        Text(
            text = stringResource(
                R.string.identity_operation_pair,
                operation.sourceName,
                operation.targetName,
            ),
            style = MaterialTheme.typography.bodyLarge,
        )
        Text(
            text = stringResource(
                R.string.identity_operation_affected,
                operation.affectedWarRecords,
            ),
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary,
        )
    }
}

@Composable
private fun IdentityOperationType.label(): String = stringResource(
    when (this) {
        IdentityOperationType.RENAME -> R.string.identity_operation_type_rename
        IdentityOperationType.MERGE -> R.string.identity_operation_type_merge
        IdentityOperationType.BATCH_CORRECT -> R.string.identity_operation_type_batch_correct
    },
)
