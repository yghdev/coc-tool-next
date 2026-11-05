package com.cocwar.next.feature.imports

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role as SemanticsRole
import androidx.compose.ui.unit.dp
import com.cocwar.next.R
import com.cocwar.next.core.ui.theme.LocalSpacing
import com.cocwar.next.core.ui.theme.LocalCocWarSizes

/**
 * 保存前确认（PRD FR-1.5 三档闸门 0.5–0.6；默认「是新成员」）。
 *
 * 逐条二选一：「同一人，并入 X」/「是新成员，保留 Y」；未改动时一律保持默认（新成员），
 * 符合「宁可标成待确认/新建，也不要静默合并」的产品取向。
 */
@Composable
internal fun FuzzyConfirmDialog(
    confirm: FuzzyConfirmUi,
    onConfirm: (Map<Int, Boolean>) -> Unit,
    onCancel: () -> Unit,
) {
    var mergeIntoExisting by remember(confirm) { mutableStateOf(emptyMap<Int, Boolean>()) }

    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(text = stringResource(R.string.imports_fuzzy_title)) },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                Text(
                    text = stringResource(R.string.imports_fuzzy_message),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                confirm.rows.forEach { row ->
                    FuzzyRow(
                        row = row,
                        merge = mergeIntoExisting[row.rank] ?: false,
                        onChoose = { merge ->
                            mergeIntoExisting = mergeIntoExisting + (row.rank to merge)
                        },
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onConfirm(confirm.rows.associate { it.rank to (mergeIntoExisting[it.rank] ?: false) })
                },
            ) {
                Text(text = stringResource(R.string.imports_fuzzy_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onCancel) {
                Text(text = stringResource(R.string.imports_fuzzy_cancel))
            }
        },
    )
}

@Composable
private fun FuzzyRow(
    row: FuzzyConfirmRowUi,
    merge: Boolean,
    onChoose: (Boolean) -> Unit,
) {
    Column(modifier = Modifier.padding(top = LocalSpacing.current.x3)) {
        Text(
            text = stringResource(R.string.imports_row_title, row.rank, row.playerName),
            style = MaterialTheme.typography.titleSmall,
        )
        ChoiceRow(
            selected = !merge,
            text = stringResource(R.string.imports_fuzzy_keep_new, row.playerName),
            onClick = { onChoose(false) },
        )
        ChoiceRow(
            selected = merge,
            text = stringResource(R.string.imports_fuzzy_merge, row.suggestionName),
            onClick = { onChoose(true) },
        )
    }
}

@Composable
private fun ChoiceRow(
    selected: Boolean,
    text: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = LocalCocWarSizes.current.minTouchTarget)
            .selectable(
                selected = selected,
                role = SemanticsRole.RadioButton,
                onClick = onClick,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(start = LocalSpacing.current.x2),
        )
    }
}
