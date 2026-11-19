package com.cocwar.next.feature.eventlist

import android.provider.Settings
import androidx.compose.foundation.clickable
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.cocwar.next.core.datastore.ThemeMode
import com.cocwar.next.core.platform.capture.ScreenshotAccessibilityService
import com.cocwar.next.core.ui.theme.CocWarToolTheme
import com.cocwar.next.domain.capture.ScreenshotToolItem
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSettings

/**
 * 战报页「去截屏」入口的接线（PRD FR-11.6）。
 *
 * 「缺哪项 → 去哪」的矩阵在 [com.cocwar.next.domain.capture.CaptureLaunchDecisionTest]，
 * 这里只钉住最容易写错的一段：**体检读的是系统真实状态**，然后按决策把缺项带去工具页高亮。
 * 真机行为（悬浮球真的出现、游戏真的拉起）只在模拟器验收，不能由本测试推断。
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp")
class CaptureEntryTest {

    @get:Rule
    val composeRule = createComposeRule()

    private var openedCount = 0
    private var openedTool: ScreenshotToolItem? = null

    @After
    fun tearDown() {
        ShadowSettings.setCanDrawOverlays(false)
    }

    @Test
    fun `缺悬浮窗权限时进工具页并高亮悬浮球`() {
        // Robolectric 默认没有悬浮窗权限，等价于用户第一次点这个入口。
        setHost()

        composeRule.onNodeWithText(ENTRY_LABEL).performClick()

        composeRule.waitUntil(WAIT_TIMEOUT_MILLIS) { openedCount == 1 }
        assertEquals(1, openedCount)
        assertEquals(ScreenshotToolItem.OVERLAY_BALL, openedTool)
    }

    @Test
    fun `有悬浮窗但无障碍没开时高亮无障碍截屏`() {
        ShadowSettings.setCanDrawOverlays(true)
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        Settings.Secure.putString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
            "",
        )
        setHost()

        composeRule.onNodeWithText(ENTRY_LABEL).performClick()

        composeRule.waitUntil(WAIT_TIMEOUT_MILLIS) { openedCount == 1 }
        assertEquals(ScreenshotToolItem.ACCESSIBILITY_CAPTURE, openedTool)
    }

    @Test
    fun `无障碍已启用但服务没连上时仍高亮无障碍截屏`() {
        ShadowSettings.setCanDrawOverlays(true)
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        Settings.Secure.putString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
            context.packageName + "/" + ScreenshotAccessibilityService::class.java.name,
        )
        setHost()

        composeRule.onNodeWithText(ENTRY_LABEL).performClick()

        // 服务实例在单测里永远是 null（真机由系统绑定），所以这一步仍然停在无障碍项，
        // 而不是误判成「已开启可以截屏」。
        composeRule.waitUntil(WAIT_TIMEOUT_MILLIS) { openedCount == 1 }
        assertEquals(ScreenshotToolItem.ACCESSIBILITY_CAPTURE, openedTool)
    }

    private fun setHost() {
        composeRule.setContent {
            CocWarToolTheme(themeMode = ThemeMode.LIGHT) {
                val entry = rememberCaptureEntry(
                    onOpenTools = { tool ->
                        openedCount++
                        openedTool = tool
                    },
                )
                Text(
                    text = ENTRY_LABEL,
                    modifier = Modifier.clickable { entry.onClick() },
                )
            }
        }
    }

    private companion object {
        const val ENTRY_LABEL = "去截屏"
        const val WAIT_TIMEOUT_MILLIS = 5_000L
    }
}
