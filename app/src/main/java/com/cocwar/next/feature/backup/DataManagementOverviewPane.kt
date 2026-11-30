package com.cocwar.next.feature.backup

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import com.cocwar.next.core.ui.components.LoadingState
import com.cocwar.next.core.ui.components.PrimaryButton
import com.cocwar.next.core.ui.components.PrimaryButtonTone
import com.cocwar.next.core.ui.components.SecondaryButton
import com.cocwar.next.core.ui.components.SectionCard
import com.cocwar.next.core.ui.components.SectionDivider
import com.cocwar.next.core.ui.theme.CocWarNumericStyles
import com.cocwar.next.core.ui.format.DateTimeFormat
import com.cocwar.next.core.ui.theme.LocalCocWarColors
import com.cocwar.next.core.ui.theme.LocalSpacing
import com.cocwar.next.core.ui.theme.pageHorizontalPadding
import com.cocwar.next.domain.storage.StorageInfo

/**
 * 数据管理概览（PRD 7.8 备份范围说明 + FR-8.1 最近导出 + FR-8.4 全量 CSV + FR-8.6 提醒 + FR-8.7 占用）。
 *
 * v2.0 结构：四到五张白卡分组（备份内容 / 本机数据 / 导出与导入 / 本机占用 / 导出给 Excel），
 * 卡内只用「行 + `SectionDivider`」，不再卡内套卡；导出 / 导入是同级动作，
 * 同一 Row 左右排列，均使用浅色系（主操作 tonal、次操作中性 tonal）。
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
        state.reminder?.let { reminder ->
            BackupReminderBanner(reminder = reminder)
        }
        BackupScopeCard()
        LocalDataCard(state)
        TransferCard(onExport = onExport, onImport = onImport)
        state.storageInfo?.let { storage -> StorageCard(storage = storage) }
        CsvExportCard(state = state, onExportCsv = onExportCsv)
    }
}

/** 备份范围：包含什么、不包含什么（PRD 7.8）。 */
@Composable
private fun BackupScopeCard() {
    val colors = LocalCocWarColors.current
    val spacing = LocalSpacing.current
    SectionCard(title = stringResource(R.string.backup_info_title)) {
        Text(
            text = stringResource(R.string.backup_info_included),
            style = MaterialTheme.typography.bodyMedium,
        )
        Text(
            text = stringResource(R.string.backup_info_excluded),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textSecondary,
            modifier = Modifier.padding(top = spacing.x1),
        )
    }
}

/** 本机数据与最近导出：标题直接给出场次，卡片里只放新鲜度信息。 */
@Composable
private fun LocalDataCard(state: DataManagementUiState) {
    val colors = LocalCocWarColors.current
    val spacing = LocalSpacing.current
    SectionCard(title = stringResource(R.string.backup_local_events, state.localEventCount)) {
        val exportedAt = state.lastExport.lastExportAt
        if (exportedAt == null) {
            Text(
                text = stringResource(R.string.backup_last_export_none),
                style = MaterialTheme.typography.bodyMedium,
            )
        } else {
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
                    modifier = Modifier.padding(top = spacing.x1),
                )
            }
        }
        Text(
            text = stringResource(R.string.backup_overview_hint),
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary,
            modifier = Modifier.padding(top = spacing.x2),
        )
    }
}

/** 导出与导入：唯一的主操作 + 一个次要入口。 */
@Composable
private fun TransferCard(
    onExport: () -> Unit,
    onImport: () -> Unit,
) {
    val spacing = LocalSpacing.current
    SectionCard(title = stringResource(R.string.backup_section_transfer)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(spacing.x3),
        ) {
            SecondaryButton(
                text = stringResource(R.string.backup_import_button),
                onClick = onImport,
                fillMaxWidth = true,
                modifier = Modifier.weight(1f),
            )
            PrimaryButton(
                text = stringResource(R.string.backup_export_button),
                onClick = onExport,
                fillMaxWidth = true,
                modifier = Modifier.weight(1f),
                tone = PrimaryButtonTone.Tonal,
            )
        }
    }
}

/** 本机占用（FR-8.7）：四行「名称 + 等宽数字」，行间 1px 分隔线。 */
@Composable
private fun StorageCard(storage: StorageInfo) {
    val colors = LocalCocWarColors.current
    val spacing = LocalSpacing.current
    SectionCard(title = stringResource(R.string.backup_storage_section)) {
        StorageUsageRow(
            label = stringResource(R.string.backup_storage_database),
            bytes = storage.databaseBytes,
        )
        SectionDivider()
        StorageUsageRow(
            label = stringResource(R.string.backup_storage_backup),
            bytes = storage.backupBytes,
        )
        SectionDivider()
        StorageUsageRow(
            label = stringResource(R.string.backup_storage_screenshot),
            bytes = storage.screenshotBytes,
        )
        SectionDivider()
        // PRD FR-7.7：溯源图与截图分目录，单独占一行，用户才知道识别在花多少空间。
        StorageUsageRow(
            label = stringResource(R.string.backup_storage_trace),
            bytes = storage.traceBytes,
        )
        Text(
            text = stringResource(R.string.backup_storage_excluded_note),
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary,
            modifier = Modifier.padding(top = spacing.x2),
        )
    }
}

/** 全量 CSV：不是备份，只是给 Excel 看的宽表（FR-8.4）。 */
@Composable
private fun CsvExportCard(
    state: DataManagementUiState,
    onExportCsv: () -> Unit,
) {
    val colors = LocalCocWarColors.current
    val spacing = LocalSpacing.current
    SectionCard(title = stringResource(R.string.backup_csv_section)) {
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
            modifier = Modifier.padding(top = spacing.x3),
        )
        if (state.csvExportInProgress) {
            LoadingState(
                message = stringResource(R.string.backup_csv_exporting),
                compact = true,
                modifier = Modifier.padding(top = spacing.x2),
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
            style = CocWarNumericStyles.body,
            color = LocalCocWarColors.current.textSecondary,
        )
    }
}
