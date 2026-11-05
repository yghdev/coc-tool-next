package com.cocwar.next.data.cloud

import com.cocwar.next.domain.cloud.CloudCapabilitySource
import com.cocwar.next.domain.cloud.CloudProtocol
import com.cocwar.next.domain.cloud.CloudResult
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 模型能力发现 + fallback 表测试（M4）。 */
class CloudModelCatalogTest {

    private fun client(transport: FakeCloudTransport) = CloudOcrClientImpl(transport) { 1_000L }

    private fun modelsOf(transport: FakeCloudTransport, profileProtocol: CloudProtocol = CloudProtocol.OPENAI_CHAT) =
        runBlocking {
            val result = client(transport).fetchModels(cloudProfile(protocol = profileProtocol), "k")
            (result as CloudResult.Success).value
        }

    @Test
    fun `DeepSeek models 声明优先且补上 none`() {
        val transport = FakeCloudTransport()
        transport.handler = {
            CloudHttpResponse(
                200,
                """{"data":[{"id":"deepseek-v4-flash","display_name":"DeepSeek Flash",
                "input_modalities":["text","image"],
                "effort":{"supported_levels":["low","high","max"],"default_level":"high"},
                "max_output_tokens":8192,"context_window":128000}]}""",
            )
        }

        val model = modelsOf(transport).single()

        assertEquals("deepseek-v4-flash", model.id)
        assertEquals("DeepSeek Flash", model.displayName)
        assertEquals(true, model.supportsImage)
        assertEquals("实测 none 必须补在 fallback/合并结果里", listOf("none", "low", "high", "max"), model.effortLevels)
        assertEquals("high", model.defaultEffort)
        assertEquals(8192L, model.maxOutputTokens)
        assertEquals(128000L, model.contextWindow)
        assertEquals(CloudCapabilitySource.DISCOVERED, model.source)
    }

    @Test
    fun `deepseek-flash 无能力声明时使用 fallback 表`() {
        val transport = FakeCloudTransport()
        transport.handler = {
            CloudHttpResponse(200, """{"data":[{"id":"deepseek-flash"}]}""")
        }

        val model = modelsOf(transport).single()

        assertEquals(true, model.supportsImage)
        assertEquals(listOf("none", "low", "high", "max"), model.effortLevels)
        assertEquals("none", model.defaultEffort)
        assertEquals(CloudCapabilitySource.FALLBACK, model.source)
    }

    @Test
    fun `claude 与 gpt 与 qwen 的 fallback 图片能力`() {
        val transport = FakeCloudTransport()
        transport.handler = {
            CloudHttpResponse(
                200,
                """{"data":[{"id":"claude-sonnet-4"},{"id":"gpt-4o"},{"id":"gpt-5"},
                {"id":"qwen3.5-omni-plus"},{"id":"qwen2.5-vl-72b"}]}""",
            )
        }

        val models = modelsOf(transport)

        assertEquals(5, models.size)
        models.forEach { model ->
            assertEquals("${model.id} 应支持图片", true, model.supportsImage)
            assertTrue("${model.id} 不应暴露 effort", model.effortLevels.isEmpty())
            assertEquals(CloudCapabilitySource.FALLBACK, model.source)
        }
    }

    @Test
    fun `未知模型不删除且能力为 null`() {
        val transport = FakeCloudTransport()
        transport.handler = {
            CloudHttpResponse(200, """{"data":[{"id":"mystery-model"},{"id":"another-unknown"}]}""")
        }

        val models = modelsOf(transport)

        assertEquals(listOf("mystery-model", "another-unknown"), models.map { it.id })
        models.forEach { model ->
            assertNull("未知模型不能假设支持图片", model.supportsImage)
            assertTrue(model.effortLevels.isEmpty())
            assertEquals(CloudCapabilitySource.FALLBACK, model.source)
        }
    }

    @Test
    fun `接口声明优先于 fallback`() {
        val transport = FakeCloudTransport()
        transport.handler = {
            CloudHttpResponse(
                200,
                """{"data":[{"id":"deepseek-flash","input_modalities":["text"]}]}""",
            )
        }

        val model = modelsOf(transport).single()

        assertEquals("接口说只支持文本时以接口为准", false, model.supportsImage)
        assertEquals(CloudCapabilitySource.DISCOVERED, model.source)
    }

    @Test
    fun `模型请求使用 GET 与 Bearer 认证`() = runBlocking {
        val transport = FakeCloudTransport()
        transport.handler = { CloudHttpResponse(200, """{"data":[]}""") }

        client(transport).fetchModels(cloudProfile(baseUrl = "https://api.example.com/v1"), "sk-key")

        val request = transport.requests.single()
        assertEquals("GET", request.method)
        assertEquals("https://api.example.com/v1/models", request.url)
        assertEquals("Bearer sk-key", request.headers["Authorization"])
    }

    @Test
    fun `空模型列表视为成功`() {
        val transport = FakeCloudTransport()
        transport.handler = { CloudHttpResponse(200, """{"data":[]}""") }

        assertTrue(modelsOf(transport).isEmpty())
    }

    @Test
    fun `模型响应缺少字段仍能解析 id`() {
        val transport = FakeCloudTransport()
        transport.handler = {
            CloudHttpResponse(200, """{"data":[{"id":"unknown-with-fields","max_output_tokens":1024}]}""")
        }

        val model = modelsOf(transport).single()

        assertEquals("unknown-with-fields", model.id)
        assertEquals(1024L, model.maxOutputTokens)
        assertEquals(CloudCapabilitySource.DISCOVERED, model.source)
        assertFalse("未知模型不能猜测 effort", model.effortLevels.isNotEmpty())
    }
}
