package com.cocwar.next.feature.settings

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.cocwar.next.core.datastore.ThemeMode
import com.cocwar.next.core.ui.theme.CocWarToolTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * 设置 → 在线识别 Key（FR-7.2）。
 *
 * 只测无状态的 [OcrKeysContent]：状态与回调都由测试注入，
 * 因此不需要启动 Hilt，也不会真的读写加密存储。
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp")
class OcrKeysScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `未配置时给出待配置状态与保存入口`() {
        setContent(state = OcrKeysUiState(dashscopeConfigured = false))

        composeRule.onNodeWithText("在线识别 Key").assertIsDisplayed()
        composeRule.onNodeWithText("待配置").assertIsDisplayed()
        composeRule.onNodeWithText("未配置").assertIsDisplayed()
        composeRule.onNodeWithText("保存").assertExists()
    }

    @Test
    fun `已配置时给出可用状态并允许清除`() {
        setContent(state = OcrKeysUiState(dashscopeConfigured = true))

        composeRule.onNodeWithText("可用").assertIsDisplayed()
        composeRule.onNodeWithText("已配置").assertIsDisplayed()
        composeRule.onNodeWithText("清除").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `输入 Key 后点保存把明文交给上层`() {
        val saved = mutableListOf<String>()
        setContent(state = OcrKeysUiState(), onSave = { saved += it })

        composeRule.onNodeWithText("粘贴在百炼控制台创建的 API Key").performTextInput("sk-test")
        composeRule.onNodeWithText("保存").performClick()

        assertEquals(listOf("sk-test"), saved)
    }

    @Test
    fun `清除需要二次确认`() {
        var cleared = 0
        setContent(state = OcrKeysUiState(dashscopeConfigured = true), onClear = { cleared++ })

        composeRule.onNodeWithText("清除").performScrollTo().performClick()
        composeRule.onNodeWithText("清除 API Key？").assertIsDisplayed()
        assertEquals(0, cleared)

        // 对话框的确认按钮与卡片按钮同名，取最后一个（对话框后绘制）。
        composeRule.onAllNodesWithText("清除").onLast().performClick()
        assertEquals(1, cleared)
    }

    @Test
    fun `渲染隐私说明与不配置也能用的替代路径`() {
        setContent(state = OcrKeysUiState())

        composeRule.onNodeWithText("只上传裁剪后的表格图").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("不配置也能用").assertIsDisplayed()
    }

    @Test
    @Config(sdk = [35], qualifiers = "w320dp-h891dp")
    fun `320dp 小屏也能渲染`() {
        setContent(state = OcrKeysUiState(dashscopeConfigured = true))

        composeRule.onNodeWithText("在线识别 Key").assertIsDisplayed()
    }

    private fun setContent(
        state: OcrKeysUiState,
        darkTheme: Boolean = false,
        onSave: (String) -> Unit = {},
        onClear: () -> Unit = {},
    ) {
        composeRule.setContent {
            CocWarToolTheme(themeMode = if (darkTheme) ThemeMode.DARK else ThemeMode.LIGHT) {
                OcrKeysContent(
                    state = state,
                    messageId = null,
                    onNavigateBack = {},
                    onSave = onSave,
                    onClear = onClear,
                )
            }
        }
    }
}
