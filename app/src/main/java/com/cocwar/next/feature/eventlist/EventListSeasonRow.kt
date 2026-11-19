package com.cocwar.next.feature.eventlist

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import com.cocwar.next.R
import com.cocwar.next.core.ui.theme.LocalCocWarColors
import com.cocwar.next.core.ui.theme.LocalCocWarSizes
import com.cocwar.next.core.ui.theme.LocalSpacing
import com.cocwar.next.core.ui.theme.pageHorizontalPadding

/**
 * 本月赛季入口（UI-DESIGN-SPEC v3.1 §7.2 / PRD FR-5.1 v3.3）。
 *
 * 48dp 轻量单行：左侧「本月赛季」+ 已录进度，右侧 chevron。
 * 不再使用灰底、两行文案或 4dp 进度条——入口与页面底同层，避免把首屏切成多个模块。
 * 当月没有联赛战报时仍保留本行，只把进度写成中性文案（不隐藏入口）。
 */
@Composable
internal fun EventListSeasonRow(
    year: Int,
    month: Int,
    recordedCount: Int,
    onOpen: (year: Int, month: Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = LocalSpacing.current
    val sizes = LocalCocWarSizes.current
    val colors = LocalCocWarColors.current
    val total = EventListLeagueGroup.MAX_ROUNDS
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = sizes.minTouchTarget)
            .clickable(role = Role.Button) { onOpen(year, month) }
            .padding(
                horizontal = pageHorizontalPadding(LocalConfiguration.current.screenWidthDp),
                vertical = spacing.x2,
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(spacing.x2),
    ) {
        Text(
            text = stringResource(R.string.eventlist_season_entry),
            style = MaterialTheme.typography.labelLarge,
            color = colors.textSecondary,
            maxLines = 1,
        )
        Text(
            text = if (recordedCount == 0) {
                stringResource(R.string.eventlist_season_empty)
            } else {
                stringResource(R.string.eventlist_season_progress, recordedCount, total)
            },
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Icon(
            imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
            contentDescription = null,
            tint = colors.textTertiary,
            modifier = Modifier.size(sizes.chevronSize),
        )
    }
}
