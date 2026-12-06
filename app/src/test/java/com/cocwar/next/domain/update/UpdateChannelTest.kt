package com.cocwar.next.domain.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 更新渠道与清单地址（PRD FR-13.5 / 13.6）。
 *
 * 这两处一旦错了，表现是「稳定版用户收到 beta」或「检查永远 404」，
 * 而且都不会在界面上报错，所以单独锁住。
 */
class UpdateChannelTest {

    @Test
    fun `预发布版本默认收预览版`() {
        assertEquals(UpdateChannel.BETA, UpdateChannel.defaultFor("0.13.0-beta.1"))
        assertEquals(UpdateChannel.BETA, UpdateChannel.defaultFor("0.13.0-alpha.2"))
        assertEquals(UpdateChannel.BETA, UpdateChannel.defaultFor("0.13.0-rc.1"))
        assertEquals(UpdateChannel.BETA, UpdateChannel.defaultFor("0.13.0-preview.1"))
        assertEquals(UpdateChannel.BETA, UpdateChannel.defaultFor("0.13.0-dev"))
    }

    @Test
    fun `正式版本默认只收稳定版`() {
        assertEquals(UpdateChannel.STABLE, UpdateChannel.defaultFor("0.13.0"))
        assertEquals(UpdateChannel.STABLE, UpdateChannel.defaultFor("1.2.3"))
    }

    @Test
    fun `未知或损坏的偏好按跟随安装包处理`() {
        assertNull(UpdateChannel.fromWireValue(null))
        assertNull(UpdateChannel.fromWireValue(""))
        assertNull(UpdateChannel.fromWireValue("nightly"))
        assertEquals(UpdateChannel.STABLE, UpdateChannel.fromWireValue("stable"))
        assertEquals(UpdateChannel.BETA, UpdateChannel.fromWireValue("beta"))
    }

    @Test
    fun `两条渠道各读自己的固定清单`() {
        assertTrueUrlEndsWith(UpdateChannel.STABLE, "update.json")
        assertTrueUrlEndsWith(UpdateChannel.BETA, "update-beta.json")
    }

    private fun assertTrueUrlEndsWith(channel: UpdateChannel, fileName: String) {
        val url = UpdateManifestUrls.of(channel)
        assertEquals(UpdateManifestUrls.BASE + fileName, url)
        assertTrue(url.startsWith("https://"))
    }
}
