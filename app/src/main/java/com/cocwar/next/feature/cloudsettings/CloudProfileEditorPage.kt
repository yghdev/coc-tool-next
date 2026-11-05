package com.cocwar.next.feature.cloudsettings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import com.cocwar.next.R
import com.cocwar.next.core.ui.components.LoadingState
import com.cocwar.next.core.ui.components.PrimaryButton
import com.cocwar.next.core.ui.components.SecondaryButton
import com.cocwar.next.core.ui.components.SectionHeader
import com.cocwar.next.core.ui.theme.LocalCocWarColors
import com.cocwar.next.core.ui.theme.LocalCocWarSizes
import com.cocwar.next.core.ui.theme.LocalSpacing
import com.cocwar.next.domain.cloud.CloudProtocol
import androidx.compose.material3.OutlinedButton
import androidx.compose.foundation.layout.FlowRow
import com.cocwar.next.domain.cloud.CloudProviderPresets
import com.cocwar.next.domain.cloud.CloudProviderPreset

/**
 * 供应商编辑表单（新增/修改共用）。
 *
 * - 协议/模型/思考强度都是可手输或下拉；
 * - 「获取模型」「测试连接」由 ViewModel 先保存 profile 与 Key，再调 service；
 * - API Key 只写不读：已保存时仅显示提示，输入框默认空。
 */
@Composable
internal fun CloudProfileEditorPage(
    content: CloudSettingsUiState.Content,
    editor: ProfileEditor,
    actions: CloudSettingsActions,
    modifier: Modifier = Modifier,
) {
    val draft = editor.draft
    val validation = editor.validation
    val colors = LocalCocWarColors.current
    val spacing = LocalSpacing.current

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = cloudContentPadding(),
        verticalArrangement = Arrangement.spacedBy(spacing.x4),
    ) {
        item(key = "editor-title") {
            SectionHeader(
                title = stringResource(
                    if (editor.isNew) R.string.cloud_editor_new_title else R.string.cloud_editor_edit_title,
                ),
            )
        }
        if (editor.isNew) {
            item(key = "presets") {
                PresetProviderRow(
                    onPick = { preset ->
                        actions.onNameChange(preset.name)
                        actions.onProtocolChange(preset.protocol)
                        actions.onBaseUrlChange(preset.baseUrl)
                        actions.onModelChange(preset.model)
                    },
                )
            }
        }
        item(key = "basic-header") { SectionHeader(title = stringResource(R.string.cloud_section_basic)) }
        item(key = "name") {
            CloudFormField(
                value = draft.name,
                onValueChange = actions.onNameChange,
                label = stringResource(R.string.cloud_field_name),
                isError = validation.nameError,
                supportingText = if (validation.nameError) {
                    stringResource(R.string.cloud_error_name_blank)
                } else {
                    null
                },
            )
        }
        item(key = "protocol") {
            val labels = CloudProtocol.entries.map { stringResource(it.labelRes()) }
            CloudDropdown(
                label = stringResource(R.string.cloud_field_protocol),
                selectedText = draft.protocol.label(),
                options = labels,
                onSelect = { index -> actions.onProtocolChange(CloudProtocol.entries[index]) },
            )
        }
        item(key = "base-url") {
            CloudFormField(
                value = draft.baseUrl,
                onValueChange = actions.onBaseUrlChange,
                label = stringResource(R.string.cloud_field_base_url),
                placeholder = baseUrlHint(draft.protocol),
                isError = validation.baseUrlError,
                supportingText = if (validation.baseUrlError) {
                    stringResource(R.string.cloud_error_base_url)
                } else {
                    baseUrlHint(draft.protocol)
                },
            )
        }
        item(key = "model") {
            CloudFormField(
                value = draft.model,
                onValueChange = actions.onModelChange,
                label = stringResource(R.string.cloud_field_model),
                placeholder = stringResource(R.string.cloud_model_placeholder),
                isError = validation.modelError,
                supportingText = if (validation.modelError) {
                    stringResource(R.string.cloud_error_model_blank)
                } else {
                    null
                },
            )
        }
        item(key = "model-discovery") {
            Column(verticalArrangement = Arrangement.spacedBy(spacing.x2)) {
                SecondaryButton(
                    text = stringResource(R.string.cloud_action_fetch_models),
                    onClick = actions.onFetchModels,
                    fillMaxWidth = true,
                )
                ModelDiscoveryBlock(
                    discovery = content.modelDiscovery,
                    draft = draft,
                    actions = actions,
                )
            }
        }
        item(key = "api-key") {
            Column(verticalArrangement = Arrangement.spacedBy(spacing.x1)) {
                CloudFormField(
                    value = editor.apiKeyInput,
                    onValueChange = actions.onApiKeyInputChange,
                    label = stringResource(R.string.cloud_field_api_key),
                    supportingText = stringResource(
                        if (editor.hasApiKey) R.string.cloud_key_saved_hint else R.string.cloud_key_new_hint,
                    ),
                    visualTransformation = PasswordVisualTransformation(),
                )
            }
        }
        item(key = "probe") {
            Column(verticalArrangement = Arrangement.spacedBy(spacing.x2)) {
                SecondaryButton(
                    text = stringResource(R.string.cloud_action_probe),
                    onClick = actions.onProbe,
                    fillMaxWidth = true,
                )
                ProbeStatusBlock(probe = content.probe)
            }
        }
        item(key = "advanced") {
            CloudAdvancedSection(
                draft = draft,
                editor = editor,
                actions = actions,
            )
        }
        item(key = "actions") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(spacing.x2),
            ) {
                SecondaryButton(
                    text = stringResource(R.string.cloud_action_cancel),
                    onClick = actions.onDismissEditor,
                    modifier = Modifier.weight(1f),
                )
                PrimaryButton(
                    text = stringResource(R.string.cloud_action_save_profile),
                    onClick = actions.onSaveProfile,
                    loading = content.savingProfile,
                    enabled = validation.isValid && !content.savingProfile,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        item(key = "error") {
            if (editor.error != null) {
                Text(
                    text = editor.error.localizedMessage(),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.error,
                )
            }
        }
    }
}

@Composable
private fun ModelDiscoveryBlock(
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
                    color = colors.textSecondary,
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

@Composable
private fun ProbeStatusBlock(probe: ProbeState) {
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
                    color = colors.textSecondary,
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

@Composable
private fun baseUrlHint(protocol: CloudProtocol): String = stringResource(
    when (protocol) {
        CloudProtocol.OPENAI_CHAT -> R.string.cloud_base_url_hint_deepseek
        CloudProtocol.OPENAI_RESPONSES -> R.string.cloud_base_url_hint_openai
        CloudProtocol.ANTHROPIC_MESSAGES -> R.string.cloud_base_url_hint_anthropic
    },
)

/**
 * 预置服务商选择行。
 *
 * 只在新配置时出现：编辑已有配置时用户已经填好了，再放一排按钮反而容易误触覆盖。
 */
@Composable
private fun PresetProviderRow(onPick: (CloudProviderPreset) -> Unit) {
    val spacing = LocalSpacing.current
    Column(verticalArrangement = Arrangement.spacedBy(spacing.x2)) {
        Text(
            text = stringResource(R.string.cloud_preset_title),
            style = MaterialTheme.typography.bodyLarge,
        )
        Text(
            text = stringResource(R.string.cloud_preset_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(spacing.x2)) {
            CloudProviderPresets.ALL.forEach { preset ->
                OutlinedButton(onClick = { onPick(preset) }) {
                    Text(text = preset.name)
                }
            }
        }
    }
}
