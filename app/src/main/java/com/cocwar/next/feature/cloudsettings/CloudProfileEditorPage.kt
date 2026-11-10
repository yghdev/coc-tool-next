package com.cocwar.next.feature.cloudsettings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import com.cocwar.next.R
import com.cocwar.next.core.ui.components.PrimaryButton
import com.cocwar.next.core.ui.components.SecondaryButton
import com.cocwar.next.core.ui.components.SectionCard
import com.cocwar.next.core.ui.components.SectionDivider
import com.cocwar.next.core.ui.components.SectionHeader
import com.cocwar.next.core.ui.theme.LocalCocWarColors
import com.cocwar.next.core.ui.theme.LocalSpacing
import com.cocwar.next.domain.cloud.CloudProtocol

/**
 * 供应商编辑表单（新增/修改共用）。
 *
 * v2.0 表单结构：每组一张 `SectionCard`，字段「标签在上、输入框在下」，
 * 校验错误贴着字段（error 色 + bodySmall），**不用弹窗报错**；
 * 保存/取消固定在页面底部操作条，长表单也不用滚到最底才找得到主操作。
 *
 * 行为保持 M4 原样：协议/模型/思考强度可手输或下拉；「获取模型」「测试连接」
 * 由 ViewModel 先保存 profile 与 Key 再调 service；API Key 只写不读。
 */
@Composable
internal fun CloudProfileEditorPage(
    content: CloudSettingsUiState.Content,
    editor: ProfileEditor,
    actions: CloudSettingsActions,
    modifier: Modifier = Modifier,
) {
    val spacing = LocalSpacing.current
    val draft = editor.draft
    val profile = content.profiles.firstOrNull { it.id == editor.id }
    // ApiKeyRequired 是字段级错误，贴到 API Key 输入框下方；其余是操作级错误，顶部整条内联。
    val formError = editor.error?.takeUnless { it is CloudSettingsError.ApiKeyRequired }

    // 操作条是 LazyColumn 的**兄弟节点**（Column + weight），不是 Box 浮层：
    // 200% 字号下按钮会被 heightIn 撑高到 ~64dp，浮层写死预留高度会盖住最后一块字段（LA-03）。
    Column(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentPadding = PaddingValues(
                start = cloudHorizontalPadding(),
                end = cloudHorizontalPadding(),
                top = spacing.x4,
                bottom = spacing.x3,
            ),
            verticalArrangement = Arrangement.spacedBy(spacing.x6),
        ) {
            item(key = "editor-title") {
                SectionHeader(
                    title = stringResource(
                        if (editor.isNew) {
                            R.string.cloud_editor_new_title
                        } else {
                            R.string.cloud_editor_edit_title
                        },
                    ),
                )
            }
            if (formError != null) {
                item(key = "form-error") {
                    Text(
                        text = formError.localizedMessage(),
                        style = MaterialTheme.typography.bodySmall,
                        color = LocalCocWarColors.current.error,
                    )
                }
            }
            if (editor.isNew) {
                item(key = "presets") {
                    CloudPresetSection(
                        onPick = { preset ->
                            actions.onNameChange(preset.name)
                            actions.onProtocolChange(preset.protocol)
                            actions.onBaseUrlChange(preset.baseUrl)
                            actions.onModelChange(preset.model)
                        },
                    )
                }
            }
            item(key = "basic") {
                CloudBasicInfoCard(draft = draft, editor = editor, actions = actions)
            }
            item(key = "credentials") {
                CloudCredentialsCard(content = content, editor = editor, actions = actions)
            }
            item(key = "advanced") {
                CloudAdvancedSection(draft = draft, editor = editor, actions = actions)
            }
            if (profile != null) {
                item(key = "profile-actions") {
                    CloudProfileActionsSection(
                        profile = profile,
                        isActive = profile.id == content.activeProfileId,
                        actions = actions,
                    )
                }
            }
        }

        CloudEditorActionBar(
            saving = content.savingProfile,
            enabled = editor.validation.isValid,
            onCancel = actions.onDismissEditor,
            onSave = actions.onSaveProfile,
        )
    }
}

/** 基本信息：名称 / 协议 / Base URL / 模型。 */
@Composable
private fun CloudBasicInfoCard(
    draft: ProfileDraft,
    editor: ProfileEditor,
    actions: CloudSettingsActions,
) {
    val spacing = LocalSpacing.current
    val validation = editor.validation
    SectionCard(title = stringResource(R.string.cloud_section_basic)) {
        Column(verticalArrangement = Arrangement.spacedBy(spacing.x4)) {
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
            val labels = CloudProtocol.entries.map { stringResource(it.labelRes()) }
            CloudDropdown(
                label = stringResource(R.string.cloud_field_protocol),
                selectedText = draft.protocol.label(),
                options = labels,
                onSelect = { index -> actions.onProtocolChange(CloudProtocol.entries[index]) },
            )
            CloudFormField(
                value = draft.baseUrl,
                onValueChange = actions.onBaseUrlChange,
                label = stringResource(R.string.cloud_field_base_url),
                isError = validation.baseUrlError,
                supportingText = if (validation.baseUrlError) {
                    stringResource(R.string.cloud_error_base_url)
                } else {
                    baseUrlHint(draft.protocol)
                },
            )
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
    }
}

/** 凭证与连接：API Key（只写不读）+ 获取模型 + 测试连接。 */
@Composable
private fun CloudCredentialsCard(
    content: CloudSettingsUiState.Content,
    editor: ProfileEditor,
    actions: CloudSettingsActions,
) {
    val spacing = LocalSpacing.current
    val keyError = editor.error as? CloudSettingsError.ApiKeyRequired
    SectionCard(title = stringResource(R.string.cloud_section_credentials)) {
        Column(verticalArrangement = Arrangement.spacedBy(spacing.x4)) {
            CloudFormField(
                value = editor.apiKeyInput,
                onValueChange = actions.onApiKeyInputChange,
                label = stringResource(R.string.cloud_field_api_key),
                isError = keyError != null,
                supportingText = if (keyError != null) {
                    keyError.localizedMessage()
                } else {
                    stringResource(
                        if (editor.hasApiKey) {
                            R.string.cloud_key_saved_hint
                        } else {
                            R.string.cloud_key_new_hint
                        },
                    )
                },
                visualTransformation = PasswordVisualTransformation(),
            )
            SecondaryButton(
                text = stringResource(R.string.cloud_action_fetch_models),
                onClick = actions.onFetchModels,
                fillMaxWidth = true,
            )
            ModelDiscoveryBlock(
                discovery = content.modelDiscovery,
                draft = editor.draft,
                actions = actions,
            )
            SectionDivider()
            SecondaryButton(
                text = stringResource(R.string.cloud_action_probe),
                onClick = actions.onProbe,
                fillMaxWidth = true,
            )
            ProbeStatusBlock(probe = content.probe)
        }
    }
}

/** Base URL 协议提示：跟着协议切换，作为字段的辅助文案（非错误）。 */
@Composable
private fun baseUrlHint(protocol: CloudProtocol): String = stringResource(
    when (protocol) {
        CloudProtocol.OPENAI_CHAT -> R.string.cloud_base_url_hint_deepseek
        CloudProtocol.OPENAI_RESPONSES -> R.string.cloud_base_url_hint_openai
        CloudProtocol.ANTHROPIC_MESSAGES -> R.string.cloud_base_url_hint_anthropic
    },
)

/** 底部固定操作条：取消 + 保存供应商（主操作唯一）。 */
@Composable
private fun CloudEditorActionBar(
    saving: Boolean,
    enabled: Boolean,
    onCancel: () -> Unit,
    onSave: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = LocalSpacing.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
    ) {
        Column {
            SectionDivider()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        horizontal = cloudHorizontalPadding(),
                        vertical = spacing.x3,
                    ),
                horizontalArrangement = Arrangement.spacedBy(spacing.x2),
            ) {
                SecondaryButton(
                    text = stringResource(R.string.cloud_action_cancel),
                    onClick = onCancel,
                    modifier = Modifier.weight(1f),
                )
                PrimaryButton(
                    text = stringResource(R.string.cloud_action_save_profile),
                    onClick = onSave,
                    loading = saving,
                    enabled = enabled && !saving,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}
