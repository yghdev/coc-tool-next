package com.cocwar.next.feature.imports

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import com.cocwar.next.R
import com.cocwar.next.core.ui.components.PrimaryButton
import com.cocwar.next.core.ui.components.SecondaryButton
import com.cocwar.next.core.ui.components.SectionCard
import com.cocwar.next.core.ui.components.SectionDivider
import com.cocwar.next.core.ui.components.StatusChip
import com.cocwar.next.core.ui.components.StatusTone
import com.cocwar.next.core.ui.theme.LocalCocWarColors
import com.cocwar.next.core.ui.theme.LocalSpacing
import com.cocwar.next.core.ui.theme.pageHorizontalPadding
import com.cocwar.next.domain.model.WarType

/**
 * 预览态（PRD FR-1.3 / 1.4 / 1.5 / 1.8 / 1.10）：
 * 类型切换、看不清提示、自动取名预告、原图对照、解析提示、逐行身份 + 保存动作。
 *
 * v2.0 结构：`SectionCard` 分组 + **卡内行 + 1px 分隔线**，不再给每一行包一张卡；
 * 语义色只出现在 [StatusChip] 上（看不清 = warning、联赛已满 = danger）。
 * 主操作固定在内容流末尾，不做悬浮条。
 *
 * 无状态：所有数据来自 [ImportPreviewData]，保存中由 [saving] 控制防重显示。
 */
@Composable
internal fun ImportPreviewPane(
    type: WarType,
    data: ImportPreviewData,
    saving: Boolean,
    /** OCR 原图（spec 7.7）；手输 / CSV 通道为空，此时不显示原图区。 */
    sourceImages: List<android.net.Uri> = emptyList(),
    onTypeSelected: (WarType) -> Unit,
    onSave: () -> Unit,
    onBackToInput: () -> Unit,
    onEditIdentity: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = LocalSpacing.current
    var viewerIndex by remember { mutableStateOf<Int?>(null) }
    Column(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(
                start = pageHorizontalPadding(LocalConfiguration.current.screenWidthDp),
                end = pageHorizontalPadding(LocalConfiguration.current.screenWidthDp),
                top = spacing.x3,
                bottom = spacing.x3,
            ),
            verticalArrangement = Arrangement.spacedBy(spacing.x3),
        ) {
            item(key = "type") {
                SectionCard(title = stringResource(R.string.imports_type_title)) {
                    ImportTypeSelector(selected = type, onTypeSelected = onTypeSelected)
                }
            }
            if (data.unclearCount > 0) {
                item(key = "unclear") {
                    ImportNoticeCard(
                        chipLabel = stringResource(R.string.imports_chip_unclear),
                        tone = StatusTone.Warning,
                        message = stringResource(R.string.imports_unclear_banner, data.unclearCount),
                    )
                }
            }
            if (data.leagueFull) {
                item(key = "league-full") {
                    ImportNoticeCard(
                        chipLabel = stringResource(R.string.imports_chip_league_full),
                        tone = StatusTone.Danger,
                        message = stringResource(R.string.imports_league_full_banner),
                    )
                }
            }
            item(key = "rows") {
                PreviewRowsCard(
                    data = data,
                    onEditIdentity = onEditIdentity,
                )
            }
            if (sourceImages.isNotEmpty()) {
                item(key = "source-images") {
                    // 原图对照（spec 7.7）：先看原图，再核对下面的表格数据。
                    SectionCard {
                        SourceImageStrip(
                            uris = sourceImages,
                            onOpen = { index -> viewerIndex = index },
                        )
                    }
                }
            }
            if (data.warnings.isNotEmpty()) {
                item(key = "warnings") { PreviewWarningsCard(warnings = data.warnings) }
            }
            val saveFailure = data.saveFailure
            if (saveFailure != null && !saving) {
                item(key = "save-failure") { ImportFailureCard(failure = saveFailure) }
            }
        }
        PreviewActionBar(
            saving = saving,
            saveEnabled = !data.leagueFull,
            onSave = onSave,
            onBackToInput = onBackToInput,
        )
    }
    val openIndex = viewerIndex
    if (openIndex != null) {
        SourceImageViewer(
            uris = sourceImages,
            initialIndex = openIndex,
            onDismiss = { viewerIndex = null },
        )
    }
}

/** 逐行预览：一张白卡里「行 + 1px 分隔线」，最后一行不画线。 */
@Composable
private fun PreviewRowsCard(
    data: ImportPreviewData,
    onEditIdentity: (Int) -> Unit,
) {
    val spacing = LocalSpacing.current
    SectionCard(
        title = stringResource(R.string.imports_rows_count, data.rows.size),
        contentPadding = PaddingValues(horizontal = spacing.x4, vertical = spacing.x2),
    ) {
        val nameHint = data.nextNameHint
        if (nameHint != null && !data.leagueFull) {
            Text(
                text = stringResource(R.string.imports_auto_name, nameHint),
                style = MaterialTheme.typography.bodySmall,
                color = LocalCocWarColors.current.textSecondary,
            )
        }
        data.rows.forEachIndexed { index, row ->
            ImportRowCard(
                row = row,
                onEditIdentity = { onEditIdentity(row.rank) },
            )
            if (index != data.rows.lastIndex) {
                SectionDivider()
            }
        }
    }
}

/** 解析提示：中性白卡 + warning 标签，正文逐条列出。 */
@Composable
private fun PreviewWarningsCard(warnings: List<String>) {
    val spacing = LocalSpacing.current
    val colors = LocalCocWarColors.current
    SectionCard(
        title = stringResource(R.string.imports_warnings_title),
        trailing = {
            StatusChip(
                label = stringResource(R.string.imports_chip_warnings),
                tone = StatusTone.Warning,
            )
        },
    ) {
        warnings.forEach { warning ->
            Text(
                text = "· $warning",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
                modifier = Modifier.padding(top = spacing.x1),
            )
        }
    }
}

/**
 * 保存动作区：内容流末尾的一整块，用 1px 上边线代替投影。
 *
 * 主操作 [PrimaryButton] 全宽、次操作在上面一行；两者仍是页面内的普通元素，
 * 不悬浮到列表中间，也不会遮挡最后一行数据。
 */
@Composable
private fun PreviewActionBar(
    saving: Boolean,
    saveEnabled: Boolean,
    onSave: () -> Unit,
    onBackToInput: () -> Unit,
) {
    val spacing = LocalSpacing.current
    Surface(color = MaterialTheme.colorScheme.surface) {
        Column(modifier = Modifier.fillMaxWidth()) {
            SectionDivider()
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        horizontal = pageHorizontalPadding(LocalConfiguration.current.screenWidthDp),
                        vertical = spacing.x3,
                    ),
                verticalArrangement = Arrangement.spacedBy(spacing.x2),
            ) {
                SecondaryButton(
                    text = stringResource(R.string.imports_back_to_input),
                    onClick = onBackToInput,
                    enabled = !saving,
                    fillMaxWidth = true,
                )
                PrimaryButton(
                    text = if (saving) {
                        stringResource(R.string.imports_saving)
                    } else {
                        stringResource(R.string.imports_save)
                    },
                    onClick = onSave,
                    enabled = saveEnabled,
                    loading = saving,
                    fillMaxWidth = true,
                )
            }
        }
    }
}
