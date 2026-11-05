package com.cocwar.next.data.cloud

import com.cocwar.next.domain.cloud.CloudError
import com.cocwar.next.domain.cloud.CloudErrorKind
import com.cocwar.next.domain.cloud.CloudModelInfo
import com.cocwar.next.domain.cloud.CloudOcrResponse
import com.cocwar.next.domain.cloud.CloudProbeInfo
import com.cocwar.next.domain.cloud.CloudResult
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * `CloudOcrService` 测试（M4）：UI 层不接触明文 Key 的边界。
 *
 * - 无 Key：三种方法都返回 NO_API_KEY，且**不调用**低层 client（不发任何请求）；
 * - 有 Key：服务从加密存储取出后转发给 client；
 * - 错误信息不包含 Key。
 */
class CloudOcrServiceTest {

    private val profile = cloudProfile(model = "test-model")

    @Test
    fun `无 Key 时三种方法返回 NO_API_KEY 且不调用客户端`() = runBlocking {
        val keyStore = FakeCloudKeyStore()
        val client = RecordingCloudOcrClient()
        val service = CloudOcrServiceImpl(client, keyStore)

        val models = service.fetchModels(profile)
        val probe = service.probe(profile)
        val recognize = service.recognize(profile, "p", listOf(SAMPLE_IMAGE))

        listOf(models, probe, recognize).forEach { result ->
            assertTrue(result is CloudResult.Failure)
            assertEquals(CloudErrorKind.NO_API_KEY, (result as CloudResult.Failure).error.kind)
        }
        assertTrue("无 Key 不得调用低层客户端", client.apiKeys.isEmpty())
        assertEquals(3, keyStore.readCalls.size)
        assertTrue("提示应引导用户去配置", (models as CloudResult.Failure).error.message.contains(profile.name))
    }

    @Test
    fun `有 Key 时从存储读取并转发给客户端`() = runBlocking {
        val keyStore = FakeCloudKeyStore().apply { keys[profile.id] = "sk-secret" }
        val client = RecordingCloudOcrClient()
        val service = CloudOcrServiceImpl(client, keyStore)

        client.nextResult = CloudResult.Success(listOf(CloudModelInfo(id = "m1")))
        assertTrue(service.fetchModels(profile) is CloudResult.Success)

        client.nextResult = CloudResult.Success(CloudProbeInfo(model = "m1", elapsedMs = 5L))
        assertTrue(service.probe(profile) is CloudResult.Success)

        client.nextResult = CloudResult.Success(CloudOcrResponse(text = "OK", elapsedMs = 7L))
        assertTrue(service.recognize(profile, "p", listOf(SAMPLE_IMAGE)) is CloudResult.Success)

        assertEquals(listOf("sk-secret", "sk-secret", "sk-secret"), client.apiKeys)
        assertEquals(listOf(profile.id, profile.id, profile.id), keyStore.readCalls)
    }

    @Test
    fun `服务返回的错误不包含 API Key`() = runBlocking {
        val keyStore = FakeCloudKeyStore().apply { keys[profile.id] = "sk-never-print-me" }
        val client = RecordingCloudOcrClient()
        client.nextResult = CloudResult.Failure(
            CloudError(CloudErrorKind.HTTP, "server rejected", httpStatus = 500),
        )
        val service = CloudOcrServiceImpl(client, keyStore)

        val result = service.recognize(profile, "p", listOf(SAMPLE_IMAGE))

        val error = (result as CloudResult.Failure).error
        assertFalse("错误信息不得包含 Key", error.message.contains("sk-never-print-me"))
        assertEquals(500, error.httpStatus)
    }

    @Test
    fun `Key 存储不可用时按无 Key 处理`() = runBlocking {
        // readForRequest 返回 null 等价于「解密失败/未保存」。
        val keyStore = object : CloudApiKeyStore {
            override suspend fun save(profileId: String, apiKey: String) = Unit
            override suspend fun has(profileId: String): Boolean = true
            override suspend fun clear(profileId: String) = Unit
            override suspend fun readForRequest(profileId: String): String? = null
        }
        val client = RecordingCloudOcrClient()
        val service = CloudOcrServiceImpl(client, keyStore)

        val result = service.fetchModels(profile)

        assertEquals(CloudErrorKind.NO_API_KEY, (result as CloudResult.Failure).error.kind)
        assertTrue(client.apiKeys.isEmpty())
    }
}
