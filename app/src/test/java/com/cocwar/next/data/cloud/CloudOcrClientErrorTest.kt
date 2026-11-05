package com.cocwar.next.data.cloud

import com.cocwar.next.domain.cloud.CloudErrorKind
import com.cocwar.next.domain.cloud.CloudProtocol
import com.cocwar.next.domain.cloud.CloudResult
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

/** 错误映射 / URL 404 回退 / 无 Key 与空图片等防御路径测试（M4）。 */
class CloudOcrClientErrorTest {

    private fun client(transport: FakeCloudTransport) = CloudOcrClientImpl(transport) { 1_000L }

    @Test
    fun `无 API Key 时三种方法都不发请求`() = runBlocking {
        val transport = FakeCloudTransport()
        val cloudClient = client(transport)

        val recognize = cloudClient.recognize(cloudProfile(), " ", "p", listOf(SAMPLE_IMAGE))
        val probe = cloudClient.probe(cloudProfile(), "")
        val models = cloudClient.fetchModels(cloudProfile(), "")

        listOf(recognize, probe, models).forEach { result ->
            assertTrue(result is CloudResult.Failure)
            assertEquals(CloudErrorKind.NO_API_KEY, (result as CloudResult.Failure).error.kind)
        }
        assertTrue("无 Key 不得触发网络", transport.requests.isEmpty())
    }

    @Test
    fun `401 与 403 映射为 AUTH`() = runBlocking {
        listOf(401, 403).forEach { status ->
            val transport = FakeCloudTransport()
            transport.handler = {
                CloudHttpResponse(status, """{"error":{"message":"invalid key"}}""")
            }

            val result = client(transport).recognize(cloudProfile(), "k", "p", listOf(SAMPLE_IMAGE))

            val failure = result as CloudResult.Failure
            assertEquals(CloudErrorKind.AUTH, failure.error.kind)
            assertEquals(status, failure.error.httpStatus)
        }
    }

    @Test
    fun `HTTP 错误带服务商 message 且不泄露 API Key`() = runBlocking {
        val transport = FakeCloudTransport()
        transport.handler = { CloudHttpResponse(500, """{"error":{"message":"server exploded"}}""") }
        val apiKey = "sk-super-secret-key"

        val result = client(transport).recognize(cloudProfile(), apiKey, "p", listOf(SAMPLE_IMAGE))

        val error = (result as CloudResult.Failure).error
        assertEquals(CloudErrorKind.HTTP, error.kind)
        assertEquals(500, error.httpStatus)
        assertTrue(error.message.contains("server exploded"))
        assertFalse("错误信息不得包含 API Key", error.message.contains(apiKey))
        assertFalse(transport.requests.single().body.contains(apiKey))
    }

    @Test
    fun `响应不是合法 JSON 映射 INVALID_RESPONSE`() = runBlocking {
        val transport = FakeCloudTransport()
        transport.handler = { CloudHttpResponse(200, "<html>gateway</html>") }

        val result = client(transport).recognize(cloudProfile(), "k", "p", listOf(SAMPLE_IMAGE))

        assertEquals(CloudErrorKind.INVALID_RESPONSE, (result as CloudResult.Failure).error.kind)
    }

    @Test
    fun `网络异常映射 NETWORK`() = runBlocking {
        val transport = FakeCloudTransport()
        transport.exceptionToThrow = IOException("connection reset")

        val result = client(transport).recognize(cloudProfile(), "k", "p", listOf(SAMPLE_IMAGE))

        val error = (result as CloudResult.Failure).error
        assertEquals(CloudErrorKind.NETWORK, error.kind)
        assertTrue(error.message.contains("connection reset"))
    }

    @Test
    fun `404 时尝试下一个候选 URL`() = runBlocking {
        val transport = FakeCloudTransport()
        transport.handler = { request ->
            if (request.url.endsWith("/v1/chat/completions")) {
                CloudHttpResponse(404, """{"error":"not found"}""")
            } else {
                FakeResponses.chatSuccess("OK")
            }
        }

        val result = client(transport).recognize(cloudProfile(), "k", "p", listOf(SAMPLE_IMAGE))

        assertTrue("第二个候选必须成功", result is CloudResult.Success)
        assertEquals(2, transport.requests.size)
        assertTrue(transport.requests[0].url.endsWith("/v1/chat/completions"))
        assertTrue(transport.requests[1].url.endsWith("/chat/completions"))
        assertFalse(transport.requests[1].url.endsWith("/v1/chat/completions"))
    }

    @Test
    fun `所有候选都 404 时返回 HTTP 错误`() = runBlocking {
        val transport = FakeCloudTransport()
        transport.handler = { CloudHttpResponse(404, """{"error":{"message":"nope"}}""") }

        val result = client(transport).recognize(cloudProfile(), "k", "p", listOf(SAMPLE_IMAGE))

        val error = (result as CloudResult.Failure).error
        assertEquals(CloudErrorKind.HTTP, error.kind)
        assertEquals(404, error.httpStatus)
        assertTrue("必须把所有候选都试过", transport.requests.size > 1)
    }

    @Test
    fun `空图片列表直接拒绝且不发请求`() = runBlocking {
        val transport = FakeCloudTransport()

        val result = client(transport).recognize(cloudProfile(), "k", "p", emptyList())

        assertEquals(CloudErrorKind.UNSUPPORTED_IMAGE, (result as CloudResult.Failure).error.kind)
        assertTrue(transport.requests.isEmpty())
    }

    @Test
    fun `模型列表响应缺 data 映射 INVALID_RESPONSE`() = runBlocking {
        val transport = FakeCloudTransport()
        transport.handler = { CloudHttpResponse(200, """{"object":"list"}""") }

        val result = client(transport).fetchModels(cloudProfile(), "k")

        assertEquals(CloudErrorKind.INVALID_RESPONSE, (result as CloudResult.Failure).error.kind)
    }

    @Test
    fun `Anthropic 模型列表也走 x-api-key 认证`() = runBlocking {
        val transport = FakeCloudTransport()
        transport.handler = {
            CloudHttpResponse(200, """{"data":[{"id":"claude-sonnet-4","display_name":"Claude"}]}""")
        }

        val result = client(transport).fetchModels(
            cloudProfile(protocol = CloudProtocol.ANTHROPIC_MESSAGES),
            "sk-ant-key",
        )

        assertTrue(result is CloudResult.Success)
        val request = transport.requests.single()
        assertEquals("sk-ant-key", request.headers["x-api-key"])
        assertEquals("2023-06-01", request.headers["anthropic-version"])
    }
}
