package com.cocwar.next.feature.backup

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import com.cocwar.next.R
import com.cocwar.next.core.ui.components.SectionDivider
import com.cocwar.next.core.ui.theme.CocWarNumericStyles
import com.cocwar.next.core.ui.theme.LocalCocWarColors
import com.cocwar.next.core.ui.theme.LocalCocWarShapes
import com.cocwar.next.core.ui.theme.LocalCocWarSizes
import com.cocwar.next.core.ui.theme.LocalSpacing

/**
 * 备份流程步骤指示（PRD FR-8.1 / 8.2）。
 *
 * 两条流程共用同一套视觉：
 * - 导出：导出 → 完成（[BackupPage.Exporting]）；
 * - 导入：[BackupPage.ImportParsing] 读取 → [BackupPage.SkipConfirm] 校验 →
 *   [BackupPage.Preview] 处理冲突 → [BackupPage.Importing] 写入 → 完成。
 *
 * 视觉与导入页一致：数字圆点 + 短标签 + 1px 连接线，当前步用 `accent`，
 * 其余步用 `textTertiary`；整行高度 `chipHeight`（26dp），不做大色块。
 * 概览页是入口而不是流程中的一步，不显示步骤指示。
 */
@Composable
internal fun BackupStepTrail(
    page: BackupPage,
    modifier: Modifier = Modifier,
) {
    val spec = page.trailSpec() ?: return
    BackupStepRow(
        steps = spec.labelResIds.map { stringResource(it) },
        currentIndex = spec.currentIndex,
        modifier = modifier,
    )
}

/** 步骤条内容（资源 id 而不是字符串：`stringResource` 只能在组合里取值）。 */
private data class TrailSpec(val labelResIds: List<Int>, val currentIndex: Int)

private fun BackupPage.trailSpec(): TrailSpec? = when (this) {
    BackupPage.Overview -> null
    BackupPage.Exporting -> TrailSpec(
        labelResIds = listOf(R.string.backup_step_export, R.string.backup_step_done),
        currentIndex = 0,
    )

    BackupPage.ImportParsing -> importTrail(lastStep = R.string.backup_step_write, currentIndex = 0)
    is BackupPage.SkipConfirm -> importTrail(R.string.backup_step_write, currentIndex = 1)
    is BackupPage.Preview -> importTrail(R.string.backup_step_write, currentIndex = 2)
    BackupPage.Importing -> importTrail(R.string.backup_step_write, currentIndex = 3)
    is BackupPage.Result -> importTrail(R.string.backup_step_done, currentIndex = 3)
    is BackupPage.Failure -> importTrail(R.string.backup_step_write, currentIndex = 1)
}

private fun importTrail(lastStep: Int, currentIndex: Int) = TrailSpec(
    labelResIds = listOf(
        R.string.backup_step_read,
        R.string.backup_step_verify,
        R.string.backup_step_conflict,
        lastStep,
    ),
    currentIndex = currentIndex,
)

/** 步骤行本体：数字圆点 + 标签，步与步之间 1px 连接线；读屏合并为单节点。 */
@Composable
private fun BackupStepRow(
    steps: List<String>,
    currentIndex: Int,
    modifier: Modifier = Modifier,
) {
    val colors = LocalCocWarColors.current
    val shapes = LocalCocWarShapes.current
    val sizes = LocalCocWarSizes.current
    val spacing = LocalSpacing.current
    val currentLabel = steps.getOrNull(currentIndex).orEmpty()

    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = sizes.chipHeight)
            .semantics(mergeDescendants = true) { stateDescription = currentLabel },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(spacing.x1),
    ) {
        steps.forEachIndexed { index, label ->
            val active = index == currentIndex
            if (index > 0) {
                SectionDivider(modifier = Modifier.width(spacing.x2))
            }
            Box(
                modifier = Modifier
                    .size(sizes.iconLarge)
                    .background(
                        color = if (active) colors.accentContainer else colors.surfaceSecondary,
                        shape = shapes.circle,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = (index + 1).toString(),
                    style = CocWarNumericStyles.label,
                    color = if (active) colors.onAccentContainer else colors.textTertiary,
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (active) colors.accent else colors.textTertiary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
