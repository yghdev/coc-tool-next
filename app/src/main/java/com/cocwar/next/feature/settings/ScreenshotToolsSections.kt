package com.cocwar.next.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import com.cocwar.next.R
import com.cocwar.next.core.ui.components.InsetContainer
import com.cocwar.next.core.ui.components.SectionCard
import com.cocwar.next.core.ui.components.StatusChip
import com.cocwar.next.core.ui.components.StatusTone
import com.cocwar.next.core.ui.theme.LocalCocWarColors
import com.cocwar.next.core.ui.theme.LocalCocWarShapes
import com.cocwar.next.core.ui.theme.LocalCocWarSizes
import com.cocwar.next.core.ui.theme.LocalSpacing
import com.cocwar.next.domain.capture.ScreenshotToolItem

/**
 * 截图工具页的「被高亮区块」容器（PRD FR-11.6）。
 *
 * 从战报页「去截屏」发现缺项进来时，缺的那一项要一眼看见：
 * 强调色描边 + 一条说明条 + 自动滚动到它（[onPositioned] 把内容坐标交给页面）。
 * 非高亮状态不改变任何外观，避免把工具页本身做成常亮引导页。
 *
 * @param item 本区块代表的体检项
 * @param highlight 本次要高亮的项（null = 从设置进来，不做引导）
 * @param onPositioned 高亮区块布局完成时回调它的坐标（页面据此滚到它）
 * @param hint 说明条文案（仅高亮时显示）
 */
@Composable
internal fun ToolHighlightSection(
    item: ScreenshotToolItem,
    highlight: ScreenshotToolItem?,
    onPositioned: (LayoutCoordinates) -> Unit,
    hint: String?,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val active = item == highlight
    val colors = LocalCocWarColors.current
    val shapes = LocalCocWarShapes.current
    val sizes = LocalCocWarSizes.current
    val spacing = LocalSpacing.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .onGloballyPositioned { coordinates ->
                if (active) onPositioned(coordinates)
            }
            .then(
                if (active) {
                    Modifier
                        .border(sizes.borderWidth, colors.accent, shapes.card)
                        .padding(spacing.x3)
                } else {
                    Modifier
                },
            ),
        verticalArrangement = Arrangement.spacedBy(spacing.x2),
    ) {
        if (active && hint != null) {
            CaptureHintBanner(text = hint)
        }
        content()
    }
}

/** 缺项说明条：告诉用户「为什么停在这一项、下一步点哪儿」。 */
@Composable
private fun CaptureHintBanner(text: String) {
    val colors = LocalCocWarColors.current
    val shapes = LocalCocWarShapes.current
    val sizes = LocalCocWarSizes.current
    val spacing = LocalSpacing.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(color = colors.accentContainer, shape = shapes.inset)
            .border(width = sizes.borderWidth, color = colors.accent, shape = shapes.inset)
            .padding(horizontal = spacing.x3, vertical = spacing.x2),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(spacing.x2),
    ) {
        Icon(
            imageVector = Icons.Outlined.Info,
            contentDescription = null,
            tint = colors.onAccentContainer,
            modifier = Modifier.size(sizes.iconSmall),
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = colors.onAccentContainer,
        )
    }
}

/** 概览条里的一项状态：标签 + 结论 + 是否已就绪（决定图标与语气）。 */
internal data class CaptureStatusItem(
    val label: String,
    val value: String,
    val ready: Boolean,
)

/**
 * 截图工具页顶部概览卡：一句话说清「这套工具怎么用」，再用三格状态给出当前进度。
 *
 * 为什么置顶：这一页全是系统级权限，用户进来第一件事是判断「我现在能不能截」，
 * 而不是逐个读卡片。状态条把「悬浮球 / 无障碍 / 提醒」三件事压成一行，
 * 缺项仍然由下面的卡片与高亮条负责解释。
 */
@Composable
internal fun CaptureIntroCard(
    ready: Boolean,
    statusItems: List<CaptureStatusItem>,
    modifier: Modifier = Modifier,
) {
    val spacing = LocalSpacing.current
    val colors = LocalCocWarColors.current
    SectionCard(modifier = modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(spacing.x3)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(spacing.x2),
            ) {
                Text(
                    text = stringResource(R.string.settings_tools_intro_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.textPrimary,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                StatusChip(
                    label = stringResource(
                        if (ready) R.string.settings_capture_ready else R.string.settings_capture_not_ready,
                    ),
                    tone = if (ready) StatusTone.Positive else StatusTone.Warning,
                    leadingIcon = if (ready) Icons.Outlined.CheckCircle else Icons.Outlined.Warning,
                )
            }
            Text(
                text = stringResource(R.string.settings_tools_intro_body),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
            )
            CaptureStatusStrip(items = statusItems)
            Text(
                text = stringResource(R.string.settings_tools_intro_note),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textTertiary,
            )
        }
    }
}

/**
 * 三格状态条：卡内第二层容器（填充不描边），列间用 1px 竖线分隔。
 *
 * 状态点只区分「就绪 / 待办」两种，不用三块橙色填充：
 * 权限页本来就处处是待办，整屏警示色会让真正的缺失项失去重量。
 */
@Composable
private fun CaptureStatusStrip(items: List<CaptureStatusItem>) {
    val spacing = LocalSpacing.current
    val colors = LocalCocWarColors.current
    val sizes = LocalCocWarSizes.current
    InsetContainer {
        Row(verticalAlignment = Alignment.CenterVertically) {
            items.forEachIndexed { index, item ->
                if (index > 0) {
                    Box(
                        modifier = Modifier
                            .padding(horizontal = spacing.x2)
                            .width(sizes.borderWidth)
                            .height(spacing.x6)
                            .background(colors.border),
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(spacing.x1),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(spacing.x1),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(spacing.x2)
                                .background(
                                    color = if (item.ready) colors.success else colors.warning,
                                    shape = LocalCocWarShapes.current.circle,
                                ),
                        )
                        Text(
                            text = item.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text(
                        text = item.value,
                        style = MaterialTheme.typography.titleSmall,
                        color = if (item.ready) colors.textPrimary else colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/**
 * 卡片内的一行只读状态：左侧标签，右侧状态标签。
 *
 * 权限类信息（悬浮窗 / 无障碍服务）都走这一行，避免每处各写一套颜色与字号；
 * 状态同时用文字与图标表达，不单靠颜色（spec 2.2 规则 7）。
 */
@Composable
internal fun CaptureStatusRow(
    label: String,
    value: String,
    ready: Boolean,
    modifier: Modifier = Modifier,
) {
    val spacing = LocalSpacing.current
    val sizes = LocalCocWarSizes.current
    val colors = LocalCocWarColors.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = sizes.minTouchTarget),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(spacing.x3),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textPrimary,
            modifier = Modifier.weight(1f),
        )
        StatusChip(
            label = value,
            tone = if (ready) StatusTone.Positive else StatusTone.Warning,
            leadingIcon = if (ready) Icons.Outlined.CheckCircle else Icons.Outlined.Warning,
        )
    }
}

/** 截图工具页的开关行（悬浮球）。 */
@Composable
internal fun ToggleRow(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val spacing = LocalSpacing.current
    val sizes = LocalCocWarSizes.current
    val colors = LocalCocWarColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = sizes.rowTwoLine),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(spacing.x3),
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(spacing.x1),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = colors.textPrimary,
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}