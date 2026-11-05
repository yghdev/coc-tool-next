package com.cocwar.next.data.cloud

import com.cocwar.next.domain.cloud.CloudErrorKind
import com.cocwar.next.domain.cloud.CloudProtocol
import com.cocwar.next.domain.cloud.CloudResult
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** probe 探测测试（M4）：内置 1x1 PNG、最小请求、耗时与 effort、失败映射。 */
class CloudProbeTest {

    @Test
    fun `probe 发送 1x1 图片与最小提示词并返回耗时`() = runBlocking {
        var now = 1_000L
        val transport = FakeCloudTransport()
        // 在请求处理期间推进时钟，模拟一次 235ms 的真实往返。
        transport.handler = {
            now = 1_235L
            FakeResponses.chatSuccess("OK")
        }
        val client = CloudOcrClientImpl(transport) { now }

        val result = client.probe(cloudProfile(effort = "low"), "sk-key")

        assertTrue(result is CloudResult.Success)
        val info = (result as CloudResult.Success).value
        assertEquals("test-model", info.model)
        assertEquals(235L, info.elapsedMs)
        assertEquals("low", info.effort)
        assertEquals("OK", info.sampleText)

        val body = Json.parseToJsonElement(transport.requests.single().body).jsonObject
        val content = body["messages"]!!.jsonArray[0].jsonObject["content"]!!.jsonArray
        assertEquals("只回复 OK", content[0].jsonObject["text"]!!.jsonPrimitive.content)
        val dataUri = content[1].jsonObject["image_url"]!!.jsonObject["url"]!!.jsonPrimitive.content
        assertTrue("必须使用内置 1x1 PNG", dataUri.startsWith("data:image/png;base64,"))
        assertEquals("low", body["reasoning_effort"]!!.jsonPrimitive.content)
    }

    @Test
    fun `probe 对 Anthropic 忽略 effort 且返回 effort 为 null`() = runBlocking {
        val transport = FakeCloudTransport()
        transport.handler = { FakeResponses.anthropicSuccess("OK") }
        val client = CloudOcrClientImpl(transport) { 1_000L }

        val result = client.probe(
            cloudProfile(protocol = CloudProtocol.ANTHROPIC_MESSAGES, effort = "high"),
            "sk-ant",
        )

        assertTrue(result is CloudResult.Success)
        assertNull((result as CloudResult.Success).value.effort)
        val body = Json.parseToJsonElement(transport.requests.single().body).jsonObject
        assertFalse(body.containsKey("thinking"))
        assertFalse(body.containsKey("reasoning_effort"))
        assertEquals(4096, body["max_tokens"]!!.jsonPrimitive.content.toInt())
    }

    @Test
    fun `probe 失败按错误映射返回`() = runBlocking {
        val transport = FakeCloudTransport()
        transport.handler = { CloudHttpResponse(401, """{"error":{"message":"bad key"}}""") }
        val client = CloudOcrClientImpl(transport) { 1_000L }

        val result = client.probe(cloudProfile(), "sk-bad")

        val error = (result as CloudResult.Failure).error
        assertEquals(CloudErrorKind.AUTH, error.kind)
        assertEquals(401, error.httpStatus)
    }
}
