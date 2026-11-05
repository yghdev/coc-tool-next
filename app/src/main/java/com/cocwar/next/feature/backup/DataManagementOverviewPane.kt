package com.cocwar.next.feature.backup

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import com.cocwar.next.R
import com.cocwar.next.core.ui.components.LoadingState
import com.cocwar.next.core.ui.components.PrimaryButton
import com.cocwar.next.core.ui.components.SecondaryButton
import com.cocwar.next.core.ui.components.SectionHeader
import com.cocwar.next.core.ui.format.DateTimeFormat
import com.cocwar.next.core.ui.theme.LocalCocWarColors
import com.cocwar.next.core.ui.theme.LocalCocWarShapes
import com.cocwar.next.core.ui.theme.LocalSpacing
import com.cocwar.next.core.ui.theme.pageHorizontalPadding

/**
 * 数据管理概览（PRD 7.8 备份范围说明 + FR-8.1 最近导出 + FR-8.4 全量 CSV + FR-8.6 提醒）。
 *
 * 明确写出「不含截图与界面偏好」；CSV 区反复强调「CSV 不是备份、ZIP 才是唯一后路」。
 */
@Composable
internal fun DataManagementOverviewPane(
    state: DataManagementUiState,
    onExport: () -> Unit,
    onImport: () -> Unit,
    onExportCsv: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalCocWarColors.current
    val shapes = LocalCocWarShapes.current
    val spacing = LocalSpacing.current
    val horizontalPadding = pageHorizontalPadding(LocalConfiguration.current.screenWidthDp)

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = horizontalPadding, vertical = spacing.x4),
        verticalArrangement = Arrangement.spacedBy(spacing.x3),
    ) {
        state.reminder?.let { reminder ->
            BackupReminderBanner(reminder = reminder)
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = colors.surfaceSecondary,
            contentColor = MaterialTheme.colorScheme.onSurface,
            shape = shapes.card,
        ) {
            Column(modifier = Modifier.padding(spacing.x4)) {
                Text(
                    text = stringResource(R.string.backup_info_title),
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    text = stringResource(R.string.backup_info_included),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(top = spacing.x1),
                )
                Text(
                    text = stringResource(R.string.backup_info_excluded),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary,
                    modifier = Modifier.padding(top = spacing.x1),
                )
            }
        }

        state.storageInfo?.let { storage ->
            HorizontalDivider()
            SectionHeader(title = stringResource(R.string.backup_storage_section))
            StorageUsageRow(
                label = stringResource(R.string.backup_storage_database),
                bytes = storage.databaseBytes,
            )
            StorageUsageRow(
                label = stringResource(R.string.backup_storage_backup),
                bytes = storage.backupBytes,
            )
            StorageUsageRow(
                label = stringResource(R.string.backup_storage_screenshot),
                bytes = storage.screenshotBytes,
            )
            Text(
                text = stringResource(R.string.backup_storage_excluded_note),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
            )
        }

        Text(
            text = stringResource(R.string.backup_local_events, state.localEventCount),
            style = MaterialTheme.typography.bodyMedium,
        )
        LastExportBlock(state)
        Text(
            text = stringResource(R.string.backup_overview_hint),
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary,
        )

        PrimaryButton(
            text = stringResource(R.string.backup_export_button),
            onClick = onExport,
            fillMaxWidth = true,
        )
        SecondaryButton(
            text = stringResource(R.string.backup_import_button),
            onClick = onImport,
            fillMaxWidth = true,
        )

        HorizontalDivider()
        SectionHeader(title = stringResource(R.string.backup_csv_section))
        Text(
            text = stringResource(R.string.backup_csv_hint),
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary,
        )
        SecondaryButton(
            text = stringResource(R.string.backup_csv_export_button),
            onClick = onExportCsv,
            enabled = !state.csvExportInProgress,
            fillMaxWidth = true,
        )
        if (state.csvExportInProgress) {
            LoadingState(
                message = stringResource(R.string.backup_csv_exporting),
                compact = true,
            )
        }
    }
}

/** 本机占用的一行：名称 + 大小；数值用等宽数字 Token（FR-8.7）。 */
@Composable
private fun StorageUsageRow(label: String, bytes: Long) {
    val spacing = LocalSpacing.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = spacing.x1),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(text = label, style = MaterialTheme.typography.bodyMedium)
        Text(
            text = StorageInfoFormat.formatBytes(bytes),
            style = MaterialTheme.typography.bodyMedium,
            color = LocalCocWarColors.current.textSecondary,
        )
    }
}

@Composable
private fun LastExportBlock(state: DataManagementUiState) {
    val colors = LocalCocWarColors.current
    val spacing = LocalSpacing.current
    val exportedAt = state.lastExport.lastExportAt
    if (exportedAt == null) {
        Text(
            text = stringResource(R.string.backup_last_export_none),
            style = MaterialTheme.typography.bodyMedium,
        )
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(spacing.x1)) {
        Text(
            text = stringResource(
                R.string.backup_last_export_at,
                DateTimeFormat.formatDateTime(exportedAt),
            ),
            style = MaterialTheme.typography.bodyMedium,
        )
        state.lastExport.lastExportHash?.takeIf { it.isNotBlank() }?.let { hash ->
            Text(
                text = stringResource(R.string.backup_last_export_hash, hash),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
            )
        }
    }
}
