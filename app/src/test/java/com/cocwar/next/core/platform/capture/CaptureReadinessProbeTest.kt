package com.cocwar.next.core.platform.capture

import android.content.Context
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.cocwar.next.core.platform.GameLauncher
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * 「去截屏」体检探针（PRD FR-11.6）：只把系统事实翻成 [com.cocwar.next.domain.capture.CaptureReadiness]，
 * 不做任何判断。判断在 domain 的决策函数里，这里只管「读得对不对」。
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class CaptureReadinessProbeTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun `系统无障碍里没勾选本应用服务时返回 false`() {
        setEnabledAccessibilityServices("")

        assertFalse(CaptureReadinessProbe.isAccessibilityServiceEnabled(context))
    }

    @Test
    fun `系统无障碍里勾选了本应用服务时返回 true`() {
        setEnabledAccessibilityServices(
            context.packageName + "/" + ScreenshotAccessibilityService::class.java.name,
        )

        assertTrue(CaptureReadinessProbe.isAccessibilityServiceEnabled(context))
    }

    @Test
    fun `体检结果如实反映系统状态不美化`() {
        setEnabledAccessibilityServices(
            context.packageName + "/" + ScreenshotAccessibilityService::class.java.name,
        )

        val readiness = CaptureReadinessProbe.read(
            context = context,
            gameLauncher = FakeGameLauncher(installed = true),
            notificationRequested = true,
        )

        assertTrue(readiness.accessibilityEnabled)
        assertTrue(readiness.gameInstalled)
        assertTrue(readiness.notificationRequested)
        // 服务实例没连上 / 没给悬浮窗权限 / API 35 默认没有通知权限：都如实保留。
        assertFalse(readiness.accessibilityConnected)
        assertFalse(readiness.overlayGranted)
        assertFalse(readiness.notificationsGranted)
    }

    private fun setEnabledAccessibilityServices(value: String) {
        Settings.Secure.putString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
            value,
        )
    }

    private class FakeGameLauncher(private val installed: Boolean) : GameLauncher {
        override fun isInstalled(): Boolean = installed
        override fun launch(): Boolean = installed
    }
}
