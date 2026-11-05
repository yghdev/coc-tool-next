package com.cocwar.next.feature.cloudsettings

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.cocwar.next.core.ui.theme.CocWarToolTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * 云端 OCR 设置页内容层渲染测试（Robolectric，JVM 真组合）。
 *
 * 覆盖：供应商总览（浅/深）、无配置空态、编辑表单、320dp 小屏；
 * 只喂静态状态与 no-op actions，不触发网络/DataStore。
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w411dp-h1600dp")
class CloudSettingsContentTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `overview renders providers and prompt section in light theme`() {
        render(state = cloudSettingsContent(), darkTheme = false)

        composeRule.onNodeWithText("云端 OCR").assertIsDisplayed()
        composeRule.onNodeWithText("供应商配置").assertIsDisplayed()
        composeRule.onNodeWithText("DeepSeek").assertIsDisplayed()
        composeRule.onNodeWithText("已保存 Key").assertIsDisplayed()
        composeRule.onNodeWithText("当前").assertIsDisplayed()
        composeRule.onNodeWithText("新增供应商").assertIsDisplayed()
        composeRule.onNodeWithText("提示词").assertIsDisplayed()
        composeRule.onNodeWithText("保存提示词").assertIsDisplayed()
    }

    @Test
    fun `overview renders in dark theme`() {
        render(state = cloudSettingsContent(), darkTheme = true)

        composeRule.onNodeWithText("云端 OCR").assertIsDisplayed()
        composeRule.onNodeWithText("供应商配置").assertIsDisplayed()
        composeRule.onNodeWithText("DeepSeek").assertIsDisplayed()
    }

    @Test
    fun `empty profile list shows neutral empty state`() {
        render(
            state = cloudSettingsContent(profiles = emptyList(), activeProfileId = null, keyStatus = emptyMap()),
            darkTheme = false,
        )

        composeRule.onNodeWithText("还没有供应商配置").assertIsDisplayed()
        composeRule.onNodeWithText("新增供应商").assertIsDisplayed()
    }

    @Test
    fun `editor renders form fields and fallback effort hint`() {
        render(
            state = cloudSettingsContent(
                editor = profileEditor(draft = draftOf(), isNew = true, hasApiKey = false),
            ),
            darkTheme = false,
        )

        composeRule.onNodeWithText("新增供应商").assertIsDisplayed()
        composeRule.onNodeWithText("名称").assertIsDisplayed()
        composeRule.onNodeWithText("协议").assertIsDisplayed()
        composeRule.onNodeWithText("Base URL").assertIsDisplayed()
        composeRule.onNodeWithText("API Key").assertIsDisplayed()
        composeRule.onNodeWithText("获取模型").assertIsDisplayed()
        composeRule.onNodeWithText("测试连接").assertIsDisplayed()
        composeRule.onNodeWithText("接口未声明思考强度，可手动尝试常用级别。").assertIsDisplayed()
        composeRule.onNodeWithText("保存供应商").assertIsDisplayed()
    }

    @Test
    @Config(sdk = [35], qualifiers = "w320dp-h1600dp")
    fun `editor renders on a 320dp wide screen`() {
        render(
            state = cloudSettingsContent(
                editor = profileEditor(draft = draftOf(), isNew = false, hasApiKey = true),
            ),
            darkTheme = false,
        )

        composeRule.onNodeWithText("编辑供应商").assertIsDisplayed()
        composeRule.onNodeWithText("保存供应商").assertIsDisplayed()
        composeRule.onNodeWithText("已保存，输入新值可替换（不会读回明文）").assertIsDisplayed()
    }

    private fun render(state: CloudSettingsUiState, darkTheme: Boolean) {
        composeRule.setContent {
            CocWarToolTheme(darkTheme = darkTheme) {
                CloudSettingsContent(
                    state = state,
                    actions = CloudSettingsActions(),
                )
            }
        }
    }
}
