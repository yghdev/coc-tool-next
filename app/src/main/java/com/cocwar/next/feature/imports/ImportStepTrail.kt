package com.cocwar.next.feature.imports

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
 * 导入流程步骤指示（PRD FR-1.1 五段式 → 用户可感知的四步）。
 *
 * 视觉刻意做得轻：只有「数字圆点 + 短标签 + 1px 连接线」，当前步用强调色 `accent`，
 * 其余步用第三档灰 `textTertiary`，**不做大色块进度条**，避免抢走预览表的主体地位。
 * 整行高度取 `chipHeight`（26dp），满足「≤32dp」的紧凑要求。
 *
 * 步骤与页面状态一一对应：[ImportUiState.Editing] 选择 → [ImportUiState.Parsing] 识别
 * → [ImportUiState.Preview] 校验 → [ImportUiState.Saving] 保存。
 */
@Composable
internal fun ImportStepTrail(
    state: ImportUiState,
    modifier: Modifier = Modifier,
) {
    val currentIndex = when (state) {
        is ImportUiState.Editing -> 0
        is ImportUiState.Parsing -> 1
        is ImportUiState.Preview -> 2
        is ImportUiState.Saving -> 3
    }
    ImportStepRow(
        steps = listOf(
            stringResource(R.string.imports_step_select),
            stringResource(R.string.imports_step_recognize),
            stringResource(R.string.imports_step_verify),
            stringResource(R.string.imports_step_save),
        ),
        currentIndex = currentIndex,
        modifier = modifier,
    )
}

/**
 * 步骤行本体：数字圆点 + 标签，步与步之间用 1px 线连接。
 *
 * 读屏时整行合并为一个节点，状态描述为当前步名称（避免逐个朗读数字与标签）。
 */
@Composable
private fun ImportStepRow(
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
