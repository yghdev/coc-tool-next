package com.cocwar.next.feature.backup

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import com.cocwar.next.R
import com.cocwar.next.core.ui.components.PrimaryButton
import com.cocwar.next.core.ui.components.PrimaryButtonTone
import com.cocwar.next.core.ui.components.SecondaryButton
import com.cocwar.next.core.ui.components.SectionCard
import com.cocwar.next.core.ui.components.SectionDivider
import com.cocwar.next.core.ui.components.StatusChip
import com.cocwar.next.core.ui.components.StatusTone
import com.cocwar.next.core.ui.theme.LocalCocWarColors
import com.cocwar.next.core.ui.theme.LocalSpacing
import com.cocwar.next.core.ui.theme.pageHorizontalPadding
import com.cocwar.next.domain.backup.BackupImportPreview

/**
 * 导入预览（PRD FR-8.2 第一段）：只读本地数据，未确认前不写库。
 *
 * 必须展示：新增 N 场 / 相同 M 场（跳过）/ 冲突 K 场（需选择）/ 花名册新增 X 人，
 * 以及读取提示、格式版本提示与逐条冲突开关。
 *
 * v2.0 结构：计数用一张白卡，冲突用「卡内行 + 1px 分隔线」，语义色只出现在
 * `StatusChip` 与开关旁的状态文字上；确认导入留在内容流末尾，不做悬浮条。
 */
@Composable
internal fun BackupImportPreviewPane(
    page: BackupPage.Preview,
    onToggleAdopt: (String) -> Unit,
    onConfirmImport: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val warnings = (page.readWarnings + page.summary.warnings).distinct()
    val spacing = LocalSpacing.current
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
            item(key = "counts") { PreviewCountsCard(summary = page.summary) }
            page.formatVersionWarning?.let { detail ->
                item(key = "format-version") { FormatVersionWarningCard(detail = detail) }
            }
            if (warnings.isNotEmpty()) {
                item(key = "warnings") { PreviewWarningsCard(warnings = warnings) }
            }
            if (page.summary.conflicts.isNotEmpty()) {
                item(key = "conflicts") {
                    ConflictsCard(
                        page = page,
                        onToggleAdopt = onToggleAdopt,
                    )
                }
            }
            page.failure?.let { failure ->
                item(key = "failure") {
                    BackupFailureCard(
                        title = stringResource(R.string.backup_import_failed_title),
                        body = stringResource(R.string.backup_import_failed_message),
                        detail = failure.message,
                    )
                }
            }
        }
        PreviewActionBar(
            onCancel = onCancel,
            onConfirmImport = onConfirmImport,
        )
    }
}

/** 写入范围计数：一张白卡五条摘要，行间不画线（都是短句子，靠间距分组）。 */
@Composable
private fun PreviewCountsCard(summary: BackupImportPreview) {
    val spacing = LocalSpacing.current
    SectionCard(title = stringResource(R.string.backup_preview_title)) {
        Column(verticalArrangement = Arrangement.spacedBy(spacing.x1)) {
            Text(
                text = stringResource(R.string.backup_preview_new, summary.newEventCount),
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                text = stringResource(R.string.backup_preview_same, summary.sameEventCount),
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                text = stringResource(R.string.backup_preview_conflicts, summary.conflicts.size),
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                text = stringResource(R.string.backup_preview_new_members, summary.newMemberCount),
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                text = stringResource(R.string.backup_preview_new_roster, summary.newRosterEntryCount),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

/** 格式版本提示：白卡 + 错误色头部，不整卡红底（与导入页失败卡同一形态）。 */
@Composable
private fun FormatVersionWarningCard(detail: String) {
    val colors = LocalCocWarColors.current
    val spacing = LocalSpacing.current
    SectionCard(contentPadding = PaddingValues()) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = colors.errorContainer,
            contentColor = colors.onErrorContainer,
        ) {
            Column(
                modifier = Modifier.padding(horizontal = spacing.x4, vertical = spacing.x3),
                verticalArrangement = Arrangement.spacedBy(spacing.x2),
            ) {
                StatusChip(
                    label = stringResource(R.string.backup_chip_version),
                    tone = StatusTone.Danger,
                )
                Text(
                    text = stringResource(R.string.backup_format_version_warning),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
        if (detail.isNotBlank()) {
            Text(
                text = detail,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
                modifier = Modifier.padding(horizontal = spacing.x4, vertical = spacing.x3),
            )
        }
    }
}

/** 读取提示：白卡 + warning 标签，正文逐条列出。 */
@Composable
private fun PreviewWarningsCard(warnings: List<String>) {
    val colors = LocalCocWarColors.current
    val spacing = LocalSpacing.current
    SectionCard(
        title = stringResource(R.string.backup_preview_warnings_title),
        trailing = {
            StatusChip(
                label = stringResource(R.string.backup_chip_warning),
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

/** 冲突场次：一张卡内「行 + 1px 分隔线」，默认全部保留本机。 */
@Composable
private fun ConflictsCard(
    page: BackupPage.Preview,
    onToggleAdopt: (String) -> Unit,
) {
    val spacing = LocalSpacing.current
    SectionCard(
        title = stringResource(R.string.backup_preview_conflicts_title),
        trailing = {
            StatusChip(
                label = stringResource(R.string.backup_chip_conflict),
                tone = StatusTone.Danger,
            )
        },
        contentPadding = PaddingValues(horizontal = spacing.x4, vertical = spacing.x2),
    ) {
        page.summary.conflicts.forEachIndexed { index, conflict ->
            BackupConflictCard(
                conflict = conflict,
                adoptBackup = conflict.externalKey in page.adoptedKeys,
                onToggleAdopt = { adopt -> onToggleAdopt(conflict.externalKey) },
            )
            if (index != page.summary.conflicts.lastIndex) {
                SectionDivider()
            }
        }
    }
}

/**
 * 确认动作区：内容流末尾的一整块，1px 上边线代替投影。
 *
 * 取消 / 确认导入左右排列：次要在左、主操作（tonal）在右，两者等宽。
 */
@Composable
private fun PreviewActionBar(
    onCancel: () -> Unit,
    onConfirmImport: () -> Unit,
) {
    val spacing = LocalSpacing.current
    Surface(color = MaterialTheme.colorScheme.surface) {
        Column(modifier = Modifier.fillMaxWidth()) {
            SectionDivider()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        horizontal = pageHorizontalPadding(LocalConfiguration.current.screenWidthDp),
                        vertical = spacing.x3,
                    ),
                horizontalArrangement = Arrangement.spacedBy(spacing.x3),
            ) {
                SecondaryButton(
                    text = stringResource(R.string.backup_cancel),
                    onClick = onCancel,
                    fillMaxWidth = true,
                    modifier = Modifier.weight(1f),
                )
                PrimaryButton(
                    text = stringResource(R.string.backup_confirm_import),
                    onClick = onConfirmImport,
                    fillMaxWidth = true,
                    modifier = Modifier.weight(1f),
                    tone = PrimaryButtonTone.Tonal,
                )
            }
        }
    }
}
