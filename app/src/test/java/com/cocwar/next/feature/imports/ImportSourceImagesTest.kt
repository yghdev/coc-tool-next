package com.cocwar.next.feature.imports

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.cocwar.next.core.ui.theme.CocWarToolTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * OCR 原图对照（UI-DESIGN-SPEC 7.7）：缩略图区标题/提示、点击回调、空列表不渲染。
 *
 * 原图解码在 Robolectric 下可能拿不到真实像素，因此只断言「壳」与交互，
 * 不依赖位图内容；失败时组件显示「无法预览」由实现保证。
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp")
class ImportSourceImagesTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `empty list renders nothing`() {
        composeRule.setContent {
            CocWarToolTheme {
                SourceImageStrip(uris = emptyList(), onOpen = {})
            }
        }

        composeRule.onNodeWithText("原图对照（0 张）").assertDoesNotExist()
    }

    @Test
    fun `strip shows title count and hint`() {
        composeRule.setContent {
            CocWarToolTheme {
                SourceImageStrip(uris = FAKE_URIS, onOpen = {})
            }
        }

        composeRule.onNodeWithText("原图对照（2 张）").assertIsDisplayed()
        composeRule.onNodeWithText("原图 1").assertIsDisplayed()
        composeRule.onNodeWithText("原图 2").assertIsDisplayed()
    }

    @Test
    fun `tapping thumbnail reports its index`() {
        val opened = mutableListOf<Int>()
        composeRule.setContent {
            CocWarToolTheme {
                SourceImageStrip(uris = FAKE_URIS, onOpen = { opened += it })
            }
        }

        composeRule.onNodeWithContentDescription("原图 2").performClick()

        assertEquals(listOf(1), opened)
    }

    @Test
    @Config(sdk = [35], qualifiers = "w320dp-h891dp")
    fun `strip renders on a 320dp wide screen`() {
        composeRule.setContent {
            CocWarToolTheme {
                SourceImageStrip(uris = FAKE_URIS, onOpen = {})
            }
        }

        composeRule.onNodeWithText("原图对照（2 张）").assertIsDisplayed()
    }

    @Test
    fun `viewer starts at requested index and switches images`() {
        composeRule.setContent {
            CocWarToolTheme {
                SourceImageViewer(uris = FAKE_URIS, initialIndex = 0, onDismiss = {})
            }
        }

        composeRule.onNodeWithText("第 1 / 2 张").assertIsDisplayed()
        composeRule.onNodeWithText("下一张").performClick()
        // 曾经用普通局部变量存 index，点了不重组；这条断言锁住「能翻页」。
        composeRule.onNodeWithText("第 2 / 2 张").assertIsDisplayed()
        composeRule.onNodeWithText("上一张").performClick()
        composeRule.onNodeWithText("第 1 / 2 张").assertIsDisplayed()
    }

    @Test
    fun `viewer opens at the tapped image`() {
        composeRule.setContent {
            CocWarToolTheme {
                SourceImageViewer(uris = FAKE_URIS, initialIndex = 1, onDismiss = {})
            }
        }

        composeRule.onNodeWithText("第 2 / 2 张").assertIsDisplayed()
    }

    private companion object {
        val FAKE_URIS = listOf(
            android.net.Uri.parse("content://test/image-1.jpg"),
            android.net.Uri.parse("content://test/image-2.jpg"),
        )
    }
}
