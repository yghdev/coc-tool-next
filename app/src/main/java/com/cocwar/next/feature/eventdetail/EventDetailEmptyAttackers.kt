package com.cocwar.next.feature.eventdetail

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import com.cocwar.next.R
import com.cocwar.next.core.ui.components.SectionCard
import com.cocwar.next.core.ui.components.SectionDivider
import com.cocwar.next.core.ui.components.StatusChip
import com.cocwar.next.core.ui.components.StatusTone
import com.cocwar.next.core.ui.theme.LocalCocWarColors
import com.cocwar.next.core.ui.theme.LocalCocWarSizes
import com.cocwar.next.core.ui.theme.LocalSpacing

/**
 * 空刀公示（PRD FR-3.5）：按 rank 升序的无卡行 + 1px 分隔线（最后一行不画）。
 *
 * 「全员出刀」是**中性完成态**：用一枚 Positive 胶囊 + 文案双重编码，
 * 不再整卡铺满主色容器（v2.0 禁止满屏彩色）。
 */
@Composable
internal fun EmptyAttackersSection(
    emptyAttackers: List<EmptyAttacker>,
    modifier: Modifier = Modifier,
) {
    val colors = LocalCocWarColors.current
    val sizes = LocalCocWarSizes.current
    val spacing = LocalSpacing.current

    SectionCard(
        modifier = modifier,
        title = stringResource(R.string.eventdetail_empty_attackers_title),
    ) {
        if (emptyAttackers.isEmpty()) {
            Row(
                modifier = Modifier.heightIn(min = sizes.rowSingleLine),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                StatusChip(
                    label = stringResource(R.string.eventdetail_empty_attackers_none),
                    tone = StatusTone.Positive,
                )
            }
            return@SectionCard
        }
        emptyAttackers.forEachIndexed { index, attacker ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = sizes.rowSingleLine),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(
                        R.string.eventdetail_empty_attackers_item,
                        attacker.rank,
                        attacker.memberName,
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (index != emptyAttackers.lastIndex) {
                SectionDivider(modifier = Modifier.padding(horizontal = spacing.x1))
            }
        }
    }
}
