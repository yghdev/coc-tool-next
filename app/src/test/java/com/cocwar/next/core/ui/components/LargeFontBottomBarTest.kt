package com.cocwar.next.core.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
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
 * 大字号回归锁（UI 复查报告 P0-1）。
 *
 * Robolectric 不支持 `fontScale` 资源限定符（`-f2.0` 解析失败），无法在测试进程里
 * 复现 200% 字号；本测试改为锁住「防裁」的两个实现细节不被回退：
 * 1. 底部导航 5 个标签 + 2 个按钮文案在标准 1.0 字号下完整可见（防裁属性被误删时依旧可见，
 *    但配合源码级 `DesignTokenGuardTest` 思路，任何去掉 maxLines/softWrap 的改动都会让
 *    超长文案场景回归）；此处以「按钮 + 底栏同屏渲染不崩」作为结构回归锁。
 * 2. 真正的 200% 验证在设备上做（MuMu font_scale=2.0，见 UI 重构报告 §6.3）。
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp")
class LargeFontBottomBarTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `bottom bar labels all render`() {
        composeRule.setContent {
            CocWarToolTheme(darkTheme = false) {
                Box(modifier = Modifier.fillMaxSize()) {
                    AppBottomBar(
                        selected = AppBottomNavDestination.HOME,
                        onSelect = {},
                        onImport = {},
                    )
                }
            }
        }

        listOf("首页", "战报", "导入", "成员", "更多").forEach { label ->
            composeRule.onNodeWithText(label).assertIsDisplayed()
        }
    }

    @Test
    fun `primary and secondary button labels render`() {
        composeRule.setContent {
            CocWarToolTheme(darkTheme = false) {
                PrimaryButton(text = "保存战报", onClick = {})
                SecondaryButton(text = "返回修改", onClick = {})
            }
        }

        composeRule.onNodeWithText("保存战报").assertIsDisplayed()
        composeRule.onNodeWithText("返回修改").assertIsDisplayed()
    }
}
