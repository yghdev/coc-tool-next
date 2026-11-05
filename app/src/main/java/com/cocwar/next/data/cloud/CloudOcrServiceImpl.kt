package com.cocwar.next.data.cloud

import com.cocwar.next.domain.cloud.CloudError
import com.cocwar.next.domain.cloud.CloudErrorKind
import com.cocwar.next.domain.cloud.CloudImage
import com.cocwar.next.domain.cloud.CloudModelInfo
import com.cocwar.next.domain.cloud.CloudOcrClient
import com.cocwar.next.domain.cloud.CloudOcrResponse
import com.cocwar.next.domain.cloud.CloudOcrService
import com.cocwar.next.domain.cloud.CloudProbeInfo
import com.cocwar.next.domain.cloud.CloudProviderProfile
import com.cocwar.next.domain.cloud.CloudResult
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 面向 UI 的云 OCR 服务实现（M4）。
 *
 * 职责边界：UI 只把用户选择的 [CloudProviderProfile] 传进来；本类从加密 Key 存储取出明文 Key
 * 再调用低层 [CloudOcrClient]，**Key 不经过 ViewModel / Composable，也不会进入日志或错误信息**。
 *
 * 无 Key 时不发任何网络请求，直接返回 `CloudErrorKind.NO_API_KEY`（由 UI 引导去设置页）。
 */
@Singleton
class CloudOcrServiceImpl @Inject constructor(
    private val client: CloudOcrClient,
    private val apiKeyStore: CloudApiKeyStore,
) : CloudOcrService {

    override suspend fun fetchModels(
        profile: CloudProviderProfile,
    ): CloudResult<List<CloudModelInfo>> = withApiKey(profile) { apiKey ->
        client.fetchModels(profile, apiKey)
    }

    override suspend fun probe(
        profile: CloudProviderProfile,
    ): CloudResult<CloudProbeInfo> = withApiKey(profile) { apiKey ->
        client.probe(profile, apiKey)
    }

    override suspend fun recognize(
        profile: CloudProviderProfile,
        prompt: String,
        images: List<CloudImage>,
    ): CloudResult<CloudOcrResponse> = withApiKey(profile) { apiKey ->
        client.recognize(profile, apiKey, prompt, images)
    }

    private suspend fun <T> withApiKey(
        profile: CloudProviderProfile,
        block: suspend (String) -> CloudResult<T>,
    ): CloudResult<T> {
        val apiKey = apiKeyStore.readForRequest(profile.id)?.takeIf { it.isNotBlank() }
            ?: return CloudResult.Failure(
                CloudError(
                    kind = CloudErrorKind.NO_API_KEY,
                    message = "配置「${profile.name}」尚未保存 API Key，请先在设置中填写",
                ),
            )
        return block(apiKey)
    }
}
