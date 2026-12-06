package com.cocwar.next.domain.update

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 仓库里真正要发出去的清单必须能被客户端解码（PRD FR-13.5 / 12.2）。
 *
 * 这条锁的价值在于：发版时人手改清单，很容易漏字段或把 sha256 写成大写/短了，
 * 客户端到时候只会「检查失败」，而发版的人当场看不出来。这里在 CI 里直接读文件验证。
 */
class UpdateManifestFileTest {

    @Test
    fun `仓库里的预览版清单能被客户端解码`() {
        val file = File("../docs/update-beta.json")
        assertTrue("找不到 " + file.absolutePath, file.isFile)

        val result = UpdateManifestCodec.decode(file.readText())
        assertTrue("清单不合法：" + result, result is UpdateManifestResult.Valid)

        val manifest = (result as UpdateManifestResult.Valid).manifest
        assertEquals(33, manifest.versionCode)
        assertEquals("0.13.0-beta.1", manifest.versionName)
        assertTrue(manifest.apkUrl.startsWith("https://"))
        assertTrue(manifest.sizeBytes > 0)
        assertEquals(64, manifest.sha256.length)
    }

    /**
     * 稳定版清单只有在首个正式版发布后才存在；一旦存在，就绝不能再指向 beta。
     * 否则「只检查正式版」的承诺会在这里被悄悄破坏。
     */
    @Test
    fun `稳定版清单若存在必须是正式版`() {
        val file = File("../docs/update.json")
        if (!file.isFile) return

        val result = UpdateManifestCodec.decode(file.readText())
        assertTrue("清单不合法：" + result, result is UpdateManifestResult.Valid)
        val manifest = (result as UpdateManifestResult.Valid).manifest
        assertTrue("稳定版清单不能指向预览版：" + manifest.versionName, !UpdateChannel.isPreRelease(manifest.versionName))
    }
}
