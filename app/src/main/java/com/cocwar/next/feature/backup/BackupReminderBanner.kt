package com.cocwar.next.feature.backup

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.cocwar.next.R
import com.cocwar.next.core.ui.theme.LocalCocWarColors
import com.cocwar.next.core.ui.theme.LocalCocWarShapes
import com.cocwar.next.core.ui.theme.LocalSpacing
import com.cocwar.next.domain.export.BackupReminder

/**
 * 概览顶部的备份提醒黄条（PRD FR-8.6）。
 *
 * 只在两种情况下出现：有数据但从未备份；或距上次备份 > 14 天且内容指纹变化。
 * 文案必须说清「CSV 是给 Excel 的导出，不是备份；ZIP 才是唯一后路」。
 */
@Composable
internal fun BackupReminderBanner(
    reminder: BackupReminder,
    modifier: Modifier = Modifier,
) {
    val colors = LocalCocWarColors.current
    val spacing = LocalSpacing.current

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = LocalCocWarShapes.current.card,
        color = colors.warningContainer,
        contentColor = colors.onWarningContainer,
    ) {
        Column(
            modifier = Modifier.padding(spacing.x3),
            verticalArrangement = Arrangement.spacedBy(spacing.x1),
        ) {
            Text(
                text = reminderTitle(reminder),
                style = MaterialTheme.typography.titleSmall,
            )
            Text(
                text = reminderBody(reminder),
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
private fun reminderTitle(reminder: BackupReminder): String = when (reminder.kind) {
    BackupReminder.Kind.NEVER_EXPORTED -> stringResource(R.string.backup_reminder_never_title)
    BackupReminder.Kind.STALE_AND_CHANGED -> stringResource(
        R.string.backup_reminder_stale_title,
        reminder.daysSinceExport ?: 0L,
    )
}

@Composable
private fun reminderBody(reminder: BackupReminder): String = when (reminder.kind) {
    BackupReminder.Kind.NEVER_EXPORTED -> stringResource(R.string.backup_reminder_never_body)
    BackupReminder.Kind.STALE_AND_CHANGED -> stringResource(R.string.backup_reminder_stale_body)
}
