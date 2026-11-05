package com.cocwar.next.data.cloud

import com.cocwar.next.domain.cloud.CloudImage
import com.cocwar.next.domain.cloud.CloudProtocol
import com.cocwar.next.domain.cloud.CloudProviderProfile
import java.util.Base64

/** 协议返回的原始文本 + token 用量（解析后由 client 组装成领域结果）。 */
internal data class ParsedCloudMessage(
    val text: String,
    val promptTokens: Int? = null,
    val completionTokens: Int? = null,
    val totalTokens: Int? = null,
)

/**
 * 一种云端协议的适配器（M4）：报文差异全部收敛在实现内部，UI 只依赖 [CloudOcrClient]。
 *
 * 三个实现：
 * - [OpenAiChatAdapter]：`/chat/completions`；
 * - [OpenAiResponsesAdapter]：`/responses`；
 * - [AnthropicMessagesAdapter]：`/v1/messages`（第一版忽略 thinking/effort）。
 */
internal interface CloudProtocolAdapter {

    val protocol: CloudProtocol

    /** 认证与内容类型头；**只在实现内部使用，不打印**。 */
    fun headers(apiKey: String): Map<String, String>

    /** 构造识别请求体（模型、提示词、图片 data URI/Base64）。 */
    fun requestBody(
        profile: CloudProviderProfile,
        prompt: String,
        images: List<CloudImage>,
    ): ByteArray

    /** 解析成功响应；结构非法返回 null（上层映射 INVALID_RESPONSE）。 */
    fun parseMessage(body: String): ParsedCloudMessage?
}

/** 图片编码工具：data URI（OpenAI）与裸 Base64（Anthropic）共用。 */
internal object CloudMedia {

    fun dataUri(image: CloudImage): String =
        "data:${image.mimeType};base64,${base64(image.bytes)}"

    fun base64(bytes: ByteArray): String = Base64.getEncoder().encodeToString(bytes)
}

/** 统一的 JSON 头。 */
internal val JSON_CONTENT_TYPE_HEADER: Pair<String, String> =
    "Content-Type" to "application/json; charset=utf-8"

/** 构造 `Authorization: Bearer` 头。 */
internal fun bearerHeaders(apiKey: String): Map<String, String> = mapOf(
    "Authorization" to "Bearer $apiKey",
    JSON_CONTENT_TYPE_HEADER,
)
