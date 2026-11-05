package com.cocwar.next.data.cloud

import com.cocwar.next.domain.cloud.CloudError
import com.cocwar.next.domain.cloud.CloudErrorKind
import com.cocwar.next.domain.cloud.CloudImage
import com.cocwar.next.domain.cloud.CloudModelInfo
import com.cocwar.next.domain.cloud.CloudOcrClient
import com.cocwar.next.domain.cloud.CloudOcrResponse
import com.cocwar.next.domain.cloud.CloudProbeInfo
import com.cocwar.next.domain.cloud.CloudProtocol
import com.cocwar.next.domain.cloud.CloudProviderProfile
import com.cocwar.next.domain.cloud.CloudResult
import java.io.IOException
import java.util.Base64
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 云端 OCR 客户端实现（M4）：协议分派 + URL 候选回退 + 错误映射 + 计时。
 *
 * 安全：只把 Key 放进请求头，**不记录/不拼接**到任何错误信息或日志里。
 * 可测试：所有网络都走 [CloudHttpTransport]（单测注入 fake），计时走可注入 `clock`。
 */
@Singleton
class CloudOcrClientImpl @Inject constructor(
    private val transport: CloudHttpTransport,
    private val clock: () -> Long = System::currentTimeMillis,
) : CloudOcrClient {

    private val adapters: Map<CloudProtocol, CloudProtocolAdapter> = mapOf(
        CloudProtocol.OPENAI_CHAT to OpenAiChatAdapter,
        CloudProtocol.OPENAI_RESPONSES to OpenAiResponsesAdapter,
        CloudProtocol.ANTHROPIC_MESSAGES to AnthropicMessagesAdapter,
    )

    override suspend fun fetchModels(
        profile: CloudProviderProfile,
        apiKey: String,
    ): CloudResult<List<CloudModelInfo>> {
        if (apiKey.isBlank()) return noApiKey()
        val adapter = adapters[profile.protocol] ?: return unsupportedProtocol(profile)
        return when (val body = request(adapter, CloudUrls.modelUrls(profile), apiKey)) {
            is CloudResult.Failure -> body
            is CloudResult.Success -> {
                val rawModels = OpenAiModelsParser.parse(body.value)
                    ?: return invalidResponse("模型列表响应不是合法 JSON（缺少 data[]）")
                CloudResult.Success(rawModels.map(CloudCapabilityFallback::merge))
            }
        }
    }

    override suspend fun probe(
        profile: CloudProviderProfile,
        apiKey: String,
    ): CloudResult<CloudProbeInfo> {
        if (apiKey.isBlank()) return noApiKey()
        val adapter = adapters[profile.protocol] ?: return unsupportedProtocol(profile)
        val startedAt = clock()
        val prompt = "只回复 OK"
        val body = adapter.requestBody(profile, prompt, listOf(CloudProbeImage.image()))
        return when (val response = request(adapter, CloudUrls.messageUrls(profile), apiKey, body)) {
            is CloudResult.Failure -> response
            is CloudResult.Success -> {
                val parsed = adapter.parseMessage(response.value)
                    ?: return invalidResponse("探测响应缺少可解析的文本")
                CloudResult.Success(
                    CloudProbeInfo(
                        model = profile.model,
                        elapsedMs = (clock() - startedAt).coerceAtLeast(0L),
                        // Anthropic 第一版不支持 thinking：effort 未参与请求，探测结果也如实为 null。
                        effort = if (profile.protocol == CloudProtocol.ANTHROPIC_MESSAGES) {
                            null
                        } else {
                            profile.effort
                        },
                        sampleText = parsed.text.take(MAX_SAMPLE_TEXT),
                    ),
                )
            }
        }
    }

    override suspend fun recognize(
        profile: CloudProviderProfile,
        apiKey: String,
        prompt: String,
        images: List<CloudImage>,
    ): CloudResult<CloudOcrResponse> {
        if (apiKey.isBlank()) return noApiKey()
        if (images.isEmpty()) {
            return CloudResult.Failure(
                CloudError(CloudErrorKind.UNSUPPORTED_IMAGE, "至少需要一张图片才能识别"),
            )
        }
        val adapter = adapters[profile.protocol] ?: return unsupportedProtocol(profile)
        val startedAt = clock()
        val body = adapter.requestBody(profile, prompt, images)
        return when (val response = request(adapter, CloudUrls.messageUrls(profile), apiKey, body)) {
            is CloudResult.Failure -> response
            is CloudResult.Success -> {
                val parsed = adapter.parseMessage(response.value)
                    ?: return invalidResponse("识别响应缺少可解析的文本")
                CloudResult.Success(
                    CloudOcrResponse(
                        text = parsed.text,
                        elapsedMs = (clock() - startedAt).coerceAtLeast(0L),
                        promptTokens = parsed.promptTokens,
                        completionTokens = parsed.completionTokens,
                        totalTokens = parsed.totalTokens,
                    ),
                )
            }
        }
    }

    private suspend fun request(
        adapter: CloudProtocolAdapter,
        urls: List<String>,
        apiKey: String,
    ): CloudResult<String> {
        if (urls.isEmpty()) return invalidResponse("Base URL 无法推导出接口地址")
        val headers = adapter.headers(apiKey)
        var lastError: CloudError? = null
        urls.forEachIndexed { index, url ->
            val response = try {
                transport.get(url, headers)
            } catch (exception: IOException) {
                return CloudResult.Failure(CloudErrors.network(exception))
            }
            val mapped = CloudErrors.fromHttp(response.status, response.body)
            if (mapped == null) return CloudResult.Success(response.body)
            lastError = mapped
            // 仅 404 继续尝试下一个候选 URL（不同中转的路径前缀不同）。
            if (response.status != 404 || index == urls.lastIndex) {
                return CloudResult.Failure(mapped)
            }
        }
        return lastError?.let { error -> CloudResult.Failure(error) }
            ?: invalidResponse("请求失败")
    }

    private suspend fun request(
        adapter: CloudProtocolAdapter,
        urls: List<String>,
        apiKey: String,
        body: ByteArray,
    ): CloudResult<String> {
        if (urls.isEmpty()) return invalidResponse("Base URL 无法推导出接口地址")
        val headers = adapter.headers(apiKey)
        var lastError: CloudError? = null
        urls.forEachIndexed { index, url ->
            val response = try {
                transport.post(url, headers, body)
            } catch (exception: IOException) {
                return CloudResult.Failure(CloudErrors.network(exception))
            }
            val mapped = CloudErrors.fromHttp(response.status, response.body)
            if (mapped == null) return CloudResult.Success(response.body)
            lastError = mapped
            if (response.status != 404 || index == urls.lastIndex) {
                return CloudResult.Failure(mapped)
            }
        }
        return lastError?.let { error -> CloudResult.Failure(error) }
            ?: invalidResponse("请求失败")
    }

    private fun noApiKey(): CloudResult.Failure = CloudResult.Failure(
        CloudError(CloudErrorKind.NO_API_KEY, "尚未配置 API Key"),
    )

    private fun unsupportedProtocol(profile: CloudProviderProfile): CloudResult.Failure =
        CloudResult.Failure(
            CloudError(
                CloudErrorKind.UNSUPPORTED_PROTOCOL,
                "暂不支持的协议：${profile.protocol}",
            ),
        )

    private fun invalidResponse(message: String): CloudResult.Failure = CloudResult.Failure(
        CloudError(CloudErrorKind.INVALID_RESPONSE, message),
    )

    private companion object {
        const val MAX_SAMPLE_TEXT: Int = 200
    }
}

/** 统一错误映射：不把请求头/Key 拼进 message。 */
internal object CloudErrors {

    /** 2xx 返回 null；其余返回映射后的错误。 */
    fun fromHttp(status: Int, body: String): CloudError? {
        if (status in 200..299) return null
        val providerMessage = CloudJson.providerMessage(body)
        val detail = providerMessage ?: "HTTP $status"
        return when (status) {
            401, 403 -> CloudError(CloudErrorKind.AUTH, "认证失败（HTTP $status）：$detail", status)
            else -> CloudError(CloudErrorKind.HTTP, "请求失败（HTTP $status）：$detail", status)
        }
    }

    fun network(exception: IOException): CloudError = CloudError(
        kind = CloudErrorKind.NETWORK,
        message = "网络请求失败：${exception.message?.take(MAX_NETWORK_DETAIL) ?: "IO 错误"}",
    )

    private const val MAX_NETWORK_DETAIL: Int = 120
}

/** 内置 1x1 PNG（不读文件，用于 probe 的最小真实请求）。 */
internal object CloudProbeImage {

    private const val TINY_PNG_BASE64: String =
        "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhKmMIQAAAABJRU5ErkJggg=="

    fun image(): CloudImage = CloudImage(
        bytes = Base64.getDecoder().decode(TINY_PNG_BASE64),
        mimeType = "image/png",
    )
}
