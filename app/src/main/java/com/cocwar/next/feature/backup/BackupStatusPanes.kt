package com.cocwar.next.feature.backup

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.cocwar.next.R
import com.cocwar.next.core.ui.theme.LocalCocWarShapes
import com.cocwar.next.core.ui.theme.LocalCocWarSizes
import com.cocwar.next.core.ui.theme.LocalSpacing
import com.cocwar.next.domain.backup.BackupImportResult

/** 导入完成页（PRD FR-8.2 写入统计 + FR-8.3 自动备份文件名）。 */
@Composable
internal fun BackupResultPane(
    result: BackupImportResult,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = LocalSpacing.current
    val sizes = LocalCocWarSizes.current
    val shapes = LocalCocWarShapes.current
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = spacing.x5, vertical = spacing.x4),
        verticalArrangement = Arrangement.spacedBy(spacing.x3),
    ) {
        Text(
            text = stringResource(R.string.backup_result_title),
            style = MaterialTheme.typography.titleMedium,
        )
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
            shape = shapes.card,
        ) {
            Column(
                modifier = Modifier.padding(spacing.x4),
                verticalArrangement = Arrangement.spacedBy(spacing.x1),
            ) {
                Text(text = stringResource(R.string.backup_result_new, result.insertedEvents), style = MaterialTheme.typography.bodyMedium)
                Text(text = stringResource(R.string.backup_result_skipped, result.skippedSameEvents), style = MaterialTheme.typography.bodyMedium)
                Text(text = stringResource(R.string.backup_result_adopted, result.adoptedConflictEvents), style = MaterialTheme.typography.bodyMedium)
                Text(text = stringResource(R.string.backup_result_kept, result.keptLocalConflictEvents), style = MaterialTheme.typography.bodyMedium)
                Text(text = stringResource(R.string.backup_result_members, result.createdMembers), style = MaterialTheme.typography.bodyMedium)
                Text(text = stringResource(R.string.backup_result_roster, result.createdRosterEntries), style = MaterialTheme.typography.bodyMedium)
            }
        }
        val autoBackup = result.autoBackupFileName
        Text(
            text = if (autoBackup == null) {
                stringResource(R.string.backup_result_no_auto_backup)
            } else {
                stringResource(R.string.backup_result_auto_backup, autoBackup)
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Button(
            onClick = onDone,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = sizes.minTouchTarget),
        ) {
            Text(text = stringResource(R.string.backup_result_done))
        }
    }
}

/** 读取/校验失败的整页失败态：本地数据未改变，只能返回。 */
@Composable
internal fun BackupFailurePane(
    failure: BackupFailure,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = LocalSpacing.current
    val sizes = LocalCocWarSizes.current
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = spacing.x5, vertical = spacing.x4),
        verticalArrangement = Arrangement.spacedBy(spacing.x3),
    ) {
        BackupFailureCard(
            title = stringResource(R.string.backup_read_failure_title),
            body = backupFailureReasonText(failure.reason),
            detail = failure.message,
        )
        Button(
            onClick = onBack,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = sizes.minTouchTarget),
        ) {
            Text(text = stringResource(R.string.backup_failure_back))
        }
    }
}
