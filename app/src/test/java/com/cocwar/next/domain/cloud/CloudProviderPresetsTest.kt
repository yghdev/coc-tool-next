package com.cocwar.next.domain.cloud

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 预置服务商：URL/协议/模型必须自洽，否则用户点一下就得到 404。 */
class CloudProviderPresetsTest {

    @Test
    fun `presets cover the common providers in display order`() {
        assertEquals(
            listOf("deepseek", "qwen", "openai", "anthropic"),
            CloudProviderPresets.ALL.map { it.id },
        )
    }

    @Test
    fun `every preset uses https and a non blank model`() {
        CloudProviderPresets.ALL.forEach { preset ->
            assertTrue("${preset.name} 必须 https", preset.baseUrl.startsWith("https://"))
            assertTrue("${preset.name} 模型不能为空", preset.model.isNotBlank())
        }
    }

    @Test
    fun `ids are unique and names are unique`() {
        assertEquals(
            CloudProviderPresets.ALL.size,
            CloudProviderPresets.ALL.map { it.id }.distinct().size,
        )
        assertEquals(
            CloudProviderPresets.ALL.size,
            CloudProviderPresets.ALL.map { it.name }.distinct().size,
        )
    }

    @Test
    fun `anthropic uses its own protocol while openai compatible ones share chat`() {
        assertEquals(CloudProtocol.ANTHROPIC_MESSAGES, CloudProviderPresets.ANTHROPIC.protocol)
        listOf(CloudProviderPresets.DEEPSEEK, CloudProviderPresets.QWEN, CloudProviderPresets.OPENAI)
            .forEach { assertEquals(CloudProtocol.OPENAI_CHAT, it.protocol) }
    }

    @Test
    fun `deepseek preset matches the verified endpoint`() {
        assertEquals("https://api.deepseek.com/v1", CloudProviderPresets.DEEPSEEK.baseUrl)
        assertEquals("deepseek-chat", CloudProviderPresets.DEEPSEEK.model)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `rejects plain http preset`() {
        CloudProviderPreset("x", "X", CloudProtocol.OPENAI_CHAT, "http://insecure", "m")
    }
}
