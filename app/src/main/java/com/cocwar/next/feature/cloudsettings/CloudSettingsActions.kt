package com.cocwar.next.feature.cloudsettings

import com.cocwar.next.domain.cloud.CloudProtocol
import com.cocwar.next.domain.cloud.CloudProviderProfile

/**
 * 云端 OCR 设置页的交互回调集合。
 *
 * 用数据类承载而不是把 ViewModel 直接传进无状态内容层：
 * Compose 渲染测试只需覆盖少数回调；生产接线集中在 [CloudOcrSettingsScreen]。
 */
internal data class CloudSettingsActions(
    val onNavigateBack: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val onStartCreate: () -> Unit = {},
    val onStartEdit: (CloudProviderProfile) -> Unit = {},
    val onRequestDelete: (CloudProviderProfile) -> Unit = {},
    val onConfirmDelete: () -> Unit = {},
    val onDismissDelete: () -> Unit = {},
    val onSetActive: (String) -> Unit = {},
    val onDismissEditor: () -> Unit = {},
    val onNameChange: (String) -> Unit = {},
    val onProtocolChange: (CloudProtocol) -> Unit = {},
    val onBaseUrlChange: (String) -> Unit = {},
    val onModelChange: (String) -> Unit = {},
    val onApiKeyInputChange: (String) -> Unit = {},
    val onFetchModels: () -> Unit = {},
    val onProbe: () -> Unit = {},
    val onSelectEffort: (String?) -> Unit = {},
    val onSelectCustomEffort: () -> Unit = {},
    val onCustomEffortChange: (String) -> Unit = {},
    val onMaxTokensChange: (String) -> Unit = {},
    val onTemperatureChange: (String) -> Unit = {},
    val onImageMaxSideChange: (String) -> Unit = {},
    val onImageQualityChange: (String) -> Unit = {},
    val onSaveProfile: () -> Unit = {},
    val onWarPromptChange: (String) -> Unit = {},
    val onRosterPromptChange: (String) -> Unit = {},
    val onIncludeRosterChange: (Boolean) -> Unit = {},
    val onAppendOutputContractChange: (Boolean) -> Unit = {},
    val onAutoCropChange: (Boolean) -> Unit = {},
    val onRestoreDefaultPrompts: () -> Unit = {},
    val onSavePrompts: () -> Unit = {},
)
