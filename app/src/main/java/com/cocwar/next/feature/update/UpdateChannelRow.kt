package com.cocwar.next.feature.update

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
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import com.cocwar.next.R
import com.cocwar.next.core.datastore.ThemeMode
import com.cocwar.next.core.ui.theme.CocWarToolTheme
import com.cocwar.next.core.ui.theme.LocalCocWarColors
import com.cocwar.next.core.ui.theme.LocalCocWarShapes
import com.cocwar.next.core.ui.theme.LocalCocWarSizes
import com.cocwar.next.core.ui.theme.LocalSpacing
import com.cocwar.next.domain.update.UpdateChannel

/**
 * 设置 → 关于 → 「更新渠道」行（PRD FR-13.6）。
 *
 * 放在版本行正下方：先看到「我现在是什么版本」，紧接着就是「我要不要预览版」。
 * 行尾直接写当前渠道名，用户不点开也能知道自己在哪条渠道上。
 */
@Composable
internal fun UpdateChannelRow(
    channel: UpdateChannel,
    isDefault: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val spacing = LocalSpacing.current
    val colors = LocalCocWarColors.current
    val sizes = LocalCocWarSizes.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = sizes.rowTwoLine)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) {}
            .padding(horizontal = spacing.x4, vertical = spacing.x2),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(spacing.x3),
    ) {
        Box(
            modifier = Modifier
                .size(sizes.iconContainerSize)
                .background(color = colors.surfaceSecondary, shape = LocalCocWarShapes.current.inset),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Outlined.Refresh,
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
                text = stringResource(R.string.update_channel_title),
                style = MaterialTheme.typography.titleSmall,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = channelDescription(channel, isDefault),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            text = channelLabel(channel),
            style = MaterialTheme.typography.bodySmall,
            color = if (enabled) colors.accent else colors.textTertiary,
        )
        Icon(
            imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
            contentDescription = null,
            modifier = Modifier.size(sizes.chevronSize),
            tint = colors.textTertiary,
        )
    }
}

/** 渠道名（界面唯一出处）。 */
@Composable
internal fun channelLabel(channel: UpdateChannel): String = stringResource(
    when (channel) {
        UpdateChannel.STABLE -> R.string.update_channel_stable
        UpdateChannel.BETA -> R.string.update_channel_beta
    },
)

/**
 * 副标题：渠道说明 + 「跟随当前安装包」。
 *
 * 为什么要把「默认」说出来：用户没选过渠道时看到的是预览版，得知道这是因为
 * 「你装的就是预览版」，而不是系统替他做了个莫名的决定。
 */
@Composable
internal fun channelDescription(channel: UpdateChannel, isDefault: Boolean): String {
    val base = stringResource(
        when (channel) {
            UpdateChannel.STABLE -> R.string.update_channel_stable_desc
            UpdateChannel.BETA -> R.string.update_channel_beta_desc
        },
    )
    return if (isDefault) {
        base + " · " + stringResource(R.string.update_channel_default_hint)
    } else {
        base
    }
}

/**
 * 渠道单选弹窗（FR-13.6）。
 *
 * 两个选项 + 一句影响说明。**不写「切换后立刻降级」**：从预览版切到稳定版不会降级，
 * App 会停在已安装的版本，直到有更新的正式版——Android 本身也不允许降级安装。
 */
@Composable
internal fun UpdateChannelDialog(
    current: UpdateChannel,
    onSelect: (UpdateChannel) -> Unit,
    onDismiss: () -> Unit,
) {
    val spacing = LocalSpacing.current
    val colors = LocalCocWarColors.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surfaceElevated,
        title = {
            Text(
                text = stringResource(R.string.update_channel_dialog_title),
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(spacing.x1)) {
                UpdateChannel.entries.forEach { channel ->
                    val selected = channel == current
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = LocalCocWarSizes.current.minTouchTarget)
                            .selectable(
                                selected = selected,
                                role = Role.RadioButton,
                                onClick = { onSelect(channel) },
                            )
                            .padding(vertical = spacing.x2),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(spacing.x2),
                    ) {
                        RadioButton(selected = selected, onClick = null)
                        Column(verticalArrangement = Arrangement.spacedBy(spacing.x1)) {
                            Text(
                                text = channelLabel(channel),
                                style = MaterialTheme.typography.titleSmall,
                                color = colors.textPrimary,
                            )
                            Text(
                                text = stringResource(
                                    when (channel) {
                                        UpdateChannel.STABLE -> R.string.update_channel_stable_desc
                                        UpdateChannel.BETA -> R.string.update_channel_beta_desc
                                    },
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary,
                            )
                        }
                    }
                }
                Text(
                    text = stringResource(R.string.update_channel_dialog_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textTertiary,
                    modifier = Modifier.padding(top = spacing.x2),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = LocalCocWarSizes.current.minTouchTarget),
            ) {
                Text(
                    text = stringResource(R.string.update_channel_dialog_close),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        },
    )
}

@Preview(name = "更新渠道弹窗 · 浅色", showBackground = true, widthDp = 360)
@Composable
private fun UpdateChannelDialogPreview() {
    CocWarToolTheme {
        UpdateChannelDialog(current = UpdateChannel.BETA, onSelect = {}, onDismiss = {})
    }
}

@Preview(name = "更新渠道弹窗 · 深色", showBackground = true, widthDp = 360)
@Composable
private fun UpdateChannelDialogDarkPreview() {
    CocWarToolTheme(themeMode = ThemeMode.DARK) {
        UpdateChannelDialog(current = UpdateChannel.STABLE, onSelect = {}, onDismiss = {})
    }
}

@Preview(name = "更新渠道行 · 预览版（默认）", showBackground = true, widthDp = 360)
@Composable
private fun UpdateChannelRowPreview() {
    CocWarToolTheme {
        UpdateChannelRow(channel = UpdateChannel.BETA, isDefault = true, onClick = {})
    }
}

@Preview(name = "更新渠道行 · 稳定版（深色）", showBackground = true, widthDp = 360)
@Composable
private fun UpdateChannelRowDarkPreview() {
    CocWarToolTheme(themeMode = ThemeMode.DARK) {
        UpdateChannelRow(channel = UpdateChannel.STABLE, isDefault = false, onClick = {})
    }
}
