package com.cocwar.next.feature.identity

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.cocwar.next.R
import com.cocwar.next.core.ui.components.SectionDivider
import com.cocwar.next.core.ui.components.StatusChip
import com.cocwar.next.core.ui.components.StatusTone
import com.cocwar.next.core.ui.format.DateTimeFormat
import com.cocwar.next.domain.identity.IdentityOperation
import com.cocwar.next.domain.identity.IdentityOperationType

/**
 * 操作记录 tab（PRD FR-6.10）：只读历史，便于回查改名/合并/批量纠正。
 *
 * v2.0 结构：无卡行 + 1px 分隔线，行内「身份对 + 时间/影响面 + 类型 chip」。
 */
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
        itemsIndexed(
            items = content.operations,
            key = { _, operation -> operation.id },
        ) { index, operation ->
            Column {
                if (index > 0) SectionDivider()
                OperationRow(operation = operation)
            }
        }
    }
}

@Composable
private fun OperationRow(operation: IdentityOperation) {
    IdentityListRow(
        icon = Icons.Outlined.DateRange,
        title = stringResource(
            R.string.identity_operation_pair,
            operation.sourceName,
            operation.targetName,
        ),
        secondary = DateTimeFormat.formatDateTime(operation.createdAt) +
            stringResource(R.string.identity_row_separator) +
            stringResource(R.string.identity_operation_affected, operation.affectedWarRecords),
        trailing = {
            StatusChip(label = operation.type.label(), tone = StatusTone.Neutral)
        },
    )
}

@Composable
private fun IdentityOperationType.label(): String = stringResource(
    when (this) {
        IdentityOperationType.RENAME -> R.string.identity_operation_type_rename
        IdentityOperationType.MERGE -> R.string.identity_operation_type_merge
        IdentityOperationType.BATCH_CORRECT -> R.string.identity_operation_type_batch_correct
    },
)
