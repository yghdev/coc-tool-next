package com.cocwar.next.feature.cloudsettings

import com.cocwar.next.domain.cloud.CloudPromptSettings
import com.cocwar.next.domain.cloud.CloudProviderProfile

/** UI 局部控制状态（弹层/编辑草稿/异步操作），与仓库 Flow 分开管理。 */
internal data class CloudSettingsControls(
    val editor: ProfileEditor? = null,
    /** 非 null = 用户改过提示词但尚未保存；null 时直接展示仓库值。 */
    val promptDraft: PromptEditor? = null,
    val deleteConfirm: CloudProviderProfile? = null,
    val savingProfile: Boolean = false,
    val savingPrompt: Boolean = false,
    val modelDiscovery: ModelDiscoveryState = ModelDiscoveryState.Idle,
    val probe: ProbeState = ProbeState.Idle,
)

/** 组装展示状态：提示词草稿优先于仓库值；其余原样透传。 */
internal fun buildCloudSettingsContent(
    profiles: List<CloudProviderProfile>,
    activeProfileId: String?,
    storedPrompts: CloudPromptSettings,
    keyStatus: Map<String, Boolean>,
    controls: CloudSettingsControls,
): CloudSettingsUiState.Content = CloudSettingsUiState.Content(
    profiles = profiles.sortedBy { it.name.lowercase() },
    activeProfileId = activeProfileId,
    editor = controls.editor,
    promptEditor = controls.promptDraft ?: PromptEditor.from(storedPrompts),
    deleteConfirm = controls.deleteConfirm,
    savingProfile = controls.savingProfile,
    savingPrompt = controls.savingPrompt,
    modelDiscovery = controls.modelDiscovery,
    probe = controls.probe,
    keyStatus = keyStatus,
)

/**
 * 草稿变化后重算校验与思考强度选项（模型声明优先；Anthropic 隐藏）。
 */
internal fun ProfileEditor.withDraft(
    draft: ProfileDraft,
    models: List<com.cocwar.next.domain.cloud.CloudModelInfo>,
): ProfileEditor {
    val info = selectedModelInfo(models, draft.model)
    return copy(
        draft = draft,
        validation = validateProfileDraft(draft),
        effortOptions = effortOptionsFor(draft.protocol, info),
    )
}

/** 保存失败时用第一条具体错误提示用户（字段本身已有内联错误）。 */
internal fun firstDraftError(draft: ProfileDraft): CloudSettingsError? {
    val validation = validateProfileDraft(draft)
    return when {
        validation.nameError -> CloudSettingsError.NameBlank
        validation.baseUrlError -> CloudSettingsError.BaseUrlInvalid
        validation.modelError -> CloudSettingsError.ModelBlank
        validation.maxTokensError -> CloudSettingsError.MaxTokensInvalid
        validation.temperatureError -> CloudSettingsError.TemperatureInvalid
        validation.imageMaxSideError -> CloudSettingsError.ImageMaxSideInvalid
        validation.imageQualityError -> CloudSettingsError.ImageQualityInvalid
        else -> null
    }
}
