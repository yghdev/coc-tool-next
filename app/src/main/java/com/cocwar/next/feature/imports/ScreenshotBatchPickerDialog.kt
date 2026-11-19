package com.cocwar.next.feature.imports

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.cocwar.next.R
import com.cocwar.next.core.ui.components.ScreenshotThumbnail
import com.cocwar.next.core.ui.theme.LocalCocWarColors
import com.cocwar.next.core.ui.theme.LocalCocWarSizes
import com.cocwar.next.core.ui.theme.LocalSpacing
import com.cocwar.next.feature.gallery.formatCapturedAt

/**
 * 整批选择器（UI-DESIGN-SPEC 7.7.3）：一批只允许整体选中。
 *
 * 一次滚动截屏就是一批：只能点某一批，点完整批替换（不允许跨批次混选、也不剔除单帧）。
 */
@Composable
internal fun ScreenshotBatchPickerDialog(
    batches: List<ScreenshotBatchUi>,
    selectedGroupId: String?,
    onSelect: (String) -> Unit,
    onPickFromAlbum: () -> Unit,
    onDismiss: () -> Unit,
    /** 已导入批次 → 第 N 场（阶段3B）：这些行显示「已导入 · 第 N 场」并禁止再选。 */
    importedBatches: Map<String, Int> = emptyMap(),
) {
    val spacing = LocalSpacing.current
    val sizes = LocalCocWarSizes.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = stringResource(R.string.imports_batch_picker_title)) },
        text = {
            if (batches.isEmpty()) {
                Text(text = stringResource(R.string.imports_batch_picker_empty))
            } else {
                Column {
                    LazyColumn(
                        modifier = Modifier.heightIn(max = PICKER_MAX_HEIGHT),
                        verticalArrangement = Arrangement.spacedBy(spacing.x1),
                    ) {
                        items(items = batches, key = { it.groupId }) { batch ->
                            BatchRow(
                                batch = batch,
                                selected = batch.groupId == selectedGroupId,
                                importedOrdinal = importedBatches[batch.groupId],
                                onClick = { onSelect(batch.groupId) },
                            )
                        }
                    }
                    Text(
                        text = stringResource(R.string.imports_batch_picker_note),
                        style = MaterialTheme.typography.labelSmall,
                        color = LocalCocWarColors.current.textTertiary,
                        modifier = Modifier.padding(top = spacing.x2),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.imports_batch_picker_close))
            }
        },
        dismissButton = {
            TextButton(onClick = onPickFromAlbum) {
                Text(text = stringResource(R.string.imports_batch_picker_album))
            }
        },
    )
}

/** 一批一行：首帧缩略图 + 时间 + 张数；已导入批次额外一行「已导入 · 第 N 场」且不可再选。 */
@Composable
private fun BatchRow(
    batch: ScreenshotBatchUi,
    selected: Boolean,
    importedOrdinal: Int?,
    onClick: () -> Unit,
) {
    val spacing = LocalSpacing.current
    val sizes = LocalCocWarSizes.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = sizes.minTouchTarget)
            .clickable(enabled = importedOrdinal == null, onClick = onClick)
            .padding(vertical = spacing.x1),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ScreenshotThumbnail(
            path = batch.frames.firstOrNull()?.path,
            modifier = Modifier.size(ROW_THUMBNAIL_WIDTH, ROW_THUMBNAIL_HEIGHT),
        )
        Column(modifier = Modifier.weight(1f).padding(start = spacing.x2)) {
            Text(
                text = formatCapturedAt(batch.capturedAtMillis),
                style = MaterialTheme.typography.titleSmall,
                // 已导入的批次整行降为次要色：不可点的行不能和可点的看起来一样。
                color = if (importedOrdinal == null) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    LocalCocWarColors.current.textTertiary
                },
            )
            Text(
                text = stringResource(R.string.imports_batch_row_count, batch.count),
                style = MaterialTheme.typography.labelSmall,
                color = LocalCocWarColors.current.textTertiary,
            )
            if (importedOrdinal != null) {
                Text(
                    text = stringResource(R.string.imports_batch_imported, importedOrdinal),
                    style = MaterialTheme.typography.labelSmall,
                    color = LocalCocWarColors.current.textSecondary,
                )
            }
        }
        RadioButton(selected = selected, onClick = null, enabled = importedOrdinal == null)
    }
}

/** 选择器列表最大高度：约 4 行，超过内部滚动。 */
private val PICKER_MAX_HEIGHT = 260.dp

private val ROW_THUMBNAIL_WIDTH = 36.dp

private val ROW_THUMBNAIL_HEIGHT = 48.dp
