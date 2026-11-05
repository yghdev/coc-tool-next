package com.cocwar.next.feature.backup

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.cocwar.next.R
import com.cocwar.next.core.ui.theme.LocalCocWarShapes
import com.cocwar.next.core.ui.theme.LocalCocWarSizes
import com.cocwar.next.core.ui.theme.LocalSpacing
import com.cocwar.next.domain.backup.BackupImportPreview

/**
 * 导入预览（PRD FR-8.2 第一段）：只读本地数据，未确认前不写库。
 *
 * 必须展示：新增 N 场 / 相同 M 场（跳过）/ 冲突 K 场（需选择）/ 花名册新增 X 人，
 * 以及读取提示、格式版本提示与逐条冲突开关。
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
            contentPadding = PaddingValues(horizontal = spacing.x4, vertical = spacing.x3),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item { PreviewCountsCard(page.summary) }
            page.formatVersionWarning?.let { detail ->
                item { FormatVersionWarning(detail = detail) }
            }
            if (warnings.isNotEmpty()) {
                item { PreviewWarningsCard(warnings = warnings) }
            }
            if (page.summary.conflicts.isNotEmpty()) {
                item {
                    Text(
                        text = stringResource(R.string.backup_preview_conflicts_title),
                        style = MaterialTheme.typography.titleSmall,
                    )
                }
                items(items = page.summary.conflicts, key = { it.externalKey }) { conflict ->
                    BackupConflictCard(
                        conflict = conflict,
                        adoptBackup = conflict.externalKey in page.adoptedKeys,
                        onToggleAdopt = { adopt -> onToggleAdopt(conflict.externalKey) },
                    )
                }
            }
            page.failure?.let { failure ->
                item {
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

@Composable
private fun PreviewCountsCard(summary: BackupImportPreview) {
    val spacing = LocalSpacing.current
    val shapes = LocalCocWarShapes.current
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
        shape = shapes.card,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = spacing.x4, vertical = spacing.x3),
            verticalArrangement = Arrangement.spacedBy(spacing.x1),
        ) {
            Text(
                text = stringResource(R.string.backup_preview_title),
                style = MaterialTheme.typography.titleSmall,
            )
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

@Composable
private fun FormatVersionWarning(detail: String) {
    val spacing = LocalSpacing.current
    val shapes = LocalCocWarShapes.current
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
        shape = shapes.card,
    ) {
        Column(modifier = Modifier.padding(horizontal = spacing.x4, vertical = 10.dp)) {
            Text(
                text = stringResource(R.string.backup_format_version_warning),
                style = MaterialTheme.typography.bodyMedium,
            )
            if (detail.isNotBlank()) {
                Text(
                    text = detail,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(top = spacing.x1),
                )
            }
        }
    }
}

@Composable
private fun PreviewWarningsCard(warnings: List<String>) {
    val spacing = LocalSpacing.current
    val shapes = LocalCocWarShapes.current
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        shape = shapes.card,
    ) {
        Column(modifier = Modifier.padding(horizontal = spacing.x4, vertical = 10.dp)) {
            Text(
                text = stringResource(R.string.backup_preview_warnings_title),
                style = MaterialTheme.typography.titleSmall,
            )
            warnings.forEach { warning ->
                Text(
                    text = "· $warning",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(top = spacing.x1),
                )
            }
        }
    }
}

@Composable
private fun PreviewActionBar(
    onCancel: () -> Unit,
    onConfirmImport: () -> Unit,
) {
    val spacing = LocalSpacing.current
    val sizes = LocalCocWarSizes.current
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 6.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = spacing.x4, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(spacing.x2),
        ) {
            OutlinedButton(
                onClick = onCancel,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = sizes.minTouchTarget),
            ) {
                Text(text = stringResource(R.string.backup_cancel))
            }
            Button(
                onClick = onConfirmImport,
                modifier = Modifier
                    .weight(2f)
                    .heightIn(min = sizes.minTouchTarget),
            ) {
                Text(text = stringResource(R.string.backup_confirm_import))
            }
        }
    }
}
