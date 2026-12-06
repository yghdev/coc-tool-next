package com.cocwar.next.domain.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * update.json 契约测试（PRD FR-13.5、RL-19）。
 *
 * 期望值全部来自 PRD 的字段表：必填缺任意一项都必须判非法——
 * 宁可检查失败，也不要拿一个校验不了的清单去下载安装包。
 */
class UpdateManifestCodecTest {

    @Test
    fun `完整清单被接受并逐字段还原`() {
        val result = UpdateManifestCodec.decode(VALID)

        assertTrue(result is UpdateManifestResult.Valid)
        val manifest = (result as UpdateManifestResult.Valid).manifest
        assertEquals(33, manifest.versionCode)
        assertEquals("0.13.0-beta.1", manifest.versionName)
        assertEquals(1765000000000L, manifest.publishedAt)
        assertEquals("- 新增应用内更新", manifest.notes)
        assertEquals(5_012_098L, manifest.sizeBytes)
        assertEquals(SHA256, manifest.sha256)
        assertEquals(null, manifest.minSupportedVersionCode)
    }

    @Test
    fun `缺 versionCode 判为非法`() {
        val raw = VALID.replace("\"versionCode\": 33,", "")
        assertInvalid(UpdateManifestCodec.decode(raw))
    }

    @Test
    fun `缺 sha256 判为非法`() {
        val raw = VALID.replace("\"sha256\": \"" + SHA256 + "\",", "")
        assertInvalid(UpdateManifestCodec.decode(raw))
    }

    @Test
    fun `sha256 长度不对判为非法`() {
        val raw = VALID.replace(SHA256, "abc123")
        assertInvalid(UpdateManifestCodec.decode(raw))
    }

    @Test
    fun `apkUrl 不是 https 判为非法`() {
        val raw = VALID.replace("https://example.com/zhanbu.apk", "http://example.com/zhanbu.apk")
        assertInvalid(UpdateManifestCodec.decode(raw))
    }

    @Test
    fun `sizeBytes 非正数判为非法`() {
        val raw = VALID.replace("\"sizeBytes\": 5012098,", "\"sizeBytes\": 0,")
        assertInvalid(UpdateManifestCodec.decode(raw))
    }

    @Test
    fun `不认识的字段被忽略且不影响解码`() {
        val raw = VALID.replaceFirst("{", "{\n  \"channel\": \"beta\",")
        assertTrue(UpdateManifestCodec.decode(raw) is UpdateManifestResult.Valid)
    }

    @Test
    fun `不是 JSON 判为非法而不是抛异常`() {
        assertInvalid(UpdateManifestCodec.decode("<html>404</html>"))
    }

    @Test
    fun `大写十六进制摘要按小写归一`() {
        val raw = VALID.replace(SHA256, SHA256.uppercase())
        val result = UpdateManifestCodec.decode(raw) as UpdateManifestResult.Valid
        assertEquals(SHA256, result.manifest.sha256)
    }

    private fun assertInvalid(result: UpdateManifestResult) {
        assertTrue("期望非法，实际 " + result, result is UpdateManifestResult.Invalid)
    }

    private companion object {
        const val SHA256 = "fff439408526732415a16ef736c260d99623d9afec1f5c9fff9662c8725b9786"

        val VALID = """
            {
              "versionCode": 33,
              "versionName": "0.13.0-beta.1",
              "publishedAt": 1765000000000,
              "notes": "- 新增应用内更新",
              "notesUrl": "https://github.com/yghdev/coc-tool-next/releases",
              "apkUrl": "https://example.com/zhanbu.apk",
              "sizeBytes": 5012098,
              "sha256": "$SHA256",
              "minSupportedVersionCode": null
            }
        """.trimIndent()
    }
}
