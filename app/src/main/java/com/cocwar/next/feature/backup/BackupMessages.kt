package com.cocwar.next.feature.backup

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.cocwar.next.R
import com.cocwar.next.core.ui.components.LoadingState
import com.cocwar.next.core.ui.components.SectionCard
import com.cocwar.next.core.ui.format.DateTimeFormat
import com.cocwar.next.core.ui.theme.LocalCocWarColors
import com.cocwar.next.core.ui.theme.LocalSpacing
import com.cocwar.next.domain.backup.BackupEventSummary
import com.cocwar.next.domain.backup.BackupFailureReason
import com.cocwar.next.domain.model.WarType

/** 读取/校验失败原因 → 中文文案（PRD 7.1 的防御式读取规则）。 */
@Composable
internal fun backupFailureReasonText(reason: BackupFailureReason?): String = when (reason) {
    BackupFailureReason.NOT_ZIP -> stringResource(R.string.backup_failure_not_zip)
    BackupFailureReason.ZIP_TOO_LARGE -> stringResource(R.string.backup_failure_zip_too_large)
    BackupFailureReason.MISSING_EVENTS_CSV -> stringResource(R.string.backup_failure_missing_events)
    BackupFailureReason.DUPLICATE_ENTRY -> stringResource(R.string.backup_failure_duplicate_entry)
    BackupFailureReason.INVALID_CSV -> stringResource(R.string.backup_failure_invalid_csv)
    BackupFailureReason.EMPTY_EVENTS_CSV -> stringResource(R.string.backup_failure_empty_events)
    BackupFailureReason.IO_ERROR, null -> stringResource(R.string.backup_failure_io)
}

/** 事件类型文案（附录 A：部落战 / 联赛）。 */
@Composable
internal fun backupTypeText(type: WarType): String = when (type) {
    WarType.WAR -> stringResource(R.string.backup_type_war)
    WarType.LEAGUE -> stringResource(R.string.backup_type_league)
}

/** 冲突卡片的一侧摘要：「部落战 · 2026-11-04 · 87 星 · 40 人」。 */
@Composable
internal fun backupEventSummaryText(summary: BackupEventSummary): String = stringResource(
    R.string.backup_conflict_summary,
    backupTypeText(summary.type),
    DateTimeFormat.formatDate(summary.createdAt),
    summary.clanTotalStars,
    summary.memberCount,
)

/** 导出结果 Snackbar 文案。 */
@Composable
internal fun backupUserMessageText(message: BackupUserMessage): String = when (message) {
    is BackupUserMessage.Exported -> stringResource(R.string.backup_exported_message, message.eventCount)
    BackupUserMessage.ExportFailed -> stringResource(R.string.backup_export_failed)
    is BackupUserMessage.CsvExported -> if (message.rowCount == 0) {
        stringResource(R.string.backup_csv_exported_empty)
    } else {
        stringResource(R.string.backup_csv_exported_message, message.rowCount)
    }
    BackupUserMessage.CsvExportFailed -> stringResource(R.string.backup_csv_export_failed)
}

/** 进度页（导出中 / 读取中 / 导入中）：只显示真实进度，不做假数据。 */
@Composable
internal fun BackupLoadingPane(text: String, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        LoadingState(message = text)
    }
}

/**
 * 失败卡片：白卡 + 错误色头部（UI-DESIGN-SPEC v2.0 §4.4 / §9「Error」）。
 *
 * 写入失败时必须明确「本地数据未改变」（PRD FR-8.2 / 8.3：失败整体回滚）；
 * 卡片本体仍是页面级白卡，只有头部条用 `errorContainer`，不做整卡红底。
 */
@Composable
internal fun BackupFailureCard(
    title: String,
    body: String,
    detail: String?,
    modifier: Modifier = Modifier,
) {
    val colors = LocalCocWarColors.current
    val spacing = LocalSpacing.current
    SectionCard(
        modifier = modifier,
        contentPadding = PaddingValues(),
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = colors.errorContainer,
            contentColor = colors.onErrorContainer,
        ) {
            Column(
                modifier = Modifier.padding(horizontal = spacing.x4, vertical = spacing.x3),
                verticalArrangement = Arrangement.spacedBy(spacing.x1),
            ) {
                Text(text = title, style = MaterialTheme.typography.titleSmall)
                Text(text = body, style = MaterialTheme.typography.bodySmall)
            }
        }
        detail?.takeIf { it.isNotBlank() }?.let {
            Text(
                text = stringResource(R.string.backup_failure_detail, it),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
                modifier = Modifier.padding(horizontal = spacing.x4, vertical = spacing.x3),
            )
        }
    }
}
