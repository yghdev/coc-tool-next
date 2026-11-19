package com.cocwar.next.feature.backup

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import com.cocwar.next.R
import com.cocwar.next.core.ui.components.PrimaryButton
import com.cocwar.next.core.ui.components.PrimaryButtonTone
import com.cocwar.next.core.ui.components.SectionCard
import com.cocwar.next.core.ui.components.SectionDivider
import com.cocwar.next.core.ui.theme.LocalCocWarColors
import com.cocwar.next.core.ui.theme.LocalSpacing
import com.cocwar.next.core.ui.theme.pageHorizontalPadding
import com.cocwar.next.domain.backup.BackupImportResult

/**
 * 导入完成页（PRD FR-8.2 写入统计 + FR-8.3 自动备份文件名）。
 *
 * 结果是一张白卡：卡内逐条写「写了几场、跳过几场」，最后一行说明自动备份落在哪；
 * 主操作「完成」在内容流末尾全宽，不与统计混在一起。
 */
@Composable
internal fun BackupResultPane(
    result: BackupImportResult,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalCocWarColors.current
    val spacing = LocalSpacing.current
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(
                horizontal = pageHorizontalPadding(LocalConfiguration.current.screenWidthDp),
                vertical = spacing.x4,
            ),
        verticalArrangement = Arrangement.spacedBy(spacing.x3),
    ) {
        SectionCard(title = stringResource(R.string.backup_result_title)) {
            ResultLine(stringResource(R.string.backup_result_new, result.insertedEvents))
            SectionDivider()
            ResultLine(stringResource(R.string.backup_result_skipped, result.skippedSameEvents))
            SectionDivider()
            ResultLine(stringResource(R.string.backup_result_adopted, result.adoptedConflictEvents))
            SectionDivider()
            ResultLine(stringResource(R.string.backup_result_kept, result.keptLocalConflictEvents))
            SectionDivider()
            ResultLine(stringResource(R.string.backup_result_members, result.createdMembers))
            SectionDivider()
            ResultLine(stringResource(R.string.backup_result_roster, result.createdRosterEntries))
            val autoBackup = result.autoBackupFileName
            Text(
                text = if (autoBackup == null) {
                    stringResource(R.string.backup_result_no_auto_backup)
                } else {
                    stringResource(R.string.backup_result_auto_backup, autoBackup)
                },
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
                modifier = Modifier.padding(top = spacing.x3),
            )
        }
        PrimaryButton(
            text = stringResource(R.string.backup_result_done),
            onClick = onDone,
            fillMaxWidth = true,
            tone = PrimaryButtonTone.Tonal,
        )
    }
}

/** 结果行：单行、56dp 命中高度内的正文（分隔线由调用方画）。 */
@Composable
private fun ResultLine(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        modifier = Modifier.padding(vertical = LocalSpacing.current.x2),
    )
}

/** 读取/校验失败的整页失败态：本地数据未改变，只能返回。 */
@Composable
internal fun BackupFailurePane(
    failure: BackupFailure,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = LocalSpacing.current
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(
                horizontal = pageHorizontalPadding(LocalConfiguration.current.screenWidthDp),
                vertical = spacing.x4,
            ),
        verticalArrangement = Arrangement.spacedBy(spacing.x3),
    ) {
        BackupFailureCard(
            title = stringResource(R.string.backup_read_failure_title),
            body = backupFailureReasonText(failure.reason),
            detail = failure.message,
        )
        PrimaryButton(
            text = stringResource(R.string.backup_failure_back),
            onClick = onBack,
            fillMaxWidth = true,
            tone = PrimaryButtonTone.Tonal,
        )
    }
}
