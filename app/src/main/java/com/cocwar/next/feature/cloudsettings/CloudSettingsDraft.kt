package com.cocwar.next.feature.cloudsettings

import com.cocwar.next.domain.cloud.CloudModelInfo
import com.cocwar.next.domain.cloud.CloudProtocol
import com.cocwar.next.domain.cloud.CloudProviderProfile

/** 接口未声明思考强度时的常用级别（任务 b 方案；不含「默认/自定义」，两者由 UI 单独提供）。 */
internal val COMMON_EFFORT_LEVELS: List<String> = listOf("none", "low", "medium", "high", "max")

internal fun defaultProfileDraft(id: String): ProfileDraft = ProfileDraft(
    id = id,
    name = "",
    protocol = CloudProtocol.OPENAI_CHAT,
    baseUrl = "",
    model = "",
    effort = null,
    useCustomEffort = false,
    customEffort = "",
    maxTokens = "",
    temperature = "0.0",
    imageMaxSide = "1400",
    imageQuality = "84",
)

/**
 * 已保存供应商 → 编辑草稿。
 *
 * 历史 effort 若不在常用级别里（多半来自模型声明或旧版本自定义），
 * 转入「自定义」输入，避免打开编辑就丢掉值。
 */
internal fun profileDraftOf(profile: CloudProviderProfile): ProfileDraft {
    val effortIsCustom = profile.effort != null && profile.effort !in COMMON_EFFORT_LEVELS
    return ProfileDraft(
        id = profile.id,
        name = profile.name,
        protocol = profile.protocol,
        baseUrl = profile.baseUrl,
        model = profile.model,
        effort = if (effortIsCustom) null else profile.effort,
        useCustomEffort = effortIsCustom,
        customEffort = if (effortIsCustom) profile.effort.orEmpty() else "",
        maxTokens = profile.maxTokens?.toString().orEmpty(),
        temperature = profile.temperature.toString(),
        imageMaxSide = profile.imageMaxSide.toString(),
        imageQuality = profile.imageQuality.toString(),
    )
}

/** 思考强度选项：优先模型声明；无声明按常用级别兜底；Anthropic 隐藏。 */
internal fun effortOptionsFor(
    protocol: CloudProtocol,
    modelInfo: CloudModelInfo?,
): EffortOptions {
    if (protocol == CloudProtocol.ANTHROPIC_MESSAGES) {
        return EffortOptions.HiddenUnsupported
    }
    val declared = modelInfo?.effortLevels.orEmpty()
    return if (declared.isEmpty()) {
        EffortOptions.Available(levels = COMMON_EFFORT_LEVELS, declaredByModel = false)
    } else {
        EffortOptions.Available(levels = declared, declaredByModel = true)
    }
}

/** 保存时实际写入 profile.effort 的值；Anthropic 固定 null。 */
internal fun effectiveEffort(draft: ProfileDraft): String? = when {
    draft.protocol == CloudProtocol.ANTHROPIC_MESSAGES -> null
    draft.useCustomEffort -> draft.customEffort.trim().ifEmpty { null }
    else -> draft.effort
}

/** 逐字段校验（保存按钮是否可用）。 */
internal fun validateProfileDraft(draft: ProfileDraft): ProfileValidation = ProfileValidation(
    nameError = draft.name.isBlank(),
    baseUrlError = !isHttpUrl(draft.baseUrl),
    modelError = draft.model.isBlank(),
    maxTokensError = draft.maxTokens.isNotBlank() &&
        (draft.maxTokens.trim().toIntOrNull()?.takeIf { it > 0 } == null),
    temperatureError = draft.temperature.trim().toDoubleOrNull()?.let { it in 0.0..2.0 } != true,
    imageMaxSideError = draft.imageMaxSide.trim().toIntOrNull()?.let { it in 512..4096 } != true,
    imageQualityError = draft.imageQuality.trim().toIntOrNull()?.let { it in 30..100 } != true,
)

/** 校验通过后构造可持久化的 profile；不通过返回 null。 */
internal fun buildProfile(draft: ProfileDraft): CloudProviderProfile? {
    if (!validateProfileDraft(draft).isValid) return null
    return CloudProviderProfile(
        id = draft.id,
        name = draft.name.trim(),
        protocol = draft.protocol,
        baseUrl = draft.baseUrl.trim(),
        model = draft.model.trim(),
        effort = effectiveEffort(draft),
        maxTokens = draft.maxTokens.trim().toIntOrNull()?.takeIf { it > 0 },
        temperature = draft.temperature.trim().toDouble(),
        imageMaxSide = draft.imageMaxSide.trim().toInt(),
        imageQuality = draft.imageQuality.trim().toInt(),
    )
}

/**
 * 获取模型/探测用的请求 profile：不要求模型名（第一次配置时用户还不知道）；
 * 数字字段做安全兜底，避免因为还没填完就完全无法拉模型列表。
 */
internal fun buildClientProfile(draft: ProfileDraft): CloudProviderProfile? {
    if (!isHttpUrl(draft.baseUrl)) return null
    return CloudProviderProfile(
        id = draft.id,
        name = draft.name.trim().ifEmpty { "未命名供应商" },
        protocol = draft.protocol,
        baseUrl = draft.baseUrl.trim(),
        model = draft.model.trim().ifEmpty { "unset" },
        effort = effectiveEffort(draft),
        maxTokens = draft.maxTokens.trim().toIntOrNull()?.takeIf { it > 0 },
        temperature = draft.temperature.trim().toDoubleOrNull()?.coerceIn(0.0, 2.0) ?: 0.0,
        imageMaxSide = draft.imageMaxSide.trim().toIntOrNull()?.coerceIn(512, 4096) ?: 1400,
        imageQuality = draft.imageQuality.trim().toIntOrNull()?.coerceIn(30, 100) ?: 84,
    )
}

/** 模型发现结果里按当前草稿模型找能力声明。 */
internal fun selectedModelInfo(
    models: List<CloudModelInfo>,
    modelId: String,
): CloudModelInfo? = models.firstOrNull { it.id == modelId }

private fun isHttpUrl(value: String): Boolean {
    val trimmed = value.trim()
    return trimmed.startsWith("https://") || trimmed.startsWith("http://")
}
