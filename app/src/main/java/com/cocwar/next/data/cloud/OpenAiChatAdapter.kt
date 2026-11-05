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
 * OpenAI Chat Completions 适配器（`/chat/completions`，DeepSeek / Qwen / 多数中转）。
 *
 * 请求要点：
 * - `messages[0].content` 是数组：`text` 段 + 每张图一个 `image_url`（data URI）；
 * - `temperature` 总是发送（配置默认 0.0）；
 * - `max_tokens` 仅在 profile 填了才发送；
 * - `reasoning_effort` 仅在 `profile.effort` 非空时发送（空 = 用模型默认）。
 */
internal object OpenAiChatAdapter : CloudProtocolAdapter {

    override val protocol: CloudProtocol = CloudProtocol.OPENAI_CHAT

    override fun headers(apiKey: String): Map<String, String> = bearerHeaders(apiKey)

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
                        put("type", "image_url")
                        put(
                            "image_url",
                            buildJsonObject { put("url", CloudMedia.dataUri(image)) },
                        )
                    },
                )
            }
        }
        val body = buildJsonObject {
            put("model", profile.model)
            put("temperature", profile.temperature)
            put("messages", JsonArray(listOf(buildJsonObject {
                put("role", "user")
                put("content", content)
            })))
            profile.maxTokens?.let { put("max_tokens", it) }
            profile.effort?.takeIf { it.isNotBlank() }?.let { put("reasoning_effort", it) }
        }
        return body.toString().toByteArray(Charsets.UTF_8)
    }

    override fun parseMessage(body: String): ParsedCloudMessage? {
        val root = CloudJson.parseObjectOrNull(body) ?: return null
        val firstChoice = root.array("choices")?.firstOrNull() as? JsonObject ?: return null
        val message = firstChoice.obj("message") ?: return null
        val text = message.string("content")
            ?: (message.array("content")?.mapNotNull { (it as? JsonObject)?.string("text") }?.joinToString(""))
        if (text.isNullOrBlank()) return null
        val usage = root.obj("usage")
        return ParsedCloudMessage(
            text = text,
            promptTokens = usage?.int("prompt_tokens"),
            completionTokens = usage?.int("completion_tokens"),
            totalTokens = usage?.int("total_tokens"),
        )
    }
}
