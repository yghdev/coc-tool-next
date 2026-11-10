package com.cocwar.next.feature.eventdetail

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import com.cocwar.next.R
import com.cocwar.next.core.ui.components.SectionCard
import com.cocwar.next.core.ui.components.SectionDivider
import com.cocwar.next.core.ui.components.StatusChip
import com.cocwar.next.core.ui.components.StatusTone
import com.cocwar.next.core.ui.format.DateTimeFormat
import com.cocwar.next.core.ui.theme.CocWarNumericStyles
import com.cocwar.next.domain.rule.naming.WarNameFormatter
import com.cocwar.next.core.ui.theme.LocalCocWarColors
import com.cocwar.next.core.ui.theme.LocalCocWarShapes
import com.cocwar.next.core.ui.theme.LocalCocWarSizes
import com.cocwar.next.core.ui.theme.LocalSpacing
import com.cocwar.next.domain.model.WarEvent
import com.cocwar.next.domain.model.WarType

/**
 * 战报详情头部卡（PRD FR-3.1）。
 *
 * v2.0 视觉层级：全页只保留**一个**视觉焦点——本场总星数（有效贡献，Headline 等宽数字）；
 * 总摧毁率与成员数降一档到 Title，标签统一第三档灰。类型徽标用中性胶囊，
 * 不再用强调色填底（避免一进页面就满屏彩色）。
 *
 * 卡内不再套卡：头部只有一层 [SectionCard]，分隔用 [SectionDivider]。
 */
@Composable
internal fun EventHeaderCard(
    event: WarEvent,
    memberCount: Int,
    onRenameEvent: () -> Unit,
    onEditDate: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = LocalSpacing.current

    SectionCard(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            TypeBadge(type = event.type)
            DateAction(
                date = DateTimeFormat.formatDate(event.createdAt),
                onEditDate = onEditDate,
            )
        }
        // 战报名可点击修改（标准名会同步 type / round，由 Repository 负责）。
        NameAction(name = event.name, onRenameEvent = onRenameEvent)
        SectionDivider(modifier = Modifier.padding(vertical = spacing.x3))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(spacing.x3),
        ) {
            HeaderMetric(
                value = event.clanTotalStars.toString(),
                label = stringResource(R.string.eventdetail_header_total_stars),
                // 口径标注（PRD 4.7 / spec 5.3）：星数一律是「有效贡献」，不能靠颜色让用户猜。
                caption = stringResource(R.string.eventdetail_header_total_stars_caption),
                emphasis = true,
                modifier = Modifier.weight(1f),
            )
            HeaderMetric(
                value = event.clanTotalDestruction,
                label = stringResource(R.string.eventdetail_header_total_destruction),
                emphasis = false,
                modifier = Modifier.weight(1f),
            )
            HeaderMetric(
                value = memberCount.toString(),
                label = stringResource(R.string.eventdetail_header_member_count),
                emphasis = false,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/**
 * 头部单项指标。
 *
 * [emphasis] = true 的那个是整页焦点（Headline 等宽数字 + 主文字色）；
 * 其余降一档（Title）+ 第二档灰，保证「一屏一个焦点」。
 */
@Composable
private fun HeaderMetric(
    value: String,
    label: String,
    emphasis: Boolean,
    modifier: Modifier = Modifier,
    caption: String? = null,
) {
    val colors = LocalCocWarColors.current
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(LocalSpacing.current.x1),
    ) {
        Text(
            text = value,
            style = if (emphasis) CocWarNumericStyles.headline else CocWarNumericStyles.title,
            color = if (emphasis) MaterialTheme.colorScheme.onSurface else colors.textSecondary,
            maxLines = 1,
            softWrap = false,
            // 头部三个指标是本页核心数字：宁可被 weight 压缩也不允许省略号吞掉（LA-16）。
            overflow = TextOverflow.Clip,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = colors.textTertiary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (caption != null) {
            Text(
                text = caption,
                style = MaterialTheme.typography.labelSmall,
                color = colors.textTertiary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** 战报名行：整行可点（改本场名字），编辑图标只是视觉提示。 */
@Composable
private fun NameAction(
    name: String,
    onRenameEvent: () -> Unit,
) {
    val spacing = LocalSpacing.current
    val sizes = LocalCocWarSizes.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = sizes.minTouchTarget)
            .clip(LocalCocWarShapes.current.inset)
            .clickable(onClick = onRenameEvent)
            .padding(vertical = spacing.x1),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            // PRD FR-2.1：标准 SAABBCC 名统一显示为「第 N 场」；原始编码降为脚注，
            // 既保留可追溯性，也不让 7 位数字成为卡片里最大的字。
            Text(
                text = WarNameFormatter.displayName(name),
                style = MaterialTheme.typography.titleLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (WarNameFormatter.displayName(name) != name) {
                Text(
                    text = name,
                    style = CocWarNumericStyles.body,
                    color = LocalCocWarColors.current.textTertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(modifier = Modifier.width(spacing.x2))
        Icon(
            imageVector = Icons.Outlined.Edit,
            contentDescription = stringResource(R.string.eventdetail_edit_event_name),
            tint = LocalCocWarColors.current.textTertiary,
            modifier = Modifier.size(sizes.iconSmall),
        )
    }
}

/** 日期行（可点改日期）：与类型徽标同一行，省一层 48dp 行高；东八区口径见 PRD 6.10。 */
@Composable
private fun DateAction(
    date: String,
    onEditDate: () -> Unit,
) {
    val spacing = LocalSpacing.current
    val sizes = LocalCocWarSizes.current
    val colors = LocalCocWarColors.current
    Row(
        modifier = Modifier
            .heightIn(min = sizes.minTouchTarget)
            .clip(LocalCocWarShapes.current.tag)
            .clickable(onClick = onEditDate)
            .padding(horizontal = spacing.x2),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(spacing.x1),
    ) {
        Text(
            text = date,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textSecondary,
        )
        Icon(
            imageVector = Icons.Outlined.Edit,
            contentDescription = stringResource(R.string.eventdetail_edit_date),
            tint = colors.textTertiary,
            modifier = Modifier.size(sizes.iconSmall),
        )
    }
}

/** 类型徽标：中性胶囊（部落战 / 联赛），不用强调色填底。 */
@Composable
private fun TypeBadge(type: WarType) {
    StatusChip(
        label = when (type) {
            WarType.WAR -> stringResource(R.string.eventdetail_type_war)
            WarType.LEAGUE -> stringResource(R.string.eventdetail_type_league)
        },
        tone = StatusTone.Neutral,
    )
}

/** 待确认提示（FR-1.10）：语义 info 容器色，中性提示、不吓人、不隐藏。 */
@Composable
internal fun PendingBanner(
    pendingCount: Int,
    modifier: Modifier = Modifier,
) {
    val spacing = LocalSpacing.current
    val colors = LocalCocWarColors.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = LocalCocWarShapes.current.inset,
        color = colors.infoContainer,
        contentColor = colors.onInfoContainer,
    ) {
        Text(
            text = stringResource(R.string.eventdetail_pending_banner, pendingCount),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onInfoContainer,
            modifier = Modifier.padding(horizontal = spacing.x4, vertical = spacing.x3),
        )
    }
}
