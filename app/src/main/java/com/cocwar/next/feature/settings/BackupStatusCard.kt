package com.cocwar.next.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.cocwar.next.R
import com.cocwar.next.core.ui.components.PrimaryButton
import com.cocwar.next.core.ui.components.SectionCard
import com.cocwar.next.core.ui.theme.LocalCocWarColors
import com.cocwar.next.core.ui.theme.LocalSpacing

/** 距上次备份的天数分级（UI-DESIGN-SPEC v2.4 §7.8）。 */
private const val MILLIS_PER_DAY = 24L * 60 * 60 * 1000
private const val STALE_DAYS = 14

/**
 * 备份状态卡（v2.4 新增，置顶在设置页）：最后一次备份 + 一句判断 + 主按钮。
 *
 * 备份是唯一后路（PRD FR-8.1），所以它必须是设置页的第一张卡，
 * 且从这张卡到「导出备份」不超过 2 跳（这里直接给主按钮）。
 */
@Composable
internal fun BackupStatusCard(
    lastExportAt: Long?,
    onBackup: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = LocalSpacing.current
    val colors = LocalCocWarColors.current
    val status = remember(lastExportAt) { backupStatusRes(lastExportAt) }
    SectionCard(modifier = modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(spacing.x2)) {
            Text(
                text = stringResource(R.string.settings_backup_card_title),
                style = MaterialTheme.typography.titleMedium,
                color = colors.textPrimary,
            )
            Text(
                text = stringResource(status.first, *status.second),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                PrimaryButton(
                    text = stringResource(R.string.settings_backup_action),
                    onClick = onBackup,
                )
            }
        }
    }
}

/** 文案与参数分离：重组时不再反复读系统时钟（remember 只依赖 lastExportAt）。 */
private fun backupStatusRes(lastExportAt: Long?): Pair<Int, Array<Any>> {
    if (lastExportAt == null) return R.string.settings_backup_never to emptyArray()
    val now = System.currentTimeMillis()
    val days = ((now - lastExportAt).coerceAtLeast(0L) / MILLIS_PER_DAY).toInt()
    return when {
        days <= 0 -> R.string.settings_backup_today to emptyArray()
        days >= STALE_DAYS -> R.string.settings_backup_stale to arrayOf<Any>(days)
        else -> R.string.settings_backup_days to arrayOf<Any>(days)
    }
}
