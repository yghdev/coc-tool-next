package com.cocwar.next.feature.imports

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.cocwar.next.R
import com.cocwar.next.core.ui.components.ScreenshotThumbnail
import com.cocwar.next.core.ui.components.SecondaryButton
import com.cocwar.next.core.ui.components.SectionCard
import com.cocwar.next.core.ui.components.SectionDivider
import com.cocwar.next.core.ui.theme.LocalCocWarColors
import com.cocwar.next.core.ui.theme.LocalCocWarShapes
import com.cocwar.next.core.ui.theme.LocalSpacing
import com.cocwar.next.domain.model.WarType
import com.cocwar.next.feature.gallery.formatCapturedAt

/**
 * 材料卡（UI-DESIGN-SPEC 7.7.3）：导入页唯一的「材料」区域。
 *
 * 卡头固定是「本场类型 + 两个 chip」，卡身随模式换形态：
 * - CSV：粘贴 / 选择文件 + 等宽文本框；
 * - 截图：按批次整批展示（缩略图行 + 批次说明 + 更换），点卡即换材料。
 *
 * 两种形态都不做多层嵌套：卡片只有这一层，内部分隔用分割线。
 */
@Composable
internal fun ImportMaterialCard(
    mode: ImportMode,
    state: ImportUiState.Editing,
    batch: ScreenshotBatchUi?,
    isLatestBatch: Boolean,
    onTypeSelected: (WarType) -> Unit,
    onCsvTextChange: (String) -> Unit,
    onPasteClipboard: () -> Unit,
    onChooseFile: () -> Unit,
    onChangeBatch: () -> Unit,
    onPickScreenshot: () -> Unit,
    modifier: Modifier = Modifier,
    /** 图库里的批次都已导入时的空态（阶段3B）；null = 没有截图或还有可用批次。 */
    materialEmpty: ScreenshotMaterialEmpty? = null,
) {
    val spacing = LocalSpacing.current
    SectionCard(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.imports_material_type),
                style = MaterialTheme.typography.bodySmall,
                color = LocalCocWarColors.current.textSecondary,
            )
            Spacer(modifier = Modifier.weight(1f))
            ImportTypeSelector(selected = state.type, onTypeSelected = onTypeSelected)
        }
        SectionDivider(modifier = Modifier.padding(top = spacing.x3))
        if (mode == ImportMode.CSV) {
            CsvMaterialBody(
                state = state,
                onCsvTextChange = onCsvTextChange,
                onPasteClipboard = onPasteClipboard,
                onChooseFile = onChooseFile,
                modifier = Modifier.padding(top = spacing.x3),
            )
        } else {
            ScreenshotMaterialBody(
                batch = batch,
                isLatestBatch = isLatestBatch,
                materialEmpty = materialEmpty,
                onChangeBatch = onChangeBatch,
                onPickScreenshot = onPickScreenshot,
                modifier = Modifier.padding(top = spacing.x3),
            )
        }
    }
}

/** CSV 材料：文本框与两个次要入口（粘贴 / 选择文件）。 */
@Composable
private fun CsvMaterialBody(
    state: ImportUiState.Editing,
    onCsvTextChange: (String) -> Unit,
    onPasteClipboard: () -> Unit,
    onChooseFile: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = LocalSpacing.current
    Column(modifier = modifier) {
        OutlinedTextField(
            value = state.csvText,
            onValueChange = onCsvTextChange,
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text(text = stringResource(R.string.imports_input_hint)) },
            textStyle = MaterialTheme.typography.bodyMedium.copy(
                fontFamily = FontFamily.Monospace,
            ),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None),
            minLines = MIN_INPUT_LINES,
            maxLines = MAX_INPUT_LINES,
        )
        Row(
            modifier = Modifier.padding(top = spacing.x2),
            horizontalArrangement = Arrangement.spacedBy(spacing.x2),
        ) {
            SecondaryButton(
                text = stringResource(R.string.imports_paste_clipboard),
                onClick = onPasteClipboard,
                modifier = Modifier.weight(1f),
            )
            SecondaryButton(
                text = stringResource(R.string.imports_choose_file),
                onClick = onChooseFile,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/** 截图材料：有批次显示缩略图行 + 批次说明；没有材料显示空态与选图入口。 */
@Composable
private fun ScreenshotMaterialBody(
    batch: ScreenshotBatchUi?,
    isLatestBatch: Boolean,
    materialEmpty: ScreenshotMaterialEmpty?,
    onChangeBatch: () -> Unit,
    onPickScreenshot: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = LocalSpacing.current
    val colors = LocalCocWarColors.current
    if (batch == null) {
        Column(modifier = modifier.fillMaxWidth()) {
            Text(
                text = if (materialEmpty == null) {
                    stringResource(R.string.imports_batch_empty_title)
                } else {
                    stringResource(R.string.imports_batch_all_imported_title)
                },
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = if (materialEmpty == null) {
                    stringResource(R.string.imports_batch_empty_hint)
                } else {
                    stringResource(
                        R.string.imports_batch_all_imported_hint,
                        materialEmpty.latestImportedOrdinal,
                    )
                },
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
                modifier = Modifier.padding(top = spacing.x1),
            )
            SecondaryButton(
                text = stringResource(R.string.imports_batch_pick),
                onClick = onPickScreenshot,
                modifier = Modifier.padding(top = spacing.x3),
                fillMaxWidth = true,
            )
        }
        return
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onChangeBatch)
            .padding(vertical = spacing.x1),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(spacing.x1)) {
            batch.previewFrames.forEach { frame ->
                ScreenshotThumbnail(
                    path = frame.path,
                    modifier = Modifier.size(THUMBNAIL_WIDTH, THUMBNAIL_HEIGHT),
                )
            }
            if (batch.hiddenCount > 0) {
                Box(
                    modifier = Modifier
                        .size(THUMBNAIL_WIDTH, THUMBNAIL_HEIGHT)
                        .clip(LocalCocWarShapes.current.inset)
                        .background(colors.surfaceSecondary),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(R.string.imports_batch_more, batch.hiddenCount),
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.textSecondary,
                    )
                }
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = spacing.x2),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isLatestBatch) {
                        stringResource(R.string.imports_batch_title_latest, batch.count)
                    } else {
                        stringResource(R.string.imports_batch_title, batch.count)
                    },
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = stringResource(
                        R.string.imports_batch_meta,
                        formatCapturedAt(batch.capturedAtMillis),
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textTertiary,
                    modifier = Modifier.padding(top = THUMBNAIL_META_GAP),
                )
            }
            Text(
                text = stringResource(R.string.imports_batch_change),
                style = MaterialTheme.typography.labelLarge,
                color = colors.textPrimary,
            )
        }
    }
}

/** 缩略图宽（竖长截图，3:4 比正方形更容易认出是哪一场）。 */
private val THUMBNAIL_WIDTH = 44.dp

private val THUMBNAIL_HEIGHT = 58.dp

/** 批次标题与时间行之间的细间距；Token 里没有 2dp 档位。 */
private val THUMBNAIL_META_GAP = 2.dp

/** CSV 文本框默认可见行数（多行粘贴，无需先滚动）。 */
private const val MIN_INPUT_LINES = 6

/** CSV 文本框最大行数（超过内部滚动，不抢占整页）。 */
private const val MAX_INPUT_LINES = 14
