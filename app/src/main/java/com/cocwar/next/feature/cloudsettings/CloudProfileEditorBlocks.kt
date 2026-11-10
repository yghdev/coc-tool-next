package com.cocwar.next.feature.cloudsettings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import com.cocwar.next.R
import com.cocwar.next.core.ui.components.LoadingState
import com.cocwar.next.core.ui.components.SecondaryButton
import com.cocwar.next.core.ui.components.SectionCard
import com.cocwar.next.core.ui.components.SectionDivider
import com.cocwar.next.core.ui.theme.LocalCocWarColors
import com.cocwar.next.core.ui.theme.LocalCocWarSizes
import com.cocwar.next.core.ui.theme.LocalSpacing
import com.cocwar.next.domain.cloud.CloudProviderPreset
import com.cocwar.next.domain.cloud.CloudProviderPresets
import com.cocwar.next.domain.cloud.CloudProviderProfile

/**
 * 预置服务商选择区。
 *
 * 只在新配置时出现：编辑已有配置时用户已经填好了，再放一排按钮反而容易误触覆盖。
 * v2.0 里它是「一张白卡 + 胶囊按钮」，不是卡片套卡片。
 */
@Composable
internal fun CloudPresetSection(onPick: (CloudProviderPreset) -> Unit) {
    val colors = LocalCocWarColors.current
    val spacing = LocalSpacing.current
    SectionCard(title = stringResource(R.string.cloud_preset_title)) {
        Column(verticalArrangement = Arrangement.spacedBy(spacing.x3)) {
            Text(
                text = stringResource(R.string.cloud_preset_hint),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textTertiary,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(spacing.x2),
                verticalArrangement = Arrangement.spacedBy(spacing.x2),
            ) {
                CloudProviderPresets.ALL.forEach { preset ->
                    SecondaryButton(
                        text = preset.name,
                        onClick = { onPick(preset) },
                    )
                }
            }
        }
    }
}

/** 模型发现状态（加载 / 失败 / 空 / 成功下拉）。 */
@Composable
internal fun ModelDiscoveryBlock(
    discovery: ModelDiscoveryState,
    draft: ProfileDraft,
    actions: CloudSettingsActions,
) {
    val colors = LocalCocWarColors.current
    val sizes = LocalCocWarSizes.current
    val spacing = LocalSpacing.current

    when (discovery) {
        ModelDiscoveryState.Idle -> Unit
        ModelDiscoveryState.Loading -> Row(verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(
                modifier = Modifier.size(sizes.buttonProgressSize),
                strokeWidth = sizes.buttonProgressStroke,
            )
            Spacer(modifier = Modifier.width(spacing.x2))
            Text(
                text = stringResource(R.string.cloud_models_loading),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
            )
        }

        is ModelDiscoveryState.Failed -> Text(
            text = stringResource(R.string.cloud_models_failed, discovery.error.message),
            style = MaterialTheme.typography.bodySmall,
            color = colors.error,
        )

        is ModelDiscoveryState.Success -> {
            if (discovery.models.isEmpty()) {
                Text(
                    text = stringResource(R.string.cloud_models_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textTertiary,
                )
            } else {
                CloudDropdown(
                    label = stringResource(R.string.cloud_model_picker),
                    selectedText = draft.model.ifBlank { stringResource(R.string.cloud_field_model) },
                    options = discovery.models.map { it.displayName ?: it.id },
                    onSelect = { index -> actions.onModelChange(discovery.models[index].id) },
                )
            }
        }
    }
}

/** 「测试连接」探测结果：成功/失败都贴着按钮内联展示。 */
@Composable
internal fun ProbeStatusBlock(probe: ProbeState) {
    val colors = LocalCocWarColors.current
    val spacing = LocalSpacing.current

    when (probe) {
        ProbeState.Idle -> Unit
        ProbeState.Loading -> LoadingState(
            message = stringResource(R.string.cloud_probe_loading),
            compact = true,
        )

        is ProbeState.Success -> Column(
            verticalArrangement = Arrangement.spacedBy(spacing.x1),
        ) {
            Text(
                text = stringResource(
                    R.string.cloud_probe_success,
                    probe.info.elapsedMs,
                    probe.info.model,
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.success,
            )
            probe.info.sampleText?.takeIf { it.isNotBlank() }?.let { sample ->
                Text(
                    text = stringResource(R.string.cloud_probe_sample, sample),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textTertiary,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        is ProbeState.Failed -> Text(
            text = stringResource(R.string.cloud_probe_failed, probe.error.message),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.error,
        )
    }
}

/**
 * 编辑已有供应商时的次级动作卡：设为当前 / 删除。
 *
 * 这两件事从列表行搬到这里，是为了让列表行只承担「进入编辑」一件事；
 * 删除依旧是行 + `ConfirmDialog` 两步，不会误触即删。
 */
@Composable
internal fun CloudProfileActionsSection(
    profile: CloudProviderProfile,
    isActive: Boolean,
    actions: CloudSettingsActions,
) {
    SectionCard {
        if (!isActive) {
            CloudSettingsRow(
                icon = Icons.Outlined.CheckCircle,
                label = stringResource(R.string.cloud_action_set_active),
                onClick = { actions.onSetActive(profile.id) },
            )
            SectionDivider()
        }
        CloudSettingsRow(
            icon = Icons.Outlined.Delete,
            label = stringResource(R.string.cloud_action_delete),
            danger = true,
            onClick = { actions.onRequestDelete(profile) },
        )
    }
}
