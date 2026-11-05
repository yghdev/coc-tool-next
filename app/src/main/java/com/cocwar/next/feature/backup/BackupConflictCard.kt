package com.cocwar.next.feature.backup

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.cocwar.next.R
import com.cocwar.next.core.ui.theme.LocalCocWarShapes
import com.cocwar.next.core.ui.theme.LocalCocWarSizes
import com.cocwar.next.domain.backup.BackupEventConflict
import com.cocwar.next.domain.rule.naming.WarNameFormatter

/**
 * 单个冲突场次（PRD FR-8.2「不静默覆盖」）。
 *
 * 左右两栏分别显示本机与备份的业务摘要（类型 / 日期 / 星数 / 人数），
 * 开关默认关闭 = **保留本机**；打开才表示「采用备份」替换本机这一场。
 */
@Composable
internal fun BackupConflictCard(
    conflict: BackupEventConflict,
    adoptBackup: Boolean,
    onToggleAdopt: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val adoptLabel = stringResource(R.string.backup_conflict_adopt)
    val sizes = LocalCocWarSizes.current
    val shapes = LocalCocWarShapes.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
        shape = shapes.card,
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            Text(
                text = WarNameFormatter.displayName(conflict.eventName),
                style = MaterialTheme.typography.titleSmall,
            )
            Text(
                text = stringResource(
                    R.string.backup_conflict_local,
                    backupEventSummaryText(conflict.local),
                ),
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(top = 6.dp),
            )
            Text(
                text = stringResource(
                    R.string.backup_conflict_backup,
                    backupEventSummaryText(conflict.backup),
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 2.dp),
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = sizes.minTouchTarget)
                    .padding(top = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = adoptLabel,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f),
                )
                Switch(
                    checked = adoptBackup,
                    onCheckedChange = onToggleAdopt,
                    modifier = Modifier.semantics { contentDescription = adoptLabel },
                )
            }
        }
    }
}
