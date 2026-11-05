package com.cocwar.next.data.cloud

import com.cocwar.next.domain.cloud.CloudProtocol
import com.cocwar.next.domain.cloud.CloudResult
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 三协议适配测试（M4）：请求体字段、认证头、图片编码、响应解析。
 *
 * 全部纯 JVM（fake 传输），不联网；断言到 JSON 字段级，而不是只看「有请求发出」。
 */
class CloudProtocolAdapterTest {

    private fun bodyObject(request: FakeCloudTransport.Request): JsonObject =
        Json.parseToJsonElement(request.body).jsonObject

    @Test
    fun `OpenAI Chat 请求体包含文本与图片 data URI`() = runBlocking {
        val transport = FakeCloudTransport()
        transport.handler = { FakeResponses.chatSuccess("OK") }
        val client = CloudOcrClientImpl(transport) { 1_000L }

        client.recognize(
            profile = cloudProfile(protocol = CloudProtocol.OPENAI_CHAT, effort = null, maxTokens = null),
            apiKey = "sk-test",
            prompt = "识别这张图",
            images = listOf(SAMPLE_IMAGE),
        )

        val request = transport.requests.single()
        assertEquals("POST", request.method)
        assertTrue(request.url.endsWith("/chat/completions"))
        assertEquals("Bearer sk-test", request.headers["Authorization"])
        val body = bodyObject(request)
        assertEquals("test-model", body["model"]!!.jsonPrimitive.content)
        assertEquals(0.0, body["temperature"]!!.jsonPrimitive.content.toDouble(), 0.0)
        assertFalse("未配置 effort 时不得发送 reasoning_effort", body.containsKey("reasoning_effort"))
        assertFalse("未配置 maxTokens 时不得发送 max_tokens", body.containsKey("max_tokens"))
        val content = body["messages"]!!.jsonArray[0].jsonObject["content"]!!.jsonArray
        assertEquals("text", content[0].jsonObject["type"]!!.jsonPrimitive.content)
        assertEquals("识别这张图", content[0].jsonObject["text"]!!.jsonPrimitive.content)
        assertEquals("image_url", content[1].jsonObject["type"]!!.jsonPrimitive.content)
        val dataUri = content[1].jsonObject["image_url"]!!.jsonObject["url"]!!.jsonPrimitive.content
        assertTrue(dataUri.startsWith("data:image/jpeg;base64,"))
        assertEquals("AQIDBA==", dataUri.removePrefix("data:image/jpeg;base64,"))
    }

    @Test
    fun `OpenAI Chat 配置 effort 与 maxTokens 时发送对应字段`() = runBlocking {
        val transport = FakeCloudTransport()
        transport.handler = { FakeResponses.chatSuccess("OK") }
        val client = CloudOcrClientImpl(transport) { 1_000L }

        client.recognize(
            profile = cloudProfile(effort = "high", maxTokens = 2048, temperature = 0.2),
            apiKey = "sk-test",
            prompt = "p",
            images = listOf(SAMPLE_IMAGE),
        )

        val body = bodyObject(transport.requests.single())
        assertEquals("high", body["reasoning_effort"]!!.jsonPrimitive.content)
        assertEquals(2048, body["max_tokens"]!!.jsonPrimitive.content.toInt())
        assertEquals(0.2, body["temperature"]!!.jsonPrimitive.content.toDouble(), 0.0)
    }

    @Test
    fun `OpenAI Chat 解析 choices 文本与 usage`() = runBlocking {
        val transport = FakeCloudTransport()
        transport.handler = { FakeResponses.chatSuccess("识别结果", prompt = 11, completion = 22, total = 33) }
        val client = CloudOcrClientImpl(transport) { 1_000L }

        val result = client.recognize(cloudProfile(), "k", "p", listOf(SAMPLE_IMAGE))

        assertTrue(result is CloudResult.Success)
        val response = (result as CloudResult.Success).value
        assertEquals("识别结果", response.text)
        assertEquals(11, response.promptTokens)
        assertEquals(22, response.completionTokens)
        assertEquals(33, response.totalTokens)
    }

    @Test
    fun `OpenAI Responses 请求体使用 input_text 与 input_image 且发送 reasoning`() = runBlocking {
        val transport = FakeCloudTransport()
        transport.handler = { FakeResponses.responsesSuccess("OK") }
        val client = CloudOcrClientImpl(transport) { 1_000L }

        client.recognize(
            profile = cloudProfile(
                protocol = CloudProtocol.OPENAI_RESPONSES,
                effort = "low",
                maxTokens = 4096,
            ),
            apiKey = "sk-test",
            prompt = "识别",
            images = listOf(SAMPLE_IMAGE),
        )

        val request = transport.requests.single()
        assertTrue(request.url.endsWith("/responses"))
        val body = bodyObject(request)
        assertEquals(4096, body["max_output_tokens"]!!.jsonPrimitive.content.toInt())
        assertEquals("low", body["reasoning"]!!.jsonObject["effort"]!!.jsonPrimitive.content)
        assertFalse(body.containsKey("max_tokens"))
        val content = body["input"]!!.jsonArray[0].jsonObject["content"]!!.jsonArray
        assertEquals("input_text", content[0].jsonObject["type"]!!.jsonPrimitive.content)
        assertEquals("input_image", content[1].jsonObject["type"]!!.jsonPrimitive.content)
        assertTrue(
            content[1].jsonObject["image_url"]!!.jsonPrimitive.content
                .startsWith("data:image/jpeg;base64,"),
        )
    }

    @Test
    fun `OpenAI Responses 解析嵌套 output 文本与 token`() = runBlocking {
        val transport = FakeCloudTransport()
        transport.handler = { FakeResponses.responsesNestedSuccess("嵌套结果", base = 5, out = 7) }
        val client = CloudOcrClientImpl(transport) { 1_000L }

        val result = client.recognize(
            cloudProfile(protocol = CloudProtocol.OPENAI_RESPONSES),
            "k",
            "p",
            listOf(SAMPLE_IMAGE),
        )

        val response = (result as CloudResult.Success).value
        assertEquals("嵌套结果", response.text)
        assertEquals(5, response.promptTokens)
        assertEquals(7, response.completionTokens)
    }

    @Test
    fun `Anthropic 请求体含 x-api-key 头与默认 max_tokens 且忽略 effort`() = runBlocking {
        val transport = FakeCloudTransport()
        transport.handler = { FakeResponses.anthropicSuccess("OK") }
        val client = CloudOcrClientImpl(transport) { 1_000L }

        client.recognize(
            profile = cloudProfile(
                protocol = CloudProtocol.ANTHROPIC_MESSAGES,
                effort = "high",
                maxTokens = null,
            ),
            apiKey = "sk-ant",
            prompt = "识别",
            images = listOf(SAMPLE_IMAGE),
        )

        val request = transport.requests.single()
        assertTrue(request.url.endsWith("/v1/messages"))
        assertEquals("sk-ant", request.headers["x-api-key"])
        assertEquals("2023-06-01", request.headers["anthropic-version"])
        assertFalse("不得发送 Bearer 认证", request.headers.containsKey("Authorization"))
        val body = bodyObject(request)
        assertEquals(4096, body["max_tokens"]!!.jsonPrimitive.content.toInt())
        assertFalse("Anthropic 第一版忽略 effort", body.containsKey("thinking"))
        assertFalse(body.containsKey("reasoning"))
        assertFalse(body.containsKey("reasoning_effort"))
        val content = body["messages"]!!.jsonArray[0].jsonObject["content"]!!.jsonArray
        assertEquals("text", content[0].jsonObject["type"]!!.jsonPrimitive.content)
        assertEquals("image", content[1].jsonObject["type"]!!.jsonPrimitive.content)
        val source = content[1].jsonObject["source"]!!.jsonObject
        assertEquals("base64", source["type"]!!.jsonPrimitive.content)
        assertEquals("image/jpeg", source["media_type"]!!.jsonPrimitive.content)
        assertEquals("AQIDBA==", source["data"]!!.jsonPrimitive.content)
    }

    @Test
    fun `Anthropic 自定义 maxTokens 生效并解析 content 数组`() = runBlocking {
        val transport = FakeCloudTransport()
        transport.handler = { FakeResponses.anthropicSuccess("结果一") }
        val client = CloudOcrClientImpl(transport) { 1_000L }

        val result = client.recognize(
            cloudProfile(protocol = CloudProtocol.ANTHROPIC_MESSAGES, maxTokens = 1024),
            "k",
            "p",
            listOf(SAMPLE_IMAGE),
        )

        assertEquals(1024, bodyObject(transport.requests.single())["max_tokens"]!!.jsonPrimitive.content.toInt())
        assertEquals("结果一", (result as CloudResult.Success).value.text)
    }

    @Test
    fun `图片 base64 与 mime 原样进入请求`() = runBlocking {
        val transport = FakeCloudTransport()
        transport.handler = { FakeResponses.chatSuccess("OK") }
        val client = CloudOcrClientImpl(transport) { 1_000L }
        val png = com.cocwar.next.domain.cloud.CloudImage(byteArrayOf(9, 8, 7), "image/png")

        client.recognize(cloudProfile(), "k", "p", listOf(png))

        assertEquals(
            "data:image/png;base64,CQgH",
            bodyObject(transport.requests.single())["messages"]!!.jsonArray[0].jsonObject["content"]!!
                .jsonArray[1].jsonObject["image_url"]!!.jsonObject["url"]!!.jsonPrimitive.content,
        )
    }
}

/** 固定响应构造器（与真实供应商无关的测试 fixture）。 */
internal object FakeResponses {

    fun chatSuccess(text: String, prompt: Int? = null, completion: Int? = null, total: Int? = null): CloudHttpResponse {
        val usage = buildString {
            append("{")
            prompt?.let { append("\"prompt_tokens\":$it,") }
            completion?.let { append("\"completion_tokens\":$it,") }
            total?.let { append("\"total_tokens\":$it,") }
            if (endsWith(",")) deleteCharAt(lastIndex)
            append("}")
        }
        return CloudHttpResponse(
            200,
            """{"choices":[{"message":{"content":"$text"}}],"usage":$usage}""",
        )
    }

    fun responsesSuccess(text: String): CloudHttpResponse =
        CloudHttpResponse(200, """{"output_text":"$text","usage":{"input_tokens":1,"output_tokens":2}}""")

    fun responsesNestedSuccess(text: String, base: Int, out: Int): CloudHttpResponse =
        CloudHttpResponse(
            200,
            """{"output":[{"content":[{"type":"output_text","text":"$text"}]}],""" +
                """"usage":{"input_tokens":$base,"output_tokens":$out}}""",
        )

    fun anthropicSuccess(text: String): CloudHttpResponse =
        CloudHttpResponse(
            200,
            """{"content":[{"type":"text","text":"$text"}],""" +
                """"usage":{"input_tokens":3,"output_tokens":4}}""",
        )
}
