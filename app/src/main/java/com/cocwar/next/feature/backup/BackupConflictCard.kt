package com.cocwar.next.feature.backup

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import com.cocwar.next.R
import com.cocwar.next.core.ui.theme.LocalCocWarColors
import com.cocwar.next.core.ui.theme.LocalCocWarSizes
import com.cocwar.next.core.ui.theme.LocalSpacing
import com.cocwar.next.domain.backup.BackupEventConflict
import com.cocwar.next.domain.rule.naming.WarNameFormatter

/**
 * 单个冲突场次（PRD FR-8.2「不静默覆盖」）。
 *
 * 无卡行：场次名（主）+ 本机摘要（次）+ 备份摘要（次）+ 右侧「采用备份」开关。
 * 左右两栏摘要用两行文字而不是左右并排两列——320dp 下并排会被压成竖排断行；
 * 开关默认关闭 = **保留本机**，打开才表示用备份替换本机这一场。
 */
@Composable
internal fun BackupConflictCard(
    conflict: BackupEventConflict,
    adoptBackup: Boolean,
    onToggleAdopt: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val adoptLabel = stringResource(R.string.backup_conflict_adopt)
    val colors = LocalCocWarColors.current
    val spacing = LocalSpacing.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = LocalCocWarSizes.current.rowTwoLine)
            .padding(vertical = spacing.x2),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(spacing.x2),
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(spacing.x1),
        ) {
            Text(
                text = WarNameFormatter.displayName(conflict.eventName),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = stringResource(
                    R.string.backup_conflict_local,
                    backupEventSummaryText(conflict.local),
                ),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = stringResource(
                    R.string.backup_conflict_backup,
                    backupEventSummaryText(conflict.backup),
                ),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textTertiary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Column(
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(spacing.x1),
        ) {
            Text(
                text = adoptLabel,
                style = MaterialTheme.typography.labelSmall,
                color = if (adoptBackup) colors.accent else colors.textTertiary,
            )
            Switch(
                checked = adoptBackup,
                onCheckedChange = onToggleAdopt,
                modifier = Modifier.semantics { contentDescription = adoptLabel },
            )
        }
    }
}
