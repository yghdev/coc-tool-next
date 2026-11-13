package com.cocwar.next.core.platform

import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * 平台能力（PRD FR-11.3 启动游戏 / FR-11.4 分享）：
 * 未安装时安全失败、装了三个渠道任一即可启动、分享走 ACTION_SEND 且带 chooser。
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class PlatformCapabilitiesTest {

    private val context = ApplicationProvider.getApplicationContext<android.app.Application>()

    @Test
    fun `game launcher reports not installed when no coc package exists`() {
        val launcher = AndroidGameLauncher(context)

        assertFalse(launcher.isInstalled())
        assertFalse("未安装时必须安全返回 false，不抛异常", launcher.launch())
    }

    @Test
    fun `launch intent prefers the first installed channel`() {
        val first = AndroidGameLauncher.COC_PACKAGES.first()
        val picked = AndroidGameLauncher.pickLaunchIntent { packageName ->
            if (packageName == first) Intent(Intent.ACTION_MAIN) else null
        }

        assertEquals(Intent.ACTION_MAIN, picked?.action)
    }

    @Test
    fun `launch intent falls back to a later channel and null when none exist`() {
        val third = AndroidGameLauncher.COC_PACKAGES.last()
        val fallback = AndroidGameLauncher.pickLaunchIntent { packageName ->
            if (packageName == third) Intent("third").apply { data = Uri.parse("a://third") } else null
        }
        assertEquals("third", fallback?.action)

        assertNull(
            "所有渠道都没装时必须返回 null（launch 会安全返回 false）",
            AndroidGameLauncher.pickLaunchIntent { null },
        )
    }

    @Test
    fun `coc package list matches PRD order`() {
        assertEquals(
            listOf(
                "com.supercell.clashofclans",
                "com.supercell.clashofclans.kunlun",
                "com.tencent.tmgp.supercell.clashofclans",
            ),
            AndroidGameLauncher.COC_PACKAGES,
        )
    }

    @Test
    fun `share text starts a chooser with plain text`() {
        val gateway = AndroidShareGateway(context)

        assertTrue(gateway.shareText("报告内容", "分享月报"))

        val started = shadowOf(context).nextStartedActivity
        assertNotNull("必须真的发出 chooser", started)
        assertEquals(Intent.ACTION_CHOOSER, started.action)
        val inner = started.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
        assertNotNull(inner)
        assertEquals(Intent.ACTION_SEND, inner!!.action)
        assertEquals("text/plain", inner.type)
        assertEquals("报告内容", inner.getStringExtra(Intent.EXTRA_TEXT))
    }

    @Test
    fun `share image sends stream with read permission`() {
        val gateway = AndroidShareGateway(context)
        val uri = Uri.parse("content://test/shot.jpg")

        assertTrue(gateway.shareImage(uri, "image/*", "分享截图"))

        val started = shadowOf(context).nextStartedActivity
        val inner = started.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)!!
        assertEquals("image/*", inner.type)
        assertEquals(uri, inner.getParcelableExtra(Intent.EXTRA_STREAM))
        assertNotNull("微信等接收方需要 ClipData 授权", inner.clipData)
        assertTrue(
            inner.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0,
        )
    }

    @Test
    fun `sharing a screenshot group sends every uri with prompt text`() {
        val gateway = AndroidShareGateway(context)
        val uris = listOf(
            Uri.parse("content://test/shot_1.jpg"),
            Uri.parse("content://test/shot_2.jpg"),
        )

        assertTrue(gateway.shareImages(uris, "image/*", "战报提示词", "分享截图组"))

        val started = shadowOf(context).nextStartedActivity
        val inner = started.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)!!
        assertEquals(Intent.ACTION_SEND_MULTIPLE, inner.action)
        assertEquals(uris, inner.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM))
        assertEquals("战报提示词", inner.getStringExtra(Intent.EXTRA_TEXT))
        assertNotNull("多图必须带 ClipData", inner.clipData)
        assertEquals("每个 Uri 都要授权，否则只读得到第一张", 2, inner.clipData!!.itemCount)
        assertEquals(
            uris,
            (0 until inner.clipData!!.itemCount).map { inner.clipData!!.getItemAt(it).uri },
        )
        assertTrue(inner.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
    }

    @Test
    fun `sharing one image with prompt still uses plain send`() {
        val gateway = AndroidShareGateway(context)
        val uri = Uri.parse("content://test/single.jpg")

        assertTrue(gateway.shareImages(listOf(uri), "image/*", "提示词", "分享截图"))

        val inner = shadowOf(context)
            .nextStartedActivity
            .getParcelableExtra<Intent>(Intent.EXTRA_INTENT)!!
        assertEquals(Intent.ACTION_SEND, inner.action)
        assertEquals(uri, inner.getParcelableExtra(Intent.EXTRA_STREAM))
        assertEquals("提示词", inner.getStringExtra(Intent.EXTRA_TEXT))
    }
}
