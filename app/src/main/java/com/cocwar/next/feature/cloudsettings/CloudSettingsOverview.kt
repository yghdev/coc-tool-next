package com.cocwar.next.feature.cloudsettings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.cocwar.next.R
import com.cocwar.next.core.ui.components.EmptyState
import com.cocwar.next.core.ui.components.SecondaryButton
import com.cocwar.next.core.ui.components.SectionCard
import com.cocwar.next.core.ui.components.SectionDivider
import com.cocwar.next.core.ui.components.StatusChip
import com.cocwar.next.core.ui.components.StatusTone
import com.cocwar.next.core.ui.theme.LocalSpacing
import com.cocwar.next.domain.cloud.CloudProviderProfile

/**
 * 设置页总览：供应商分组卡 + 提示词分组卡（同页纵向滚动）。
 *
 * v2.0 结构：每组一张 `SectionCard`，组内「行 + 1px 分隔线」；
 * 行是导航语义（点行进入编辑），删除/设为当前这类次级动作收在编辑页底部，
 * 避免每行挂三个按钮把列表挤成按钮墙。删除仍走 `ConfirmDialog`。
 */
@Composable
internal fun CloudSettingsOverview(
    content: CloudSettingsUiState.Content,
    actions: CloudSettingsActions,
    modifier: Modifier = Modifier,
) {
    val spacing = LocalSpacing.current
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = cloudContentPadding(),
        verticalArrangement = Arrangement.spacedBy(spacing.x6),
    ) {
        item(key = "providers") {
            CloudProvidersSection(content = content, actions = actions)
        }
        item(key = "prompts") {
            CloudPromptSection(
                editor = content.promptEditor,
                saving = content.savingPrompt,
                actions = actions,
            )
        }
    }
}

/** 供应商分组：一张白卡 + 组内行 + 底部「新增供应商」次级按钮。 */
@Composable
private fun CloudProvidersSection(
    content: CloudSettingsUiState.Content,
    actions: CloudSettingsActions,
) {
    val spacing = LocalSpacing.current
    Column(verticalArrangement = Arrangement.spacedBy(spacing.x3)) {
        SectionCard(title = stringResource(R.string.cloud_section_providers)) {
            if (content.profiles.isEmpty()) {
                EmptyState(
                    title = stringResource(R.string.cloud_providers_empty_title),
                    description = stringResource(R.string.cloud_providers_empty_description),
                    actionLabel = stringResource(R.string.cloud_providers_empty_action),
                    onAction = actions.onStartCreate,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = spacing.x5),
                )
            } else {
                content.profiles.forEachIndexed { index, profile ->
                    if (index > 0) SectionDivider()
                    CloudProfileRow(
                        profile = profile,
                        isActive = profile.id == content.activeProfileId,
                        keySaved = content.keyStatus[profile.id] == true,
                        onClick = { actions.onStartEdit(profile) },
                    )
                }
            }
        }
        if (content.profiles.isNotEmpty()) {
            SecondaryButton(
                text = stringResource(R.string.cloud_action_add_profile),
                onClick = actions.onStartCreate,
                fillMaxWidth = true,
            )
        }
    }
}

/** 供应商行：名称 + 「协议 · 模型」+ 右侧状态 chip（当前 / Key 状态）。 */
@Composable
private fun CloudProfileRow(
    profile: CloudProviderProfile,
    isActive: Boolean,
    keySaved: Boolean,
    onClick: () -> Unit,
) {
    val spacing = LocalSpacing.current
    CloudSettingsRow(
        icon = Icons.Outlined.Settings,
        label = profile.name,
        secondary = stringResource(
            R.string.cloud_profile_meta,
            profile.protocol.label(),
            profile.model,
        ),
        onClick = onClick,
        trailing = {
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(spacing.x1),
            ) {
                if (isActive) {
                    StatusChip(
                        label = stringResource(R.string.cloud_chip_active),
                        tone = StatusTone.Positive,
                    )
                }
                StatusChip(
                    label = stringResource(
                        if (keySaved) R.string.cloud_chip_key_saved else R.string.cloud_chip_key_missing,
                    ),
                    tone = if (keySaved) StatusTone.Positive else StatusTone.Warning,
                )
            }
        },
    )
}
