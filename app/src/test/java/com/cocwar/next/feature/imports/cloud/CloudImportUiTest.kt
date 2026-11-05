package com.cocwar.next.feature.imports.cloud

import android.net.Uri
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.cocwar.next.core.datastore.ThemeMode
import com.cocwar.next.core.ui.theme.CocWarToolTheme
import com.cocwar.next.domain.cloud.CloudPromptSettings
import com.cocwar.next.domain.model.WarType
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * 云端截图通道的 Compose 渲染测试（M4）：
 * 入口按钮（可用/禁用）、隐私确认弹层（服务商/模型/名单数）、无配置引导、上传进度。
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp")
class CloudImportUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `云端识别按钮可见且点击回调`() {
        var clicked = 0
        composeRule.setContent {
            CocWarToolTheme(themeMode = ThemeMode.LIGHT) {
                CloudCaptureSection(onCloudImport = { clicked++ }, cloudBusy = false)
            }
        }

        composeRule.onNodeWithText("从截图识别（云端）").assertIsDisplayed().assertIsEnabled()
        composeRule.onNodeWithText(
            "把游戏截图交给云端 OCR 识别；需要先在设置里配置供应商与 API Key。",
        ).assertIsDisplayed()
        composeRule.onNodeWithText("从截图识别（云端）").performClick()
        assertEquals(1, clicked)
    }

    @Test
    fun `识别进行中按钮禁用`() {
        composeRule.setContent {
            CocWarToolTheme(themeMode = ThemeMode.DARK) {
                CloudCaptureSection(onCloudImport = {}, cloudBusy = true)
            }
        }

        composeRule.onNodeWithText("从截图识别（云端）").assertIsNotEnabled()
    }

    @Test
    fun `隐私确认显示服务商模型与名单数并可确认`() {
        var confirmed = 0
        composeRule.setContent {
            CocWarToolTheme(themeMode = ThemeMode.LIGHT) {
                CloudImportOverlays(
                    state = confirmingState(),
                    onPrivacyConfirm = { confirmed++ },
                    onPrivacyCancel = {},
                    onOpenCloudSettings = {},
                    onErrorDismiss = {},
                )
            }
        }

        composeRule.onNodeWithText("上传截图到云端？").assertIsDisplayed()
        composeRule.onNodeWithText(
            "上传到「DeepSeek」的模型 deepseek-flash",
            substring = true,
        ).assertIsDisplayed()
        composeRule.onNodeWithText("提示词会附带 12 个在册名字", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("上传并识别").performClick()
        assertEquals(1, confirmed)
    }

    @Test
    fun `无配置时弹层引导去设置`() {
        var openedSettings = 0
        var dismissed = 0
        composeRule.setContent {
            CocWarToolTheme(themeMode = ThemeMode.LIGHT) {
                CloudImportOverlays(
                    state = CloudImportUiState.Error(
                        CloudImportError(CloudImportErrorKind.NO_PROFILE),
                    ),
                    onPrivacyConfirm = {},
                    onPrivacyCancel = {},
                    onOpenCloudSettings = { openedSettings++ },
                    onErrorDismiss = { dismissed++ },
                )
            }
        }

        composeRule.onNodeWithText("需要先配置云端识别").assertIsDisplayed()
        composeRule.onNodeWithText(
            "还没有配置云端 OCR 供应商，请先在设置中填写 Base URL、模型与 API Key。",
        ).assertIsDisplayed()
        composeRule.onNodeWithText("去设置").performClick()
        assertEquals(1, openedSettings)

        composeRule.onNodeWithText("取消").performClick()
        assertEquals(1, dismissed)
    }

    @Test
    fun `上传阶段显示进度遮罩`() {
        composeRule.setContent {
            CocWarToolTheme(themeMode = ThemeMode.DARK) {
                CloudImportOverlays(
                    state = CloudImportUiState.Uploading,
                    onPrivacyConfirm = {},
                    onPrivacyCancel = {},
                    onOpenCloudSettings = {},
                    onErrorDismiss = {},
                )
            }
        }

        composeRule.onNodeWithText("正在上传并识别…").assertIsDisplayed()
    }

    private fun confirmingState(): CloudImportUiState.Confirming = CloudImportUiState.Confirming(
        CloudPendingSelection(
            uris = listOf(Uri.parse("content://test/1"), Uri.parse("content://test/2")),
            type = WarType.WAR,
            profile = testCloudProfile(),
            promptSettings = CloudPromptSettings(),
            rosterNameCount = 12,
        ),
    )
}
