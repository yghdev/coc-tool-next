package com.cocwar.next.feature.cloudsettings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import com.cocwar.next.R
import com.cocwar.next.core.ui.components.SectionHeader
import com.cocwar.next.core.ui.theme.LocalCocWarColors
import com.cocwar.next.core.ui.theme.LocalSpacing

/**
 * 思考强度 + 高级参数区。
 *
 * 思考强度规则（任务 b 方案）：
 * - 模型声明了 effortLevels ⇒ 只展示声明值 + 「自定义」；
 * - 接口未声明 ⇒ 展示「默认/none/low/medium/high/max/自定义」并提示可手动尝试；
 * - Anthropic 协议隐藏并说明暂不支持。
 */
@Composable
internal fun CloudAdvancedSection(
    draft: ProfileDraft,
    editor: ProfileEditor,
    actions: CloudSettingsActions,
    modifier: Modifier = Modifier,
) {
    val colors = LocalCocWarColors.current
    val spacing = LocalSpacing.current
    val validation = editor.validation

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(spacing.x3),
    ) {
        EffortSection(
            draft = draft,
            options = editor.effortOptions,
            actions = actions,
        )
        SectionHeader(title = stringResource(R.string.cloud_section_advanced))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(spacing.x2),
        ) {
            CloudFormField(
                value = draft.maxTokens,
                onValueChange = actions.onMaxTokensChange,
                label = stringResource(R.string.cloud_field_max_tokens),
                placeholder = stringResource(R.string.cloud_max_tokens_hint),
                supportingText = if (validation.maxTokensError) {
                    stringResource(R.string.cloud_error_max_tokens)
                } else {
                    null
                },
                isError = validation.maxTokensError,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f),
            )
            CloudFormField(
                value = draft.temperature,
                onValueChange = actions.onTemperatureChange,
                label = stringResource(R.string.cloud_field_temperature),
                supportingText = if (validation.temperatureError) {
                    stringResource(R.string.cloud_error_temperature)
                } else {
                    null
                },
                isError = validation.temperatureError,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.weight(1f),
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(spacing.x2),
        ) {
            CloudFormField(
                value = draft.imageMaxSide,
                onValueChange = actions.onImageMaxSideChange,
                label = stringResource(R.string.cloud_field_image_max_side),
                supportingText = if (validation.imageMaxSideError) {
                    stringResource(R.string.cloud_error_image_side)
                } else {
                    null
                },
                isError = validation.imageMaxSideError,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f),
            )
            CloudFormField(
                value = draft.imageQuality,
                onValueChange = actions.onImageQualityChange,
                label = stringResource(R.string.cloud_field_image_quality),
                supportingText = if (validation.imageQualityError) {
                    stringResource(R.string.cloud_error_image_quality)
                } else {
                    null
                },
                isError = validation.imageQualityError,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f),
            )
        }
        if (editor.error != null) {
            Text(
                text = editor.error.localizedMessage(),
                style = MaterialTheme.typography.bodySmall,
                color = colors.error,
            )
        }
    }
}

@Composable
private fun EffortSection(
    draft: ProfileDraft,
    options: EffortOptions,
    actions: CloudSettingsActions,
) {
    val colors = LocalCocWarColors.current

    when (options) {
        EffortOptions.HiddenUnsupported -> {
            Text(
                text = stringResource(R.string.cloud_section_effort),
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text = stringResource(R.string.cloud_effort_anthropic_unsupported),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
            )
        }

        is EffortOptions.Available -> {
            val defaultLabel = stringResource(R.string.cloud_effort_default)
            val customLabel = stringResource(R.string.cloud_effort_custom)
            val labels = listOf(defaultLabel) + options.levels + listOf(customLabel)
            val selectedLabel = when {
                draft.useCustomEffort -> customLabel
                draft.effort == null -> defaultLabel
                else -> draft.effort.orEmpty()
            }
            CloudDropdown(
                label = stringResource(R.string.cloud_section_effort),
                selectedText = selectedLabel,
                options = labels,
                onSelect = { index ->
                    when {
                        index == 0 -> actions.onSelectEffort(null)
                        index == labels.lastIndex -> actions.onSelectCustomEffort()
                        else -> actions.onSelectEffort(options.levels[index - 1])
                    }
                },
            )
            if (!options.declaredByModel) {
                Text(
                    text = stringResource(R.string.cloud_effort_fallback_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                )
            }
            if (draft.useCustomEffort) {
                CloudFormField(
                    value = draft.customEffort,
                    onValueChange = actions.onCustomEffortChange,
                    label = stringResource(R.string.cloud_effort_custom_label),
                )
            }
        }
    }
}

/** 表单错误的本地化文案（只用于内联展示；不含任何 Key 信息）。 */
@Composable
internal fun CloudSettingsError.localizedMessage(): String = when (this) {
    CloudSettingsError.NameBlank -> stringResource(R.string.cloud_error_name_blank)
    CloudSettingsError.BaseUrlInvalid -> stringResource(R.string.cloud_error_base_url)
    CloudSettingsError.ModelBlank -> stringResource(R.string.cloud_error_model_blank)
    CloudSettingsError.MaxTokensInvalid -> stringResource(R.string.cloud_error_max_tokens)
    CloudSettingsError.TemperatureInvalid -> stringResource(R.string.cloud_error_temperature)
    CloudSettingsError.ImageMaxSideInvalid -> stringResource(R.string.cloud_error_image_side)
    CloudSettingsError.ImageQualityInvalid -> stringResource(R.string.cloud_error_image_quality)
    CloudSettingsError.ApiKeyRequired -> stringResource(R.string.cloud_error_api_key_required)
    is CloudSettingsError.OperationFailed -> detail
        ?.takeIf { it.isNotBlank() }
        ?.let { stringResource(R.string.cloud_snackbar_operation_failed, it) }
        ?: stringResource(R.string.cloud_snackbar_operation_failed_generic)
}
