package com.cocwar.next.feature.gallery

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.assertCountEquals
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.cocwar.next.core.platform.capture.ScreenshotEntry
import com.cocwar.next.core.ui.theme.CocWarToolTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * 截图图库（PRD FR-11.5）：格式化、空态、列表、删除回调、深色、320dp。
 *
 * 截图存在应用私有目录、系统相册看不到，所以「截完能在图库里找到」就是唯一可用性保证。
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp")
class ScreenshotGalleryTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `captured time is formatted in UTC+8`() {
        // 2026-11-05 21:32:00 +08:00
        val millis = 1_793_885_520_000L
        assertEquals("2026-11-05 21:32", formatCapturedAt(millis))
    }

    @Test
    fun `file size switches unit at 1KB and 1MB`() {
        assertEquals("512 B", formatSize(512))
        assertEquals("1.0 KB", formatSize(1024))
        assertEquals("1.5 KB", formatSize(1536))
        assertEquals("1.0 MB", formatSize(1024L * 1024L))
    }

    @Test
    fun `empty gallery explains how to capture`() {
        setContent(ScreenshotGalleryUiState(entries = emptyList(), loading = false))

        composeRule.onNodeWithText("还没有截图").assertIsDisplayed()
        composeRule.onNodeWithText("截图保存在应用内部，不会进入系统相册。", substring = true)
            .assertIsDisplayed()
    }

    @Test
    fun `list shows captured rows with title count`() {
        setContent(ScreenshotGalleryUiState(entries = ENTRIES, loading = false))

        composeRule.onNodeWithText("截图图库（2 张）").assertIsDisplayed()
        // 组头 + 缩略图信息各一次
        composeRule.onAllNodesWithText("2026-11-05 21:32").assertCountEquals(2)
    }

    @Test
    fun `one scroll capture is shown as a single group`() {
        val batch = (1..3).map {
            ScreenshotEntry("shot_900_0$it.jpg", 1_793_885_520_000L, 1024)
        }
        setContent(ScreenshotGalleryUiState(entries = batch, loading = false))

        // 一个组头 + 三张缩略图，而不是三条互不相关的记录
        composeRule.onNodeWithText("连续截屏 · 共 3 张").assertIsDisplayed()
        composeRule.onAllNodesWithContentDescriptionDelete().assertCountEquals(3)
    }

    @Test
    fun `legacy single screenshot is labelled as single`() {
        setContent(ScreenshotGalleryUiState(entries = ENTRIES, loading = false))

        composeRule.onAllNodesWithText("单张截图").assertCountEquals(2)
    }

    @Test
    fun `delete button reports the file name`() {
        val deleted = mutableListOf<String>()
        setContent(ScreenshotGalleryUiState(entries = ENTRIES, loading = false), onDelete = { deleted += it })

        composeRule.onAllNodesWithContentDescriptionDelete().onFirst().performClick()

        assertEquals(listOf("shot_1.png"), deleted)
    }

    @Test
    fun `renders in dark theme`() {
        setContent(ScreenshotGalleryUiState(entries = ENTRIES, loading = false), darkTheme = true)

        composeRule.onNodeWithText("截图图库（2 张）").assertIsDisplayed()
    }

    @Test
    @Config(sdk = [35], qualifiers = "w320dp-h891dp")
    fun `renders on a 320dp wide screen`() {
        setContent(ScreenshotGalleryUiState(entries = ENTRIES, loading = false))

        composeRule.onNodeWithText("截图图库（2 张）").assertIsDisplayed()
    }

    private fun setContent(
        state: ScreenshotGalleryUiState,
        darkTheme: Boolean = false,
        onDelete: (String) -> Unit = {},
    ) {
        composeRule.setContent {
            CocWarToolTheme(darkTheme = darkTheme) {
                ScreenshotGalleryContent(
                    state = state,
                    onNavigateBack = {},
                    onDelete = onDelete,
                    onChangeKind = { _, _ -> },
                    onFilter = {},
                    imagePath = { null },
                )
            }
        }
    }

    private fun androidx.compose.ui.test.junit4.ComposeContentTestRule.onAllNodesWithContentDescriptionDelete() =
        onAllNodes(androidx.compose.ui.test.hasContentDescription("删除这张截图"))

    private companion object {
        val ENTRIES = listOf(
            ScreenshotEntry("shot_1.png", 1_793_885_520_000L, 2048),
            ScreenshotEntry("shot_2.png", 1_793_885_460_000L, 4096),
        )
    }
}