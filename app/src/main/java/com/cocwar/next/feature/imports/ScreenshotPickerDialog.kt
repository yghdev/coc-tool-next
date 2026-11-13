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
import com.cocwar.next.core.platform.capture.ScreenshotGroup
import com.cocwar.next.core.platform.capture.ScreenshotGrouping
import com.cocwar.next.core.ui.theme.LocalCocWarSizes
import com.cocwar.next.core.ui.theme.LocalSpacing

/**
 * 从「截图图库」选图（供云端识别使用）。
 *
 * 为什么需要它：截图存在应用私有目录，系统相册看不到，系统图片选择器也选不到。
 * 滚动截屏的产物必须经过这个入口才能进入「识别 → 预览 → 保存」链路。
 *
 * 按「一次滚动截屏」分组展示：组头可一键选中整组（识别一场战报通常就是一组），
 * 组内仍可逐张勾选，便于剔除截坏的帧。最多选 [maxSelection] 张（云端一次上传上限）。
 */
@Composable
internal fun ScreenshotPickerDialog(
    entries: List<ScreenshotEntry>,
    maxSelection: Int,
    onConfirm: (List<String>) -> Unit,
    onDismiss: () -> Unit,
    purpose: ScreenshotPickerPurpose = ScreenshotPickerPurpose.CLOUD_OCR,
    onPickFromAlbum: (() -> Unit)? = null,
) {
    val spacing = LocalSpacing.current
    val sizes = LocalCocWarSizes.current
    var selected by remember(entries) { mutableStateOf<Set<String>>(emptySet()) }
    val groups = remember(entries) { ScreenshotGrouping.group(entries) }

    fun toggleFiles(files: List<String>) {
        val alreadySelected = files.all { it in selected }
        selected = if (alreadySelected) {
            selected - files.toSet()
        } else {
            val room = (maxSelection - selected.size).coerceAtLeast(0)
            selected + files.filterNot { it in selected }.take(room)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(
                    if (purpose == ScreenshotPickerPurpose.SHARE_TO_AI) {
                        R.string.imports_pick_from_gallery_share_title
                    } else {
                        R.string.imports_pick_from_gallery_title
                    },
                ),
            )
        },
        text = {
            if (entries.isEmpty()) {
                Text(text = stringResource(R.string.imports_pick_from_gallery_empty))
            } else {
                LazyColumn(
                    modifier = Modifier.heightIn(max = sizes.stateIconSize * DEFAULT_MAX_HEIGHT_RATIO),
                    verticalArrangement = Arrangement.spacedBy(spacing.x1),
                ) {
                    groups.forEach { group ->
                        if (!group.isSingle) {
                            item(key = "group_${group.groupId}") {
                                GroupRow(
                                    group = group,
                                    checked = group.entries.all { it.fileName in selected },
                                    onClick = { toggleFiles(group.entries.map { it.fileName }) },
                                )
                            }
                        }
                        items(items = group.entries, key = { it.fileName }) { entry ->
                            FrameRow(
                                entry = entry,
                                checked = entry.fileName in selected,
                                showIndex = !group.isSingle,
                                index = group.entries.indexOf(entry) + 1,
                                onClick = { toggleFiles(listOf(entry.fileName)) },
                            )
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
                Text(
                    text = if (purpose == ScreenshotPickerPurpose.SHARE_TO_AI) {
                        stringResource(R.string.imports_pick_from_gallery_share_confirm, selected.size)
                    } else {
                        stringResource(R.string.imports_pick_from_gallery_confirm, selected.size)
                    },
                )
            }
        },
        dismissButton = {
            Row {
                if (onPickFromAlbum != null) {
                    TextButton(onClick = onPickFromAlbum) {
                        Text(text = stringResource(R.string.imports_pick_from_gallery_use_album))
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text(text = stringResource(R.string.imports_pick_from_gallery_cancel))
                }
            }
        },
    )
}

/** 组头：时间 + 张数；点一下整组选中/取消。 */
@Composable
private fun GroupRow(
    group: ScreenshotGroup,
    checked: Boolean,
    onClick: () -> Unit,
) {
    val spacing = LocalSpacing.current
    val sizes = LocalCocWarSizes.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = sizes.minTouchTarget)
            .clickable(onClick = onClick)
            .padding(top = spacing.x2),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = checked, onCheckedChange = null)
        Column(modifier = Modifier.padding(start = spacing.x2)) {
            Text(
                text = com.cocwar.next.feature.gallery.formatCapturedAt(group.capturedAtMillis),
                style = MaterialTheme.typography.titleSmall,
            )
            Text(
                text = stringResource(
                    R.string.imports_pick_from_gallery_group,
                    stringResource(R.string.imports_pick_from_gallery_scroll_batch),
                    group.entries.size,
                ),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** 组内单帧：序号 + 大小；单张组不显示序号。 */
@Composable
private fun FrameRow(
    entry: ScreenshotEntry,
    checked: Boolean,
    showIndex: Boolean,
    index: Int,
    onClick: () -> Unit,
) {
    val spacing = LocalSpacing.current
    val sizes = LocalCocWarSizes.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = sizes.minTouchTarget)
            .clickable(onClick = onClick)
            .padding(vertical = spacing.x1),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = checked, onCheckedChange = null)
        Column(modifier = Modifier.padding(start = spacing.x2)) {
            Text(
                text = if (showIndex) {
                    stringResource(
                        R.string.imports_pick_from_gallery_frame,
                        index,
                        com.cocwar.next.feature.gallery.formatSize(entry.sizeBytes),
                    )
                } else {
                    com.cocwar.next.feature.gallery.formatCapturedAt(entry.capturedAtMillis)
                },
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                text = if (showIndex) {
                    com.cocwar.next.feature.gallery.formatCapturedAt(entry.capturedAtMillis)
                } else {
                    com.cocwar.next.feature.gallery.formatSize(entry.sizeBytes)
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * 选图的去向：云端识别（默认）还是分享给外部 AI。
 *
 * 两条路径共用同一个分组选择器，只是标题/确认文案和后续动作不同。
 */
internal enum class ScreenshotPickerPurpose { CLOUD_OCR, SHARE_TO_AI }

private const val DEFAULT_MAX_HEIGHT_RATIO = 5
