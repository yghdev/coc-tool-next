package com.cocwar.next.feature.roster

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.cocwar.next.R
import com.cocwar.next.core.ui.theme.LocalSpacing
import com.cocwar.next.feature.gallery.formatCapturedAt

/** 花名册截图批次选择：只列图库中已分类为 ROSTER 的批次。 */
@Composable
internal fun RosterScreenshotPickerDialog(
    state: RosterScreenshotUiState,
    onSelect: (RosterScreenshotBatch) -> Unit,
    onDismiss: () -> Unit,
) {
    val spacing = LocalSpacing.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.roster_screenshot_picker_title)) },
        text = {
            if (state.batches.isEmpty()) {
                Text(
                    text = stringResource(R.string.roster_screenshot_picker_empty),
                    style = MaterialTheme.typography.bodyMedium,
                )
            } else {
                Column(
                    modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(spacing.x1),
                ) {
                    state.batches.forEach { batch ->
                        TextButton(
                            onClick = { onSelect(batch) },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    text = formatCapturedAt(batch.capturedAtMillis),
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                                Text(
                                    text = stringResource(R.string.roster_screenshot_picker_count, batch.count),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.roster_screenshot_picker_close))
            }
        },
    )
}
