package com.cocwar.next.feature.settings

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.cocwar.next.core.datastore.ThemeMode
import com.cocwar.next.core.ui.theme.CocWarToolTheme
import com.cocwar.next.domain.capture.ScreenshotToolItem
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * 截图工具独立页（从设置页拆出来的）。
 *
 * 拆页目的：这几项都是系统级权限、说明文字多，塞在设置列表里会让设置页无限变长。
 * v0.13 起页面顶部多了一张概览卡，正文整体下移，因此下半页的断言先滚动再检查。
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp")
class ScreenshotToolsScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `groups floating ball, accessibility and gallery`() {
        setContent()

        composeRule.onNodeWithText("截图工具").assertIsDisplayed()
        // 概览条与分区卡都会出现「无障碍截屏」：标题只断言存在，避免节点重复。
        composeRule.onAllNodesWithText("无障碍截屏").onFirst().assertIsDisplayed()
        composeRule.onNodeWithText("打开截图图库").assertExists()
    }

    @Test
    fun `explains that permissions must be enabled manually`() {
        setContent()

        composeRule.onNodeWithText("悬浮窗权限").assertExists()
        composeRule.onNodeWithText("未授予").assertExists()
        composeRule.onNodeWithText("打开无障碍设置").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("测试截屏").assertIsDisplayed()
        composeRule.onNodeWithText("长按悬浮球前需要先开启；更新 App 后系统会自动关闭，需要重新开启一次。")
            .assertExists()
    }

    @Test
    fun `intro card summarises the three prerequisites`() {
        setContent()

        composeRule.onNodeWithText("截屏 → 导入，三步走通").assertIsDisplayed()
        composeRule.onNodeWithText("还差一步").assertIsDisplayed()
    }

    @Test
    fun `gallery button opens the gallery`() {
        var opened = 0
        setContent(onOpenGallery = { opened++ })

        composeRule.onNodeWithText("打开截图图库").performScrollTo().performClick()

        assertEquals(1, opened)
    }

    @Test
    fun `renders in dark theme`() {
        setContent(darkTheme = true)

        composeRule.onAllNodesWithText("无障碍截屏").onFirst().assertIsDisplayed()
    }

    @Test
    @Config(sdk = [35], qualifiers = "w320dp-h891dp")
    fun `renders on a 320dp screen`() {
        setContent()

        composeRule.onAllNodesWithText("无障碍截屏").onFirst().assertIsDisplayed()
    }

    @Test
    fun `从去截屏进来时把缺的悬浮窗项高亮并给说明条`() {
        setContent(highlight = ScreenshotToolItem.OVERLAY_BALL)

        composeRule
            .onNodeWithText("还差「显示在其他应用上层」权限：打开下面的开关，系统会先跳到授权页。")
            .assertExists()
        // 从设置页正常进入时不应该出现引导说明条。
        composeRule.onNodeWithText("无障碍截屏还没开启：点下面的「打开无障碍设置」，找到「战簿截屏」并开启。")
            .assertDoesNotExist()
    }

    @Test
    fun `高亮无障碍时说明条说明要手动开启`() {
        setContent(highlight = ScreenshotToolItem.ACCESSIBILITY_CAPTURE)

        composeRule
            .onNodeWithText("无障碍截屏还没开启：点下面的「打开无障碍设置」，找到「战簿截屏」并开启。")
            .assertExists()
    }

    private fun setContent(
        darkTheme: Boolean = false,
        onOpenGallery: () -> Unit = {},
        highlight: ScreenshotToolItem? = null,
    ) {
        composeRule.setContent {
            CocWarToolTheme(themeMode = if (darkTheme) ThemeMode.DARK else ThemeMode.LIGHT) {
                ScreenshotToolsScreen(
                    onNavigateBack = {},
                    onOpenGallery = onOpenGallery,
                    highlight = highlight,
                )
            }
        }
    }
}
