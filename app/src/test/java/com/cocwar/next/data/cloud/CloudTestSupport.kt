package com.cocwar.next.data.cloud

import com.cocwar.next.domain.cloud.CloudError
import com.cocwar.next.domain.cloud.CloudImage
import com.cocwar.next.domain.cloud.CloudModelInfo
import com.cocwar.next.domain.cloud.CloudOcrClient
import com.cocwar.next.domain.cloud.CloudOcrResponse
import com.cocwar.next.domain.cloud.CloudProbeInfo
import com.cocwar.next.domain.cloud.CloudProtocol
import com.cocwar.next.domain.cloud.CloudProviderProfile
import com.cocwar.next.domain.cloud.CloudResult
import java.io.IOException

/** 可编程 fake 传输：记录每个请求（method/url/headers/body），按 handler 返回响应。 */
internal class FakeCloudTransport : CloudHttpTransport {

    data class Request(
        val method: String,
        val url: String,
        val headers: Map<String, String>,
        val body: String,
    )

    val requests = mutableListOf<Request>()
    var handler: (Request) -> CloudHttpResponse = { CloudHttpResponse(500, "{}") }
    var exceptionToThrow: IOException? = null

    override suspend fun post(
        url: String,
        headers: Map<String, String>,
        body: ByteArray,
    ): CloudHttpResponse = record(Request("POST", url, headers, body.toString(Charsets.UTF_8)))

    override suspend fun get(url: String, headers: Map<String, String>): CloudHttpResponse =
        record(Request("GET", url, headers, ""))

    private fun record(request: Request): CloudHttpResponse {
        requests += request
        exceptionToThrow?.let { throw it }
        return handler(request)
    }
}

/** 固定测试配置（与真实供应商无关，全部用默认值构造）。 */
internal fun cloudProfile(
    protocol: CloudProtocol = CloudProtocol.OPENAI_CHAT,
    baseUrl: String = "https://api.example.com",
    model: String = "test-model",
    effort: String? = null,
    maxTokens: Int? = null,
    temperature: Double = 0.0,
): CloudProviderProfile = CloudProviderProfile(
    id = "profile-1",
    name = "测试配置",
    protocol = protocol,
    baseUrl = baseUrl,
    model = model,
    effort = effort,
    maxTokens = maxTokens,
    temperature = temperature,
)

internal val SAMPLE_IMAGE: CloudImage = CloudImage(
    bytes = byteArrayOf(1, 2, 3, 4),
    mimeType = "image/jpeg",
)

/** 内存 Key 存储（测试用；生产是 SharedPreferences + Keystore）。 */
internal class FakeCloudKeyStore : CloudApiKeyStore {
    val keys = mutableMapOf<String, String>()
    val readCalls = mutableListOf<String>()

    override suspend fun save(profileId: String, apiKey: String) {
        if (apiKey.isBlank()) keys.remove(profileId) else keys[profileId] = apiKey
    }

    override suspend fun has(profileId: String): Boolean = profileId in keys

    override suspend fun clear(profileId: String) {
        keys.remove(profileId)
    }

    override suspend fun readForRequest(profileId: String): String? {
        readCalls += profileId
        return keys[profileId]
    }
}

/** 可逆 fake 加密器：断言落盘不是明文（不依赖真实 Android Keystore）。 */
internal class FakeCloudKeyCipher : CloudKeyCipher {
    override fun encrypt(plaintext: String): String = "encrypted::$plaintext"
    override fun decrypt(ciphertext: String): String {
        require(ciphertext.startsWith("encrypted::")) { "无法解密：不是本加密器的输出" }
        return ciphertext.removePrefix("encrypted::")
    }
}

/** 记录调用的 fake 低层客户端，用于测试 CloudOcrService 的 Key 注入边界。 */
internal class RecordingCloudOcrClient : CloudOcrClient {
    val apiKeys = mutableListOf<String>()
    var nextResult: CloudResult<Any> = CloudResult.Failure(
        CloudError(com.cocwar.next.domain.cloud.CloudErrorKind.NETWORK, "not configured"),
    )

    override suspend fun fetchModels(
        profile: CloudProviderProfile,
        apiKey: String,
    ): CloudResult<List<CloudModelInfo>> {
        apiKeys += apiKey
        @Suppress("UNCHECKED_CAST")
        return nextResult as CloudResult<List<CloudModelInfo>>
    }

    override suspend fun probe(
        profile: CloudProviderProfile,
        apiKey: String,
    ): CloudResult<CloudProbeInfo> {
        apiKeys += apiKey
        @Suppress("UNCHECKED_CAST")
        return nextResult as CloudResult<CloudProbeInfo>
    }

    override suspend fun recognize(
        profile: CloudProviderProfile,
        apiKey: String,
        prompt: String,
        images: List<CloudImage>,
    ): CloudResult<CloudOcrResponse> {
        apiKeys += apiKey
        @Suppress("UNCHECKED_CAST")
        return nextResult as CloudResult<CloudOcrResponse>
    }
}
