package com.cocwar.next.feature.cloudsettings

import com.cocwar.next.domain.cloud.CloudError
import com.cocwar.next.domain.cloud.CloudModelInfo
import com.cocwar.next.domain.cloud.CloudProbeInfo
import com.cocwar.next.domain.cloud.CloudPromptSettings
import com.cocwar.next.domain.cloud.CloudProtocol
import com.cocwar.next.domain.cloud.CloudProviderProfile

/** 云端 OCR 设置页状态（M4 设置页）。 */
sealed interface CloudSettingsUiState {

    data object Loading : CloudSettingsUiState

    data class Failed(val message: String?) : CloudSettingsUiState

    data class Content(
        val profiles: List<CloudProviderProfile>,
        val activeProfileId: String?,
        /** 每个 profile 是否已保存过 Key（只读，用于列表展示）。 */
        val keyStatus: Map<String, Boolean>,
        /** 非 null = 正在编辑某个供应商（新增或修改）。 */
        val editor: ProfileEditor?,
        val promptEditor: PromptEditor,
        /** 非 null = 删除确认弹层。 */
        val deleteConfirm: CloudProviderProfile?,
        val savingProfile: Boolean,
        val savingPrompt: Boolean,
        val modelDiscovery: ModelDiscoveryState,
        val probe: ProbeState,
    ) : CloudSettingsUiState
}

/**
 * 提示词编辑草稿。
 *
 * 不直接持有 [CloudPromptSettings]：该模型要求两段提示词非空，而用户编辑时可能清空输入；
 * 保存时再通过 [toSettings] 校验并构造领域模型。
 */
data class PromptEditor(
    val warPrompt: String,
    val rosterPrompt: String,
    val includeRoster: Boolean,
    val appendOutputContract: Boolean,
    val autoCrop: Boolean,
) {
    /** 非空校验通过才返回可持久化模型；否则 null（由 UI 提示不能为空）。 */
    fun toSettings(): CloudPromptSettings? {
        if (warPrompt.isBlank() || rosterPrompt.isBlank()) return null
        return CloudPromptSettings(
            warPrompt = warPrompt,
            rosterPrompt = rosterPrompt,
            includeRoster = includeRoster,
            appendOutputContract = appendOutputContract,
            autoCrop = autoCrop,
        )
    }

    companion object {
        fun from(settings: CloudPromptSettings): PromptEditor = PromptEditor(
            warPrompt = settings.warPrompt,
            rosterPrompt = settings.rosterPrompt,
            includeRoster = settings.includeRoster,
            appendOutputContract = settings.appendOutputContract,
            autoCrop = settings.autoCrop,
        )
    }
}

/** 供应商编辑草稿与派生状态。API Key 明文只存在于 [apiKeyInput]，保存后立即清空。 */
data class ProfileEditor(
    val id: String,
    val isNew: Boolean,
    val draft: ProfileDraft,
    /** 是否已保存过 Key（只读；不提供读回）。 */
    val hasApiKey: Boolean,
    val apiKeyInput: String = "",
    val effortOptions: EffortOptions = EffortOptions.Available(emptyList(), declaredByModel = false),
    val validation: ProfileValidation = ProfileValidation(),
    val error: CloudSettingsError? = null,
)

/** 表单草稿：数字/数组字段用字符串承载，便于编辑与逐项校验。 */
data class ProfileDraft(
    val id: String,
    val name: String,
    val protocol: CloudProtocol,
    val baseUrl: String,
    val model: String,
    /** null = 默认（不发送思考强度字段）。 */
    val effort: String? = null,
    val useCustomEffort: Boolean = false,
    val customEffort: String = "",
    val maxTokens: String = "",
    val temperature: String = "0.0",
    val imageMaxSide: String = "1400",
    val imageQuality: String = "84",
)

/** 逐字段校验结果；全部 false 才允许保存。 */
data class ProfileValidation(
    val nameError: Boolean = false,
    val baseUrlError: Boolean = false,
    val modelError: Boolean = false,
    val maxTokensError: Boolean = false,
    val temperatureError: Boolean = false,
    val imageMaxSideError: Boolean = false,
    val imageQualityError: Boolean = false,
) {
    val isValid: Boolean
        get() = !nameError && !baseUrlError && !modelError && !maxTokensError &&
            !temperatureError && !imageMaxSideError && !imageQualityError
}

/**
 * 思考强度可选值来源（任务 b 方案）：
 * - 模型声明了 effortLevels ⇒ 只展示声明值 + 自定义；
 * - 接口未声明 ⇒ 展示常用级别 + 自定义，并提示「未声明，可手动尝试」；
 * - Anthropic ⇒ 隐藏（当前不支持 thinking effort）。
 */
sealed interface EffortOptions {

    data object HiddenUnsupported : EffortOptions

    data class Available(
        val levels: List<String>,
        val declaredByModel: Boolean,
    ) : EffortOptions
}

/** 模型发现（`/models`）状态。 */
sealed interface ModelDiscoveryState {

    data object Idle : ModelDiscoveryState

    data object Loading : ModelDiscoveryState

    data class Success(val models: List<CloudModelInfo>) : ModelDiscoveryState

    data class Failed(val error: CloudError) : ModelDiscoveryState
}

/** 「测试连接」探测状态。 */
sealed interface ProbeState {

    data object Idle : ProbeState

    data object Loading : ProbeState

    data class Success(val info: CloudProbeInfo) : ProbeState

    data class Failed(val error: CloudError) : ProbeState
}

/** 表单/操作错误（一律不含 API Key 明文）。 */
sealed interface CloudSettingsError {

    data object NameBlank : CloudSettingsError

    data object BaseUrlInvalid : CloudSettingsError

    data object ModelBlank : CloudSettingsError

    data object MaxTokensInvalid : CloudSettingsError

    data object TemperatureInvalid : CloudSettingsError

    data object ImageMaxSideInvalid : CloudSettingsError

    data object ImageQualityInvalid : CloudSettingsError

    /** 已保存 Key 不能读回：获取模型/测试连接前必须输入新 Key。 */
    data object ApiKeyRequired : CloudSettingsError

    data class OperationFailed(val detail: String?) : CloudSettingsError
}

/** ViewModel → 界面的一次性事件。 */
sealed interface CloudSettingsUiEvent {

    data class Message(val message: CloudSettingsMessage) : CloudSettingsUiEvent
}

sealed interface CloudSettingsMessage {

    data class ProfileSaved(val name: String) : CloudSettingsMessage

    data class ProfileDeleted(val name: String) : CloudSettingsMessage

    data object PromptSaved : CloudSettingsMessage

    data object ApiKeyRequired : CloudSettingsMessage

    /** 表单还有字段不合法（具体错误由字段内联提示）。 */
    data object FormInvalid : CloudSettingsMessage

    data class OperationFailed(val detail: String?) : CloudSettingsMessage

    data object PromptBlank : CloudSettingsMessage
}
