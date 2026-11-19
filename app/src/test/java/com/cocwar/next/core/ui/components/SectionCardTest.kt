package com.cocwar.next.core.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.cocwar.next.core.ui.theme.CocWarSpacingDefault
import com.cocwar.next.core.ui.theme.CocWarToolTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * 白卡与卡内嵌容器（UI-DESIGN-SPEC v2.0 §4.4「卡片最多两层」）。
 *
 * 覆盖：标题 / 内容 / 右侧操作 / 二级填充容器渲染，以及浅色、深色与 320dp 小屏下的可见性。
 * 样式（圆角、描边、底色）由 Token 决定，测试只锁结构与可达性。
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp")
class SectionCardTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `renders title and content`() {
        composeRule.setContent {
            CocWarToolTheme(darkTheme = false) {
                SectionCard(title = "本月概况") {
                    Text(text = "已录场次 3")
                }
            }
        }

        composeRule.onNodeWithText("本月概况").assertIsDisplayed()
        composeRule.onNodeWithText("已录场次 3").assertIsDisplayed()
    }

    @Test
    fun `trailing action is clickable`() {
        var clicks = 0
        composeRule.setContent {
            CocWarToolTheme(darkTheme = false) {
                SectionCard(
                    title = "本月概况",
                    trailing = {
                        TextButton(onClick = { clicks++ }) { Text(text = "全部") }
                    },
                ) {
                    Text(text = "内容")
                }
            }
        }

        composeRule.onNodeWithText("全部").performClick()

        assertEquals(1, clicks)
    }

    @Test
    fun `inset container renders second level content without a nested card`() {
        composeRule.setContent {
            CocWarToolTheme(darkTheme = false) {
                SectionCard(title = "分组") {
                    Column {
                        InsetContainer {
                            Text(text = "内嵌说明")
                        }
                    }
                }
            }
        }

        composeRule.onNodeWithText("内嵌说明").assertIsDisplayed()
    }

    @Test
    fun `列表行间分隔线左内缩 16dp、页面级分割线拉满`() {
        // UI-DESIGN-SPEC 4.1.1 / 7.8：行间 1px 分隔线内缩，页面级分割线不内缩。
        assertEquals(16.dp, rowDividerStartInset(inset = true, spacing = CocWarSpacingDefault))
        assertEquals(0.dp, rowDividerStartInset(inset = false, spacing = CocWarSpacingDefault))
    }

    @Test
    fun `inset row divider renders between rows in dark theme`() {
        composeRule.setContent {
            CocWarToolTheme(darkTheme = true) {
                SectionCard(title = "分组") {
                    Text(text = "第一行")
                    SectionDivider(inset = true)
                    Text(text = "第二行")
                }
            }
        }

        composeRule.onNodeWithText("第一行").assertIsDisplayed()
        composeRule.onNodeWithText("第二行").assertIsDisplayed()
    }

    @Test
    fun `divider and card render in dark theme`() {
        composeRule.setContent {
            CocWarToolTheme(darkTheme = true) {
                SectionCard(title = "深色卡片") {
                    Text(text = "内容")
                    SectionDivider()
                }
            }
        }

        composeRule.onNodeWithText("深色卡片").assertIsDisplayed()
        composeRule.onNodeWithText("内容").assertIsDisplayed()
    }

    @Test
    @Config(sdk = [35], qualifiers = "w320dp-h891dp")
    fun `renders on a 320dp wide screen`() {
        composeRule.setContent {
            CocWarToolTheme(darkTheme = false) {
                SectionCard(title = "320dp") {
                    Text(text = "小屏内容")
                }
            }
        }

        composeRule.onNodeWithText("320dp").assertIsDisplayed()
        composeRule.onNodeWithText("小屏内容").assertIsDisplayed()
    }
}
