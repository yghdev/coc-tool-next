package com.cocwar.next.core.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.cocwar.next.core.ui.theme.CocWarPreviewTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * 设计系统组件交互测试（UI-DESIGN-SPEC 9 状态 / 10.2 操作反馈）。
 *
 * 覆盖按钮点击、loading/disabled 不触发（防重复提交）、确认弹层的确认/取消/禁用，
 * 以及空态/错误态的引导动作回调。
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp")
class DesignSystemInteractionTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `primary button click invokes callback`() {
        var clicks = 0
        composeRule.setContent {
            CocWarPreviewTheme(darkTheme = false) {
                PrimaryButton(text = "导出备份", onClick = { clicks++ })
            }
        }

        composeRule.onNodeWithText("导出备份").performClick()
        composeRule.runOnIdle { assertEquals(1, clicks) }
    }

    @Test
    fun `primary button in loading state does not invoke callback`() {
        var clicks = 0
        composeRule.setContent {
            CocWarPreviewTheme(darkTheme = false) {
                PrimaryButton(text = "正在导出…", onClick = { clicks++ }, loading = true)
            }
        }

        composeRule.onNodeWithText("正在导出…").performClick()
        composeRule.runOnIdle { assertEquals(0, clicks) }
    }

    @Test
    fun `tonal primary button click invokes callback`() {
        var clicks = 0
        composeRule.setContent {
            CocWarPreviewTheme(darkTheme = false) {
                PrimaryButton(
                    text = "导出备份",
                    onClick = { clicks++ },
                    tone = PrimaryButtonTone.Tonal,
                )
            }
        }

        composeRule.onNodeWithText("导出备份").performClick()
        composeRule.runOnIdle { assertEquals(1, clicks) }
    }

    @Test
    fun `choice chip exposes selected state and click callback`() {
        var clicks = 0
        composeRule.setContent {
            CocWarPreviewTheme(darkTheme = false) {
                ChoiceChip(
                    label = "首领",
                    selected = true,
                    onClick = { clicks++ },
                )
            }
        }

        composeRule.onNodeWithText("首领").assertIsSelected().performClick()
        composeRule.runOnIdle { assertEquals(1, clicks) }
    }

    @Test
    fun `secondary button click invokes callback`() {
        var clicks = 0
        composeRule.setContent {
            CocWarPreviewTheme(darkTheme = false) {
                SecondaryButton(text = "取消", onClick = { clicks++ })
            }
        }

        composeRule.onNodeWithText("取消").performClick()
        composeRule.runOnIdle { assertEquals(1, clicks) }
    }

    @Test
    fun `destructive confirm dialog shows labels and confirms`() {
        var confirmed = false
        var dismissed = false
        composeRule.setContent {
            CocWarPreviewTheme(darkTheme = false) {
                ConfirmDialog(
                    title = "删除这场战报？",
                    message = "将删除 2 名成员记录与 3 次进攻，可在 5 秒内撤销。",
                    confirmLabel = "删除",
                    onConfirm = { confirmed = true },
                    onDismiss = { dismissed = true },
                    destructive = true,
                )
            }
        }

        composeRule.onNodeWithText("删除这场战报？").assertIsDisplayed()
        composeRule.onNodeWithText("将删除 2 名成员记录与 3 次进攻，可在 5 秒内撤销。").assertExists()
        composeRule.onNodeWithText("删除").performClick()
        composeRule.runOnIdle {
            assertTrue(confirmed)
            assertFalse(dismissed)
        }
    }

    @Test
    fun `confirm dialog cancel invokes dismiss callback`() {
        var confirmed = false
        var dismissed = false
        composeRule.setContent {
            CocWarPreviewTheme(darkTheme = false) {
                ConfirmDialog(
                    title = "删除这场战报？",
                    message = "将删除 2 名成员记录与 3 次进攻，可在 5 秒内撤销。",
                    confirmLabel = "删除",
                    onConfirm = { confirmed = true },
                    onDismiss = { dismissed = true },
                    destructive = true,
                )
            }
        }

        composeRule.onNodeWithText("取消").performClick()
        composeRule.runOnIdle {
            assertTrue(dismissed)
            assertFalse(confirmed)
        }
    }

    @Test
    fun `confirm dialog in dark theme renders destructive labels`() {
        composeRule.setContent {
            CocWarPreviewTheme(darkTheme = true) {
                ConfirmDialog(
                    title = "清空全部数据？",
                    message = "此操作会删除本机全部战报与花名册，建议先导出备份。",
                    confirmLabel = "清空",
                    onConfirm = {},
                    onDismiss = {},
                    destructive = true,
                )
            }
        }

        composeRule.onNodeWithText("清空全部数据？").assertExists()
        composeRule.onNodeWithText("清空").assertExists()
        composeRule.onNodeWithText("取消").assertExists()
    }

    @Test
    fun `disabled confirm button does not invoke confirm callback`() {
        var confirmed = false
        composeRule.setContent {
            CocWarPreviewTheme(darkTheme = false) {
                ConfirmDialog(
                    title = "恢复备份？",
                    message = "将覆盖本机同名战报，请确认已了解影响范围。",
                    confirmLabel = "恢复",
                    onConfirm = { confirmed = true },
                    onDismiss = {},
                    confirmEnabled = false,
                )
            }
        }

        composeRule.onNodeWithText("恢复").performClick()
        composeRule.runOnIdle { assertFalse(confirmed) }
    }

    @Test
    fun `empty state action invokes callback`() {
        var clicks = 0
        composeRule.setContent {
            CocWarPreviewTheme(darkTheme = false) {
                EmptyState(
                    title = "还没有战报",
                    description = "导入第一场战报后，这里会显示列表与统计。",
                    actionLabel = "去导入",
                    onAction = { clicks++ },
                )
            }
        }

        composeRule.onNodeWithText("去导入").performClick()
        composeRule.runOnIdle { assertEquals(1, clicks) }
    }

    @Test
    fun `error state retry invokes callback`() {
        var retries = 0
        composeRule.setContent {
            CocWarPreviewTheme(darkTheme = false) {
                Column {
                    ErrorState(
                        title = "导入失败",
                        message = "备份文件缺少 events.csv，无法导入。",
                        retryLabel = "重新选择文件",
                        onRetry = { retries++ },
                    )
                }
            }
        }

        composeRule.onNodeWithText("导入失败").assertIsDisplayed()
        composeRule.onNodeWithText("重新选择文件").performClick()
        composeRule.runOnIdle { assertEquals(1, retries) }
    }
}
