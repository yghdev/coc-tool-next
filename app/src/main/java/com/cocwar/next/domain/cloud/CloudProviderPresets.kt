package com.cocwar.next.domain.cloud

/**
 * 预置服务商（PRD FR-9.x 云端配置）。
 *
 * 目的：Base URL / 协议 / 默认模型都是**固定已知**的东西，让用户手填又慢又容易错
 * （多一个斜杠、少个 `/v1` 就 404）。这里把它们预置好，用户只需选服务商 + 填自己的 Key。
 *
 * 放在 domain：纯数据、无 Android 依赖，可被单测穷举校验 URL/协议是否合法。
 */
data class CloudProviderPreset(
    val id: String,
    val name: String,
    val protocol: CloudProtocol,
    val baseUrl: String,
    val model: String,
) {
    init {
        require(id.isNotBlank()) { "预置 id 不能为空" }
        require(name.isNotBlank()) { "预置名称不能为空" }
        require(baseUrl.startsWith("https://")) { "预置 Base URL 必须是 https：$baseUrl" }
        require(model.isNotBlank()) { "预置模型不能为空" }
    }
}

object CloudProviderPresets {

    /** DeepSeek：OpenAI Chat 兼容，`reasoning_effort=none` 时最快且最准（M4 实测）。 */
    val DEEPSEEK = CloudProviderPreset(
        id = "deepseek",
        name = "DeepSeek",
        protocol = CloudProtocol.OPENAI_CHAT,
        baseUrl = "https://api.deepseek.com/v1",
        model = "deepseek-chat",
    )

    /** 阿里云百炼（千问）：OpenAI 兼容模式。 */
    val QWEN = CloudProviderPreset(
        id = "qwen",
        name = "通义千问（百炼）",
        protocol = CloudProtocol.OPENAI_CHAT,
        baseUrl = "https://dashscope.aliyuncs.com/compatible-mode/v1",
        model = "qwen-vl-max",
    )

    /** OpenAI 官方。 */
    val OPENAI = CloudProviderPreset(
        id = "openai",
        name = "OpenAI",
        protocol = CloudProtocol.OPENAI_CHAT,
        baseUrl = "https://api.openai.com/v1",
        model = "gpt-4o-mini",
    )

    /** Anthropic 官方：走 Messages 协议，与上面三家的 OpenAI 兼容格式不同。 */
    val ANTHROPIC = CloudProviderPreset(
        id = "anthropic",
        name = "Anthropic Claude",
        protocol = CloudProtocol.ANTHROPIC_MESSAGES,
        baseUrl = "https://api.anthropic.com/v1",
        model = "claude-sonnet-4-20250514",
    )

    /** 展示顺序：先国内可直连的两家，再官方两家。 */
    val ALL: List<CloudProviderPreset> = listOf(DEEPSEEK, QWEN, OPENAI, ANTHROPIC)
}
