package com.cocwar.next.data.cloud

import com.cocwar.next.domain.cloud.CloudProtocol
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** URL 推导测试（M4）：域名 / `/v1` / 完整 endpoint 三种 baseUrl 形态都要正确。 */
class CloudUrlsTest {

    @Test
    fun `域名 baseUrl 推导 OpenAI Chat 的 v1 路径`() {
        val urls = CloudUrls.messageUrls(cloudProfile(baseUrl = "https://api.example.com"))

        assertEquals(
            listOf(
                "https://api.example.com/v1/chat/completions",
                "https://api.example.com/chat/completions",
            ),
            urls,
        )
    }

    @Test
    fun `带 v1 的 baseUrl 不重复拼接 v1`() {
        val urls = CloudUrls.messageUrls(cloudProfile(baseUrl = "https://api.example.com/v1"))

        assertEquals("https://api.example.com/v1/chat/completions", urls.first())
        assertTrue("不得出现 /v1/v1 重复段", urls.none { it.contains("/v1/v1") })
    }

    @Test
    fun `完整 endpoint 原样优先`() {
        val urls = CloudUrls.messageUrls(
            cloudProfile(baseUrl = "https://gw.example.com/v1/chat/completions"),
        )

        assertEquals("https://gw.example.com/v1/chat/completions", urls.first())
    }

    @Test
    fun `尾部斜杠被规范化`() {
        val urls = CloudUrls.messageUrls(cloudProfile(baseUrl = "https://api.example.com/v1/"))

        assertEquals("https://api.example.com/v1/chat/completions", urls.first())
        assertTrue(urls.none { it.contains("//chat") })
    }

    @Test
    fun `Responses 与 Anthropic 使用各自路径`() {
        assertEquals(
            "https://api.example.com/v1/responses",
            CloudUrls.messageUrls(cloudProfile(protocol = CloudProtocol.OPENAI_RESPONSES)).first(),
        )
        assertEquals(
            "https://api.example.com/v1/messages",
            CloudUrls.messageUrls(cloudProfile(protocol = CloudProtocol.ANTHROPIC_MESSAGES)).first(),
        )
    }

    @Test
    fun `Anthropic 完整 messages endpoint 原样优先`() {
        val urls = CloudUrls.messageUrls(
            cloudProfile(
                protocol = CloudProtocol.ANTHROPIC_MESSAGES,
                baseUrl = "https://api.anthropic.com/v1/messages",
            ),
        )

        assertEquals("https://api.anthropic.com/v1/messages", urls.first())
    }

    @Test
    fun `模型列表同时给出 v1 与无 v1 候选`() {
        val urls = CloudUrls.modelUrls(cloudProfile(baseUrl = "https://api.example.com"))

        assertEquals(
            listOf(
                "https://api.example.com/v1/models",
                "https://api.example.com/models",
            ),
            urls,
        )
    }

    @Test
    fun `从完整 endpoint 推导模型列表时回到根路径`() {
        val urls = CloudUrls.modelUrls(
            cloudProfile(baseUrl = "https://gw.example.com/v1/chat/completions"),
        )

        assertTrue(urls.contains("https://gw.example.com/v1/models"))
        assertTrue(urls.isNotEmpty())
    }
}
