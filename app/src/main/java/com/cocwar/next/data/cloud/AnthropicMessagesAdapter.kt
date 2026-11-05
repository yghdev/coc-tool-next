package com.cocwar.next.data.cloud

import com.cocwar.next.domain.cloud.CloudImage
import com.cocwar.next.domain.cloud.CloudProtocol
import com.cocwar.next.domain.cloud.CloudProviderProfile
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * Anthropic Messages 适配器（`/v1/messages`）。
 *
 * 差异要点：
 * - 认证头是 `x-api-key` + 固定 `anthropic-version: 2023-06-01`；
 * - `max_tokens` **必填**：profile 未填时默认 4096；
 * - 图片是 base64 块：`{"type":"image","source":{"type":"base64","media_type":...,"data":...}}`；
 * - **第一版不支持 thinking**：profile.effort 一律忽略（不发送 thinking/effort 字段）；
 * - 返回文本在 `content[].text`（拼接）。
 */
internal object AnthropicMessagesAdapter : CloudProtocolAdapter {

    override val protocol: CloudProtocol = CloudProtocol.ANTHROPIC_MESSAGES

    /** 未配置 maxTokens 时的默认值（Anthropic 协议要求必填）。 */
    const val DEFAULT_MAX_TOKENS: Int = 4096

    override fun headers(apiKey: String): Map<String, String> = mapOf(
        "x-api-key" to apiKey,
        "anthropic-version" to ANTHROPIC_VERSION,
        JSON_CONTENT_TYPE_HEADER,
    )

    override fun requestBody(
        profile: CloudProviderProfile,
        prompt: String,
        images: List<CloudImage>,
    ): ByteArray {
        val content = buildJsonArray {
            add(buildJsonObject { put("type", "text"); put("text", prompt) })
            images.forEach { image ->
                add(
                    buildJsonObject {
                        put("type", "image")
                        put(
                            "source",
                            buildJsonObject {
                                put("type", "base64")
                                put("media_type", image.mimeType)
                                put("data", CloudMedia.base64(image.bytes))
                            },
                        )
                    },
                )
            }
        }
        val body = buildJsonObject {
            put("model", profile.model)
            put("max_tokens", profile.maxTokens ?: DEFAULT_MAX_TOKENS)
            put("temperature", profile.temperature)
            put("messages", JsonArray(listOf(buildJsonObject {
                put("role", "user")
                put("content", content)
            })))
            // 第一版不支持 thinking：profile.effort 被有意忽略。
        }
        return body.toString().toByteArray(Charsets.UTF_8)
    }

    override fun parseMessage(body: String): ParsedCloudMessage? {
        val root = CloudJson.parseObjectOrNull(body) ?: return null
        val text = root.array("content")
            ?.filterIsInstance<JsonObject>()
            ?.mapNotNull { item -> item.string("text") }
            ?.joinToString("")
            ?.takeIf { it.isNotBlank() }
            ?: return null
        val usage = root.obj("usage")
        return ParsedCloudMessage(
            text = text,
            promptTokens = usage?.int("input_tokens"),
            completionTokens = usage?.int("output_tokens"),
            totalTokens = usage?.int("input_tokens")?.let { input ->
                usage.int("output_tokens")?.let { output -> input + output }
            },
        )
    }

    private const val ANTHROPIC_VERSION: String = "2023-06-01"
}
