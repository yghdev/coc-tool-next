package com.cocwar.next.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.List
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import com.cocwar.next.R
import com.cocwar.next.core.ui.components.InsetContainer
import com.cocwar.next.core.ui.components.SecondaryButton
import com.cocwar.next.core.ui.components.SectionCard
import com.cocwar.next.core.ui.components.SectionDivider
import com.cocwar.next.core.ui.components.StatusChip
import com.cocwar.next.core.ui.components.StatusTone
import com.cocwar.next.core.ui.theme.LocalCocWarColors
import com.cocwar.next.core.ui.theme.LocalCocWarShapes
import com.cocwar.next.core.ui.theme.LocalCocWarSizes
import com.cocwar.next.core.ui.theme.LocalSpacing
import com.cocwar.next.domain.capture.ScreenshotRetention

/**
 * 截图工具页的四张功能卡（悬浮球 / 无障碍截屏 / 截屏提醒 / 图库与保留期）。
 *
 * 抽出来的原因：页面本体只负责读系统状态与编排，卡片各自是一个「标题 + 状态标签 +
 * 说明 + 动作」的同构结构，堆在同一个文件里会让页面超过单文件上限。
 * 所有状态都由调用方以参数传入，卡片本身不做系统查询，便于 Preview 与测试。
 */

/** 悬浮球卡：开关 + 悬浮窗权限状态。 */
@Composable
internal fun FloatingBallCard(
    ballEnabled: Boolean,
    overlayGranted: Boolean,
    onToggle: (Boolean) -> Unit,
) {
    val spacing = LocalSpacing.current
    SectionCard(
        title = stringResource(R.string.settings_floating_ball_section),
        trailing = {
            StatusChip(
                label = stringResource(
                    if (ballEnabled) R.string.settings_switch_on else R.string.settings_switch_off,
                ),
                tone = if (ballEnabled) StatusTone.Positive else StatusTone.Neutral,
            )
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(spacing.x2)) {
            ToggleRow(
                title = stringResource(R.string.settings_floating_ball_title),
                description = stringResource(R.string.settings_floating_ball_description),
                checked = ballEnabled,
                onCheckedChange = onToggle,
            )
            SectionDivider()
            CaptureStatusRow(
                label = stringResource(R.string.settings_floating_ball_permission_label),
                value = stringResource(
                    if (overlayGranted) {
                        R.string.settings_floating_ball_granted
                    } else {
                        R.string.settings_floating_ball_permission_missing
                    },
                ),
                ready = overlayGranted,
            )
        }
    }
}

/** 无障碍截屏卡：服务状态 + 「去开启」「测一张」。 */
@Composable
internal fun AccessibilityCaptureCard(
    captureEnabled: Boolean,
    testResult: String?,
    onOpenSettings: () -> Unit,
    onTest: () -> Unit,
) {
    val spacing = LocalSpacing.current
    val colors = LocalCocWarColors.current
    SectionCard(
        title = stringResource(R.string.settings_capture_section),
        trailing = {
            StatusChip(
                label = stringResource(
                    if (captureEnabled) {
                        R.string.settings_capture_connected
                    } else {
                        R.string.settings_capture_disconnected
                    },
                ),
                tone = if (captureEnabled) StatusTone.Positive else StatusTone.Warning,
            )
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(spacing.x3)) {
            Text(
                text = stringResource(
                    if (captureEnabled) {
                        R.string.settings_capture_enabled
                    } else {
                        R.string.settings_capture_disabled
                    },
                ),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(spacing.x2),
            ) {
                SecondaryButton(
                    text = stringResource(R.string.settings_capture_open_settings),
                    onClick = onOpenSettings,
                    fillMaxWidth = true,
                    modifier = Modifier.weight(1f),
                )
                // 自检入口：在系统设置里开完无障碍后，先在这里确认「能截、能存」，
                // 再去游戏里用悬浮球，避免把「无障碍没开」误判成「截屏不可用」。
                SecondaryButton(
                    text = stringResource(R.string.settings_capture_test),
                    onClick = onTest,
                    fillMaxWidth = true,
                    modifier = Modifier.weight(1f),
                )
            }
            if (testResult != null) {
                InsetContainer {
                    Text(
                        text = testResult,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textPrimary,
                    )
                }
            }
        }
    }
}

/** 截屏完成提醒卡：没有通知权限时出现，给申请入口与兜底说明。 */
@Composable
internal fun CaptureNotificationCard(
    requestDenied: Boolean,
    onRequestPermission: () -> Unit,
) {
    val spacing = LocalSpacing.current
    val colors = LocalCocWarColors.current
    SectionCard(
        title = stringResource(R.string.settings_notification_label),
        trailing = {
            StatusChip(
                label = stringResource(R.string.capture_notify_status_off),
                tone = StatusTone.Warning,
            )
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(spacing.x2)) {
            Text(
                text = stringResource(R.string.capture_notify_blocked_hint),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
            )
            if (requestDenied) {
                Text(
                    text = stringResource(R.string.capture_notify_blocked_denied),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.warning,
                )
            }
            SecondaryButton(
                text = stringResource(R.string.capture_notify_blocked_action),
                onClick = onRequestPermission,
                fillMaxWidth = true,
            )
        }
    }
}

/** 图库卡：最近一批（可直接去导入）+ 打开图库。 */
@Composable
internal fun GalleryEntryCard(
    latestBatchTitle: String?,
    latestBatchDescription: String?,
    onOpenLatestBatch: () -> Unit,
    onOpenGallery: () -> Unit,
) {
    SectionCard(contentPadding = androidx.compose.foundation.layout.PaddingValues()) {
        if (latestBatchTitle != null && latestBatchDescription != null) {
            CaptureNavRow(
                icon = Icons.Outlined.Share,
                title = latestBatchTitle,
                description = latestBatchDescription,
                onClick = onOpenLatestBatch,
            )
            SectionDivider(inset = true)
        }
        CaptureNavRow(
            icon = Icons.AutoMirrored.Outlined.List,
            title = stringResource(R.string.settings_gallery_entry),
            description = stringResource(R.string.settings_gallery_hint),
            onClick = onOpenGallery,
        )
    }
}

/**
 * 保留期卡（PRD FR-11.8）：截图是识别的原始输入，导入后只剩占空间的作用，
 * 因此给一个保留期；「从不清理」与具体天数并列，用户不必理解「关闭」是什么。
 */
@Composable
internal fun RetentionCard(
    retention: ScreenshotRetention,
    onChange: () -> Unit,
) {
    val spacing = LocalSpacing.current
    val sizes = LocalCocWarSizes.current
    val colors = LocalCocWarColors.current
    SectionCard(title = stringResource(R.string.settings_retention_title)) {
        Column(verticalArrangement = Arrangement.spacedBy(spacing.x2)) {
            Text(
                text = stringResource(R.string.settings_retention_description),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
            )
            SectionDivider()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = sizes.minTouchTarget)
                    .clickable(role = Role.Button, onClick = onChange),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(spacing.x2),
            ) {
                Text(
                    text = stringResource(R.string.settings_retention_change),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    // 值本身带单位（「7 天」/「从不清理」）：右侧只读结论，不写「保留 7」这种半句话。
                    text = if (retention.isNever) {
                        stringResource(R.string.settings_retention_never)
                    } else {
                        stringResource(R.string.settings_retention_days, retention.days)
                    },
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.accent,
                )
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                    contentDescription = null,
                    tint = colors.textTertiary,
                    modifier = Modifier.size(sizes.chevronSize),
                )
            }
        }
    }
}

/**
 * 图库卡里的导航行：图标容器 + 标题 + 说明 + 右箭头。
 *
 * 与设置页的设置行同构（28dp 图标容器、行高 72dp），但只在工具页内部使用，
 * 因此不把设置页的私有行组件提升为公共组件。
 */
@Composable
private fun CaptureNavRow(
    icon: ImageVector,
    title: String,
    description: String,
    onClick: () -> Unit,
) {
    val spacing = LocalSpacing.current
    val sizes = LocalCocWarSizes.current
    val colors = LocalCocWarColors.current
    val shapes = LocalCocWarShapes.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = sizes.rowTwoLine)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = spacing.x4, vertical = spacing.x2),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(spacing.x3),
    ) {
        Box(
            modifier = Modifier
                .size(sizes.iconContainerSize)
                .background(color = colors.surfaceSecondary, shape = shapes.inset),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(sizes.chevronSize),
                tint = colors.textSecondary,
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(spacing.x1),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
            contentDescription = null,
            modifier = Modifier.size(sizes.chevronSize),
            tint = colors.textTertiary,
        )
    }
}
