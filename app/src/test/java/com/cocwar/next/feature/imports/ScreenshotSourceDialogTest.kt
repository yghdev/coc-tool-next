package com.cocwar.next.feature.imports

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.cocwar.next.core.datastore.ThemeMode
import com.cocwar.next.core.ui.theme.CocWarToolTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * 截图来源选择（替代原先三个并排入口）。
 *
 * 三个来源对用户是同一件事，弹层里必须一次说清各自区别与代价：
 * 图库是应用内、相册是系统、分享是「不经过本应用上传」。
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp")
class ScreenshotSourceDialogTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `shows three distinct sources with hints`() {
        setContent()

        composeRule.onNodeWithText("选择截图来源").assertIsDisplayed()
        composeRule.onNodeWithText("从截图图库选择").assertIsDisplayed()
        composeRule.onNodeWithText("滚动截屏保存在应用内部，系统相册看不到").assertIsDisplayed()
        composeRule.onNodeWithText("从系统相册选择").assertIsDisplayed()
        composeRule.onNodeWithText("分享给外部 AI").assertIsDisplayed()
        composeRule.onNodeWithText("用其他应用识别，不经过本应用上传").assertIsDisplayed()
    }

    @Test
    fun `each option fires its own callback`() {
        var gallery = 0
        var album = 0
        var share = 0
        setContent(
            onGallery = { gallery++ },
            onAlbum = { album++ },
            onShare = { share++ },
        )

        composeRule.onNodeWithText("从截图图库选择").performClick()
        composeRule.onNodeWithText("从系统相册选择").performClick()
        composeRule.onNodeWithText("分享给外部 AI").performClick()

        assertEquals(1, gallery)
        assertEquals(1, album)
        assertEquals(1, share)
    }

    @Test
    fun `cancel dismisses without choosing`() {
        var dismissed = 0
        composeRule.setContent {
            CocWarToolTheme(themeMode = ThemeMode.DARK) {
                ScreenshotSourceDialog(
                    onPickFromGallery = {},
                    onPickFromAlbum = {},
                    onShareToExternal = {},
                    onDismiss = { dismissed++ },
                )
            }
        }

        composeRule.onNodeWithText("取消").performClick()

        assertEquals(1, dismissed)
    }

    private fun setContent(
        onGallery: () -> Unit = {},
        onAlbum: () -> Unit = {},
        onShare: () -> Unit = {},
    ) {
        composeRule.setContent {
            CocWarToolTheme(themeMode = ThemeMode.LIGHT) {
                ScreenshotSourceDialog(
                    onPickFromGallery = onGallery,
                    onPickFromAlbum = onAlbum,
                    onShareToExternal = onShare,
                    onDismiss = {},
                )
            }
        }
    }
}
