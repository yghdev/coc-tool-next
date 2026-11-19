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
import com.cocwar.next.core.ui.components.PrimaryButton
import com.cocwar.next.core.ui.components.PrimaryButtonTone
import com.cocwar.next.core.ui.components.SecondaryButton
import com.cocwar.next.core.ui.components.SectionCard
import com.cocwar.next.core.ui.components.StatusChip
import com.cocwar.next.core.ui.components.StatusTone
import com.cocwar.next.core.ui.theme.LocalCocWarColors
import com.cocwar.next.core.ui.theme.LocalSpacing
import com.cocwar.next.core.ui.theme.pageHorizontalPadding

/**
 * 异常场次确认页（PRD 第 10 章）。
 *
 * 先讲清「会导入几场、跳过几场、为什么跳过」，再让用户决定——
 * 而不是导入完了才发现少了场次。异常场整场跳过（半场数据会让参战率算错）。
 *
 * v2.0：说明收进一张白卡，警告语气只落在 `StatusChip` 上，不做整屏红底；
 * 两个按钮留在内容流末尾，左右排列：取消在左、确认在右，且都用浅色系（主操作 tonal）。
 */
@Composable
internal fun BackupSkipConfirmPane(
    page: BackupPage.SkipConfirm,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalCocWarColors.current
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
        SectionCard(
            title = stringResource(R.string.backup_skip_title),
            trailing = {
                StatusChip(
                    label = stringResource(R.string.backup_chip_skipped),
                    tone = StatusTone.Warning,
                )
            },
        ) {
            Text(
                text = stringResource(
                    R.string.backup_skip_summary,
                    page.total,
                    page.kept,
                    page.skipped.size,
                ),
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                text = stringResource(R.string.backup_skip_detail_title),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
                modifier = Modifier.padding(top = spacing.x3),
            )
            page.skipped.take(MAX_LISTED).forEach { skipped ->
                Text(
                    text = stringResource(
                        R.string.backup_skip_item,
                        skipped.eventName ?: skipped.eventKey,
                        skipped.reason,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                    modifier = Modifier.padding(top = spacing.x1),
                )
            }
            if (page.skipped.size > MAX_LISTED) {
                Text(
                    text = stringResource(R.string.backup_skip_more, page.skipped.size - MAX_LISTED),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textTertiary,
                    modifier = Modifier.padding(top = spacing.x1),
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(spacing.x3),
        ) {
            SecondaryButton(
                text = stringResource(R.string.backup_skip_cancel),
                onClick = onCancel,
                fillMaxWidth = true,
                modifier = Modifier.weight(1f),
            )
            PrimaryButton(
                text = stringResource(R.string.backup_skip_confirm, page.kept),
                onClick = onConfirm,
                fillMaxWidth = true,
                modifier = Modifier.weight(1f),
                tone = PrimaryButtonTone.Tonal,
            )
        }
    }
}

/** 最多逐条列出几场异常，其余折叠成一行。 */
private const val MAX_LISTED = 5
