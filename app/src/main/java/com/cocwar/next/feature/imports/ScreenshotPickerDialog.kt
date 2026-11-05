package com.cocwar.next.feature.imports

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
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
import com.cocwar.next.R
import com.cocwar.next.core.platform.capture.ScreenshotEntry
import com.cocwar.next.core.ui.theme.LocalCocWarSizes
import com.cocwar.next.core.ui.theme.LocalSpacing

/**
 * 从「截图图库」选图（供云端识别使用）。
 *
 * 为什么需要它：截图存在应用私有目录，系统相册看不到，系统图片选择器也选不到。
 * 滚动截屏的产物必须经过这个入口才能进入「识别 → 预览 → 保存」链路。
 *
 * 最多选 [maxSelection] 张（与云端一次上传上限一致），按时间倒序展示。
 */
@Composable
internal fun ScreenshotPickerDialog(
    entries: List<ScreenshotEntry>,
    maxSelection: Int,
    onConfirm: (List<String>) -> Unit,
    onDismiss: () -> Unit,
) {
    val spacing = LocalSpacing.current
    val sizes = LocalCocWarSizes.current
    var selected by remember(entries) { mutableStateOf<Set<String>>(emptySet()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = stringResource(R.string.imports_pick_from_gallery_title)) },
        text = {
            if (entries.isEmpty()) {
                Text(text = stringResource(R.string.imports_pick_from_gallery_empty))
            } else {
                LazyColumn(
                    modifier = Modifier.heightIn(max = sizes.stateIconSize * DEFAULT_MAX_HEIGHT_RATIO),
                    verticalArrangement = Arrangement.spacedBy(spacing.x1),
                ) {
                    items(items = entries, key = { it.fileName }) { entry ->
                        val checked = entry.fileName in selected
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = sizes.minTouchTarget)
                                .clickable {
                                    selected = if (checked) {
                                        selected - entry.fileName
                                    } else if (selected.size >= maxSelection) {
                                        selected
                                    } else {
                                        selected + entry.fileName
                                    }
                                }
                                .padding(vertical = spacing.x1),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(checked = checked, onCheckedChange = null)
                            Column(modifier = Modifier.padding(start = spacing.x2)) {
                                Text(
                                    text = com.cocwar.next.feature.gallery.formatCapturedAt(entry.capturedAtMillis),
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                                Text(
                                    text = com.cocwar.next.feature.gallery.formatSize(entry.sizeBytes),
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
            TextButton(
                onClick = { onConfirm(selected.toList()) },
                enabled = selected.isNotEmpty(),
            ) {
                Text(text = stringResource(R.string.imports_pick_from_gallery_confirm, selected.size))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.imports_pick_from_gallery_cancel))
            }
        },
    )
}

private const val DEFAULT_MAX_HEIGHT_RATIO = 5
