package com.cocwar.next.feature.backup

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import com.cocwar.next.R
import com.cocwar.next.core.ui.components.PrimaryButton
import com.cocwar.next.core.ui.components.SecondaryButton
import com.cocwar.next.core.ui.theme.LocalSpacing
import com.cocwar.next.core.ui.theme.pageHorizontalPadding

/**
 * 异常场次确认页（PRD 第 10 章）。
 *
 * 先讲清「会导入几场、跳过几场、为什么跳过」，再让用户决定——
 * 而不是导入完了才发现少了场次。异常场整场跳过（半场数据会让参战率算错）。
 */
@Composable
internal fun BackupSkipConfirmPane(
    page: BackupPage.SkipConfirm,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = LocalSpacing.current
    val horizontal = pageHorizontalPadding(LocalConfiguration.current.screenWidthDp)

    Surface(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = horizontal, vertical = spacing.x4),
            verticalArrangement = Arrangement.spacedBy(spacing.x3),
        ) {
            Text(
                text = stringResource(R.string.backup_skip_title),
                style = MaterialTheme.typography.headlineSmall,
            )
            Text(
                text = stringResource(
                    R.string.backup_skip_summary,
                    page.total,
                    page.kept,
                    page.skipped.size,
                ),
                style = MaterialTheme.typography.bodyLarge,
            )
            Text(
                text = stringResource(R.string.backup_skip_detail_title),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            page.skipped.take(MAX_LISTED).forEach { skipped ->
                Text(
                    text = stringResource(
                        R.string.backup_skip_item,
                        skipped.eventName ?: skipped.eventKey,
                        skipped.reason,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            if (page.skipped.size > MAX_LISTED) {
                Text(
                    text = stringResource(R.string.backup_skip_more, page.skipped.size - MAX_LISTED),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            PrimaryButton(
                text = stringResource(R.string.backup_skip_confirm, page.kept),
                onClick = onConfirm,
                fillMaxWidth = true,
            )
            SecondaryButton(
                text = stringResource(R.string.backup_skip_cancel),
                onClick = onCancel,
                fillMaxWidth = true,
            )
        }
    }
}

/** 最多逐条列出几场异常，其余折叠成一行。 */
private const val MAX_LISTED = 5
