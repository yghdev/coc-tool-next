package com.cocwar.next.feature.imports

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import com.cocwar.next.R
import com.cocwar.next.core.ui.components.ReviewBottomBar
import com.cocwar.next.core.ui.components.SectionCard
import com.cocwar.next.core.ui.theme.LocalCocWarColors
import com.cocwar.next.core.ui.theme.LocalSpacing
import com.cocwar.next.core.ui.theme.pageHorizontalPadding
import com.cocwar.next.domain.model.LinkStatus
import com.cocwar.next.domain.model.WarType

/**
 * 预览态（PRD FR-1.3 / 1.4 / 1.5 / 1.8 / 1.10）。
 *
 * 顶部只保留一行摘要，不放大卡、不放筛选和搜索；列表只展示需要处理的行：
 * 新成员、待确认、看不清。已有成员默认隐藏，点击有问题的行直接编辑身份。
 */
@Composable
internal fun ImportPreviewPane(
    type: WarType,
    data: ImportPreviewData,
    saving: Boolean,
    onSave: () -> Unit,
    onBackToInput: () -> Unit,
    onEditIdentity: (Int) -> Unit,
    onTypeSelected: (WarType) -> Unit = {},
    modifier: Modifier = Modifier,
    /** 查看本次实际上传的行（PRD FR-7.7）；null = 非截图来源，不显示入口。 */
    onOpenTrace: (() -> Unit)? = null,
) {
    val spacing = LocalSpacing.current
    val horizontalPadding = pageHorizontalPadding(LocalConfiguration.current.screenWidthDp)
    val counts = remember(data.rows) { ImportReviewCounts.of(data.rows) }
    val visibleRows = remember(data.rows) { data.rows.filter { it.needsAttention() } }

    Column(modifier = modifier.fillMaxSize()) {
        if (data.leagueFull) {
            Text(
                text = stringResource(R.string.imports_league_full_banner),
                modifier = Modifier.padding(horizontal = horizontalPadding),
                style = MaterialTheme.typography.bodySmall,
                color = LocalCocWarColors.current.error,
            )
        }
        Text(
            text = stringResource(
                R.string.imports_review_summary,
                stringResource(if (type == WarType.WAR) R.string.imports_type_war else R.string.imports_type_league),
                data.rows.size,
                counts.newMembers,
                counts.pending,
                counts.totalStars,
            ),
            modifier = Modifier.padding(horizontal = horizontalPadding, vertical = spacing.x2),
            style = MaterialTheme.typography.bodyMedium,
            color = LocalCocWarColors.current.textSecondary,
        )
        ImportTypeSelector(
            selected = type,
            onTypeSelected = onTypeSelected,
            modifier = Modifier.padding(horizontal = horizontalPadding, vertical = spacing.x1),
        )
        if (onOpenTrace != null) {
            // 识别刚完成时用户最需要比对：入口就放在预览顶部，不藏进菜单。
            TextButton(
                onClick = onOpenTrace,
                modifier = Modifier.padding(horizontal = horizontalPadding),
            ) {
                Text(text = stringResource(R.string.trace_entry))
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(
                start = horizontalPadding,
                end = horizontalPadding,
                top = spacing.x1,
                bottom = spacing.x3,
            ),
            verticalArrangement = Arrangement.spacedBy(spacing.x2),
        ) {
            if (visibleRows.isEmpty()) {
                item(key = "empty") {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(vertical = spacing.x6),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = stringResource(R.string.imports_review_empty_all),
                            style = MaterialTheme.typography.bodyMedium,
                            color = LocalCocWarColors.current.textSecondary,
                        )
                    }
                }
            } else {
                item(key = "rows") {
                    PreviewRowsCard(
                        data = data,
                        rows = visibleRows,
                        onEditIdentity = onEditIdentity,
                    )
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

        ReviewBottomBar(
            backText = stringResource(R.string.imports_back_to_input),
            primaryText = if (saving) {
                stringResource(R.string.imports_saving)
            } else {
                stringResource(R.string.imports_save_count, data.rows.size)
            },
            primaryEnabled = !data.leagueFull,
            loading = saving,
            note = if (data.rows.size > visibleRows.size) {
                stringResource(R.string.imports_review_hidden_note, data.rows.size - visibleRows.size, data.rows.size)
            } else {
                stringResource(R.string.imports_review_save_note, data.rows.size)
            },
            onBack = onBackToInput,
            onPrimary = onSave,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun PreviewRowsCard(
    data: ImportPreviewData,
    rows: List<ImportRowUi>,
    onEditIdentity: (Int) -> Unit,
) {
    val spacing = LocalSpacing.current
    SectionCard(
        title = stringResource(R.string.imports_review_rows_attention, rows.size),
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
        rows.forEachIndexed { index, row ->
            ImportRowCard(
                row = row,
                onEditIdentity = { onEditIdentity(row.rank) },
            )
            if (index != rows.lastIndex) {
                androidx.compose.material3.HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant,
                )
            }
        }
    }
}

@Composable
private fun PreviewWarningsCard(warnings: List<String>) {
    val spacing = LocalSpacing.current
    val colors = LocalCocWarColors.current
    SectionCard(
        title = stringResource(R.string.imports_warnings_title),
        trailing = {
            com.cocwar.next.core.ui.components.StatusChip(
                label = stringResource(R.string.imports_chip_warnings),
                tone = com.cocwar.next.core.ui.components.StatusTone.Warning,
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

private data class ImportReviewCounts(
    val pending: Int,
    val newMembers: Int,
    val totalStars: Int,
) {
    companion object {
        fun of(rows: List<ImportRowUi>): ImportReviewCounts {
            var pending = 0
            var newMembers = 0
            var totalStars = 0
            rows.forEach { row ->
                if (row.needsReview()) pending++
                if (row.identity is RowIdentityChoice.CreateNew) newMembers++
                if (row.totalStars > 0) totalStars += row.totalStars
            }
            return ImportReviewCounts(pending, newMembers, totalStars)
        }
    }
}

private fun ImportRowUi.needsAttention(): Boolean =
    needsReview() || identity is RowIdentityChoice.CreateNew || isUnclear()

private fun ImportRowUi.needsReview(): Boolean {
    val existing = identity as? RowIdentityChoice.UseExisting ?: return false
    return existing.linkStatus == LinkStatus.PENDING || existing.returnSuspected
}

private fun ImportRowUi.isUnclear(): Boolean = totalStars < 0 || attacks.any { it.destruction < 0 }