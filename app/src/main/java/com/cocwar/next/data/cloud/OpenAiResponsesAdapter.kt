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
 * OpenAI Responses API 适配器（`/responses`）。
 *
 * 与 Chat 的关键差异：
 * - `input[0].content` 用 `input_text` / `input_image`（图片字段是 `image_url` 字符串）；
 * - token 上限字段是 `max_output_tokens`；
 * - 思考强度是 `reasoning.effort`（仅 effort 非空才发送）；
 * - 返回文本可能在顶层 `output_text`，也可能在 `output[].content[].text`。
 */
internal object OpenAiResponsesAdapter : CloudProtocolAdapter {

    override val protocol: CloudProtocol = CloudProtocol.OPENAI_RESPONSES

    override fun headers(apiKey: String): Map<String, String> = bearerHeaders(apiKey)

    override fun requestBody(
        profile: CloudProviderProfile,
        prompt: String,
        images: List<CloudImage>,
    ): ByteArray {
        val content = buildJsonArray {
            add(buildJsonObject { put("type", "input_text"); put("text", prompt) })
            images.forEach { image ->
                add(
                    buildJsonObject {
                        put("type", "input_image")
                        put("image_url", CloudMedia.dataUri(image))
                    },
                )
            }
        }
        val body = buildJsonObject {
            put("model", profile.model)
            put("temperature", profile.temperature)
            put("input", JsonArray(listOf(buildJsonObject {
                put("role", "user")
                put("content", content)
            })))
            profile.maxTokens?.let { put("max_output_tokens", it) }
            profile.effort?.takeIf { it.isNotBlank() }?.let { effort ->
                put("reasoning", buildJsonObject { put("effort", effort) })
            }
        }
        return body.toString().toByteArray(Charsets.UTF_8)
    }

    override fun parseMessage(body: String): ParsedCloudMessage? {
        val root = CloudJson.parseObjectOrNull(body) ?: return null
        val directText: String? = root.string("output_text")?.takeIf { it.isNotBlank() }
        val nestedText: String? = root.array("output")?.let { outputs ->
            val builder = StringBuilder()
            outputs.forEach { element ->
                val output = element as? JsonObject ?: return@forEach
                output.array("content")?.forEach { contentElement ->
                    val content = contentElement as? JsonObject ?: return@forEach
                    content.string("text")?.let { builder.append(it) }
                }
            }
            builder.toString().takeIf { it.isNotBlank() }
        }
        val text = directText ?: nestedText ?: return null
        val usage = root.obj("usage")
        return ParsedCloudMessage(
            text = text,
            promptTokens = usage?.int("input_tokens") ?: usage?.int("prompt_tokens"),
            completionTokens = usage?.int("output_tokens") ?: usage?.int("completion_tokens"),
            totalTokens = usage?.int("total_tokens"),
        )
    }
}
