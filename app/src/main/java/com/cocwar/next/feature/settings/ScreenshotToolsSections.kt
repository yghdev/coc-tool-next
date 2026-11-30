package com.cocwar.next.feature.settings

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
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
import com.cocwar.next.R
import com.cocwar.next.core.platform.capture.ScreenshotGroup
import com.cocwar.next.core.ui.components.PrimaryButton
import com.cocwar.next.core.ui.components.PrimaryButtonTone
import com.cocwar.next.core.ui.components.SecondaryButton
import com.cocwar.next.core.ui.components.SectionCard
import com.cocwar.next.core.ui.theme.LocalCocWarColors
import com.cocwar.next.core.ui.theme.LocalCocWarShapes
import com.cocwar.next.core.ui.theme.LocalCocWarSizes
import com.cocwar.next.core.ui.theme.LocalSpacing
import com.cocwar.next.domain.capture.ScreenshotKind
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
            .border(width = sizes.borderWidth, color = colors.accent, shape = shapes.inset)
            .padding(horizontal = spacing.x3, vertical = spacing.x2),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(spacing.x2),
    ) {
        Icon(
            imageVector = Icons.Outlined.Info,
            contentDescription = null,
            tint = colors.accent,
            modifier = Modifier.size(sizes.iconSmall),
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = colors.textPrimary,
        )
    }
}

/**
 * 通知权限缺失时的兜底卡（PRD FR-11.7）。
 *
 * 有最近一批时给「最近一批 N 张 · 去导入」——通知发不出去，回程不能一起没了；
 * 没有截图时只留申请入口，避免出现一个点不了的主按钮。
 */
@Composable
internal fun CaptureNotificationFallbackCard(
    latestBatch: ScreenshotGroup?,
    latestBatchKind: ScreenshotKind?,
    requestDenied: Boolean,
    onOpenImport: (batchId: String?) -> Unit,
    onOpenRoster: (batchId: String?) -> Unit,
    onRequestPermission: () -> Unit,
) {
    val spacing = LocalSpacing.current
    val colors = LocalCocWarColors.current
    SectionCard {
        Column(verticalArrangement = Arrangement.spacedBy(spacing.x2)) {
            Text(
                text = stringResource(R.string.capture_notify_blocked_title),
                style = MaterialTheme.typography.titleMedium,
                color = colors.textPrimary,
            )
            Text(
                text = stringResource(R.string.capture_notify_blocked_hint),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
            )
            if (requestDenied) {
                Text(
                    text = stringResource(R.string.capture_notify_blocked_denied),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                )
            }
            latestBatch?.let { batch ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(spacing.x3),
                ) {
                    SecondaryButton(
                        text = stringResource(R.string.capture_notify_blocked_action),
                        onClick = onRequestPermission,
                        fillMaxWidth = true,
                        modifier = Modifier.weight(1f),
                    )
                    PrimaryButton(
                        text = stringResource(
                            if (latestBatchKind == ScreenshotKind.ROSTER) R.string.capture_notify_blocked_roster else R.string.capture_notify_blocked_import,
                            batch.entries.size,
                        ),
                        onClick = {
                            if (latestBatchKind == ScreenshotKind.ROSTER) onOpenRoster(batch.groupId) else onOpenImport(batch.groupId)
                        },
                        fillMaxWidth = true,
                        modifier = Modifier.weight(1f),
                        tone = PrimaryButtonTone.Tonal,
                    )
                }
            } ?: SecondaryButton(
                text = stringResource(R.string.capture_notify_blocked_action),
                onClick = onRequestPermission,
                fillMaxWidth = true,
            )
        }
    }
}

/**
 * 本机没装任何渠道《部落冲突》时的说明卡（PRD FR-11.6 的「游戏已安装」体检项）。
 *
 * 应用不做安装也不跳应用商店：只讲清「要装游戏」这一条，装好后回到本页会重新探测。
 */
@Composable
internal fun GameMissingCard() {
    val spacing = LocalSpacing.current
    val colors = LocalCocWarColors.current
    SectionCard {
        Column(verticalArrangement = Arrangement.spacedBy(spacing.x2)) {
            Text(
                text = stringResource(R.string.capture_check_game_missing_title),
                style = MaterialTheme.typography.titleMedium,
                color = colors.textPrimary,
            )
            Text(
                text = stringResource(R.string.capture_check_game_missing_hint),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
            )
        }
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
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = sizes.minTouchTarget)
            .padding(vertical = spacing.x1),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.bodyLarge)
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}