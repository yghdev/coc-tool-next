package com.cocwar.next.feature.backup

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.cocwar.next.R
import com.cocwar.next.core.ui.components.SectionCard
import com.cocwar.next.core.ui.components.StatusChip
import com.cocwar.next.core.ui.components.StatusTone
import com.cocwar.next.core.ui.theme.LocalCocWarColors
import com.cocwar.next.core.ui.theme.LocalSpacing
import com.cocwar.next.domain.export.BackupReminder

/**
 * 概览顶部的备份提醒（PRD FR-8.6）。
 *
 * 只在两种情况下出现：有数据但从未备份；或距上次备份 > 14 天且内容指纹变化。
 * 文案必须说清「CSV 是给 Excel 的导出，不是备份；ZIP 才是唯一后路」。
 *
 * v2.0：提醒是一张白卡，警告语气由 [StatusChip] 的 `warningContainer` 承担，
 * 不再整卡黄底——同一页里可能同时有 CSV 导出与提醒两块内容，整卡染色会互相抢。
 */
@Composable
internal fun BackupReminderBanner(
    reminder: BackupReminder,
    modifier: Modifier = Modifier,
) {
    val colors = LocalCocWarColors.current
    val spacing = LocalSpacing.current
    SectionCard(modifier = modifier, contentPadding = PaddingValues()) {
        Row(
            modifier = Modifier.padding(horizontal = spacing.x4, vertical = spacing.x3),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing.x2),
        ) {
            StatusChip(
                label = stringResource(R.string.backup_chip_reminder),
                tone = StatusTone.Warning,
            )
            Text(
                text = reminderTitle(reminder),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        Column(modifier = Modifier.padding(horizontal = spacing.x4, vertical = spacing.x3)) {
            Text(
                text = reminderBody(reminder),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
                modifier = Modifier.fillMaxWidth(),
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
