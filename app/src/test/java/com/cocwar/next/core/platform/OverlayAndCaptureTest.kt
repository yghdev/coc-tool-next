package com.cocwar.next.core.platform

import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.cocwar.next.core.platform.capture.ScreenshotAccessibilityService
import com.cocwar.next.core.platform.overlay.FloatingBallController
import com.cocwar.next.support.assumePosixFileSemantics
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * 悬浮球与无障碍截屏的「可测部分」（PRD FR-11.1 / FR-11.2）。
 *
 * 悬浮窗本身与 `takeScreenshot` 只能真机验证，这里锁定的是：
 * 权限判断、授权跳转、以及截图目录契约（存储信息与图库共用同一个目录）。
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class OverlayAndCaptureTest {

    private val context = ApplicationProvider.getApplicationContext<android.app.Application>()

    @Test
    fun `overlay permission defaults to false and blocks start`() {
        // Robolectric 默认未授予 SYSTEM_ALERT_WINDOW。
        assertFalse(FloatingBallController.canDrawOverlays(context))
        assertFalse("没有悬浮窗权限时不能启动悬浮球", FloatingBallController.start(context))
    }

    @Test
    fun `overlay permission intent targets this package settings page`() {
        val intent = FloatingBallController.overlayPermissionIntent(context)

        assertEquals(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, intent.action)
        assertEquals("package:${context.packageName}", intent.data.toString())
    }

    @Test
    fun `accessibility settings intent opens system page`() {
        assertEquals(
            Settings.ACTION_ACCESSIBILITY_SETTINGS,
            FloatingBallController.accessibilitySettingsIntent().action,
        )
    }

    @Test
    fun `screenshot directory lives under filesDir and matches storage info contract`() {
        val dir = ScreenshotAccessibilityService.screenshotDirectory(context)

        assertEquals("screenshots", ScreenshotAccessibilityService.DIRECTORY_NAME)
        assertEquals(context.filesDir, dir.parentFile)
        // 路径分隔符跨平台不同（Windows 是反斜杠），断言前统一成 `/` 再比。
        assertTrue(
            "图库与存储信息读同一个目录",
            dir.absolutePath.replace('\\', '/').endsWith("/files/screenshots"),
        )
    }

    @Test
    fun `capture service instance is null until the system binds it`() {
        // 未开启无障碍时不能假装可用：调用方据此提示用户去开权限。
        assertEquals(null, ScreenshotAccessibilityService.instance)
    }

    @Test
    fun `gallery exposes screenshots as content uris for the import flow`() {
        // FileProvider 内部用「根目录 + /」做前缀匹配，Windows 分隔符匹配不上，见 assumePosixFileSemantics。
        assumePosixFileSemantics("FileProvider 授权路径匹配")

        val gallery = com.cocwar.next.core.platform.capture.AndroidScreenshotGallery(context)
        val dir = com.cocwar.next.core.platform.capture.ScreenshotAccessibilityService
            .screenshotDirectory(context).apply { mkdirs() }
        val file = java.io.File(dir, "shot_test.png").apply { writeBytes(ByteArray(8)) }

        val uris = gallery.urisOf(listOf(file.name, "missing.png", "../escape.png"))

        assertEquals(1, uris.size)
        assertEquals("content", uris.first().scheme)
        assertEquals("${context.packageName}.fileprovider", uris.first().authority)
    }
}
