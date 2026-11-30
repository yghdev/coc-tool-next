package com.cocwar.next.feature.roster

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.cocwar.next.R
import com.cocwar.next.core.ui.theme.LocalCocWarColors
import com.cocwar.next.domain.roster.RosterBatchParseResult

/** 解析页最多直接展示的提示条数；完整差异在独立审阅页查看。 */
private const val MAX_PARSE_MESSAGES = 8

/** 批量更新输入页的解析提示：错误与警告只做摘要，不在这里堆差异列表。 */
@Composable
internal fun BatchParseMessages(parsed: RosterBatchParseResult) {
    val colors = LocalCocWarColors.current
    if (parsed.errors.isNotEmpty()) {
        Text(
            text = stringResource(R.string.roster_batch_errors, parsed.errors.size),
            style = MaterialTheme.typography.bodySmall,
            color = colors.error,
        )
        parsed.errors.take(MAX_PARSE_MESSAGES).forEach { error ->
            Text(
                text = error,
                style = MaterialTheme.typography.bodySmall,
                color = colors.error,
            )
        }
    }
    if (parsed.warnings.isNotEmpty()) {
        Text(
            text = stringResource(R.string.roster_batch_warnings, parsed.warnings.size),
            style = MaterialTheme.typography.bodySmall,
            color = colors.warning,
        )
        parsed.warnings.take(MAX_PARSE_MESSAGES).forEach { warning ->
            Text(
                text = warning,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
            )
        }
    }
}
