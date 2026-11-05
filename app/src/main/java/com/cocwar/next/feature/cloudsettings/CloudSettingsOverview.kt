package com.cocwar.next.feature.cloudsettings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import com.cocwar.next.R
import com.cocwar.next.core.ui.components.EmptyState
import com.cocwar.next.core.ui.components.SecondaryButton
import com.cocwar.next.core.ui.components.SectionHeader
import com.cocwar.next.core.ui.components.StatusChip
import com.cocwar.next.core.ui.components.StatusTone
import com.cocwar.next.core.ui.theme.LocalCocWarColors
import com.cocwar.next.core.ui.theme.LocalCocWarShapes
import com.cocwar.next.core.ui.theme.LocalCocWarSizes
import com.cocwar.next.core.ui.theme.LocalSpacing
import com.cocwar.next.domain.cloud.CloudProviderProfile

/**
 * 设置页总览：供应商列表 + 提示词区（同页纵向滚动）。
 *
 * 列表行展示名称/协议/模型/Key 状态/是否当前；操作只在行内出现，
 * 不在行内直接执行不可逆动作（删除走确认弹层）。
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
        verticalArrangement = Arrangement.spacedBy(spacing.x4),
    ) {
        item(key = "providers-header") {
            SectionHeader(title = stringResource(R.string.cloud_section_providers))
        }
        if (content.profiles.isEmpty()) {
            item(key = "providers-empty") {
                EmptyState(
                    title = stringResource(R.string.cloud_providers_empty_title),
                    description = stringResource(R.string.cloud_providers_empty_description),
                    actionLabel = stringResource(R.string.cloud_providers_empty_action),
                    onAction = actions.onStartCreate,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        } else {
            items(items = content.profiles, key = { it.id }) { profile ->
                CloudProfileCard(
                    profile = profile,
                    isActive = profile.id == content.activeProfileId,
                    keySaved = content.keyStatus[profile.id] == true,
                    actions = actions,
                )
            }
            item(key = "providers-add") {
                SecondaryButton(
                    text = stringResource(R.string.cloud_action_add_profile),
                    onClick = actions.onStartCreate,
                    fillMaxWidth = true,
                )
            }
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

@Composable
private fun CloudProfileCard(
    profile: CloudProviderProfile,
    isActive: Boolean,
    keySaved: Boolean,
    actions: CloudSettingsActions,
) {
    val colors = LocalCocWarColors.current
    val shapes = LocalCocWarShapes.current
    val sizes = LocalCocWarSizes.current
    val spacing = LocalSpacing.current

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = shapes.card,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(sizes.borderWidth, colors.border),
    ) {
        Column(
            modifier = Modifier.padding(spacing.x3),
            verticalArrangement = Arrangement.spacedBy(spacing.x2),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(spacing.x2),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = profile.name,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = stringResource(
                            R.string.cloud_profile_meta,
                            profile.protocol.label(),
                            profile.model,
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (isActive) {
                    StatusChip(
                        label = stringResource(R.string.cloud_chip_active),
                        tone = StatusTone.Positive,
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(spacing.x2)) {
                StatusChip(
                    label = stringResource(
                        if (keySaved) R.string.cloud_chip_key_saved else R.string.cloud_chip_key_missing,
                    ),
                    tone = if (keySaved) StatusTone.Positive else StatusTone.Warning,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(spacing.x1)) {
                TextButton(onClick = { actions.onStartEdit(profile) }) {
                    Text(stringResource(R.string.cloud_action_edit))
                }
                TextButton(
                    onClick = { actions.onRequestDelete(profile) },
                    colors = ButtonDefaults.textButtonColors(contentColor = colors.error),
                ) {
                    Text(stringResource(R.string.cloud_action_delete))
                }
                if (!isActive) {
                    Spacer(modifier = Modifier.weight(1f))
                    TextButton(onClick = { actions.onSetActive(profile.id) }) {
                        Text(stringResource(R.string.cloud_action_set_active))
                    }
                }
            }
        }
    }
}
