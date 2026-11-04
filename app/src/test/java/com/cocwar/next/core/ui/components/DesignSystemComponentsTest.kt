package com.cocwar.next.core.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.cocwar.next.core.ui.preview.ComponentGallery
import com.cocwar.next.core.ui.theme.CocWarPreviewTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * 设计系统组件渲染测试（UI-DESIGN-SPEC 12 响应式 / 13 无障碍 / 14.4 预览要求）。
 *
 * 用 Robolectric + Compose UI Test 在 JVM 上真实组合组件树，验证：
 * - 组件总览在 320dp / 411dp / 800dp 三种宽度、浅色/深色两套主题下都能渲染且关键文案可见；
 * - 语义信息（星数、统计项、状态标签、返回按钮）可被读屏获取。
 *
 * 交互行为（按钮点击 / 弹层回调）在 [DesignSystemInteractionTest] 中验证。
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp")
class DesignSystemComponentsTest {

    @get:Rule
    val composeRule = createComposeRule()

    // ---- 多宽度 × 主题：组件总览 ------------------------------------------

    @Test
    @Config(sdk = [35], qualifiers = "w320dp-h891dp")
    fun `gallery renders at 320dp width without crash`() {
        setGallery(darkTheme = false)

        assertGalleryKeyContentExists()
    }

    @Test
    @Config(sdk = [35], qualifiers = "w411dp-h891dp")
    fun `gallery renders at 411dp width without crash`() {
        setGallery(darkTheme = false)

        assertGalleryKeyContentExists()
    }

    @Test
    @Config(sdk = [35], qualifiers = "w800dp-h891dp")
    fun `gallery renders at 800dp width without crash`() {
        setGallery(darkTheme = false)

        assertGalleryKeyContentExists()
    }

    @Test
    fun `gallery renders in dark theme with all key components`() {
        setGallery(darkTheme = true)

        assertGalleryKeyContentExists()
    }

    // ---- 单组件语义 -------------------------------------------------------

    @Test
    fun `app top bar exposes title, back and action semantics`() {
        composeRule.setContent {
            CocWarPreviewTheme(darkTheme = false) {
                AppTopBar(
                    title = "战报列表",
                    onNavigateBack = {},
                    actions = {
                        IconButton(onClick = {}) {
                            Icon(imageVector = Icons.Outlined.Add, contentDescription = "导入战报")
                        }
                    },
                )
            }
        }

        composeRule.onNodeWithText("战报列表").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("返回").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("导入战报").assertIsDisplayed()
    }

    @Test
    fun `status chip shows every tone label as text`() {
        composeRule.setContent {
            CocWarPreviewTheme(darkTheme = false) {
                Column {
                    StatusChip(label = "未开始", tone = StatusTone.Neutral)
                    StatusChip(label = "已确认", tone = StatusTone.Positive)
                    StatusChip(label = "待确认", tone = StatusTone.Warning)
                    StatusChip(label = "校验失败", tone = StatusTone.Danger)
                    StatusChip(label = "自动匹配", tone = StatusTone.Info)
                    StatusChip(
                        label = "本月",
                        tone = StatusTone.Selected,
                        leadingIcon = Icons.Outlined.Delete,
                    )
                }
            }
        }

        listOf("未开始", "已确认", "待确认", "校验失败", "自动匹配", "本月").forEach { label ->
            composeRule.onNodeWithText(label).assertExists()
        }
    }

    @Test
    fun `star rating semantic description contains label and x of 3 stars`() {
        composeRule.setContent {
            CocWarPreviewTheme(darkTheme = false) {
                Column {
                    StarRating(stars = 2, label = "有效贡献")
                    StarRating(stars = 0, label = "原始攻击星数")
                    StarRating(stars = 3)
                }
            }
        }

        composeRule.onNodeWithContentDescription("有效贡献：2 / 3 星").assertExists()
        composeRule.onNodeWithContentDescription("原始攻击星数：0 / 3 星").assertExists()
        composeRule.onNodeWithContentDescription("3 / 3 星").assertExists()
    }

    @Test
    fun `stat item semantic description contains label value unit and caption`() {
        composeRule.setContent {
            CocWarPreviewTheme(darkTheme = false) {
                StatItem(
                    label = "总星数",
                    value = "87",
                    unit = "星",
                    caption = "有效贡献",
                )
            }
        }

        composeRule.onNodeWithContentDescription("总星数：87星，有效贡献").assertExists()
    }

    @Test
    fun `section header shows title subtitle and action`() {
        composeRule.setContent {
            CocWarPreviewTheme(darkTheme = false) {
                SectionHeader(
                    title = "联赛进度",
                    subtitle = "2026年11月 · 已录 3 / 7 场",
                    action = {
                        TextButton(onClick = {}) {
                            Text(text = "查看全部")
                        }
                    },
                )
            }
        }

        composeRule.onNodeWithText("联赛进度").assertIsDisplayed()
        composeRule.onNodeWithText("2026年11月 · 已录 3 / 7 场").assertExists()
        composeRule.onNodeWithText("查看全部").assertExists()
    }

    @Test
    fun `empty state without action hides the action button`() {
        composeRule.setContent {
            CocWarPreviewTheme(darkTheme = false) {
                EmptyState(
                    title = "本月没有该类型的战报",
                    description = "本月只有联赛战报，切换到联赛即可查看。",
                )
            }
        }

        composeRule.onNodeWithText("本月没有该类型的战报").assertIsDisplayed()
        composeRule.onNodeWithText("去导入").assertDoesNotExist()
    }

    @Test
    fun `loading state shows its message`() {
        composeRule.setContent {
            CocWarPreviewTheme(darkTheme = false) {
                Column {
                    LoadingState(message = "正在读取战报…")
                    LoadingState(message = "正在保存…", compact = true)
                }
            }
        }

        composeRule.onNodeWithText("正在读取战报…").assertIsDisplayed()
        composeRule.onNodeWithText("正在保存…").assertExists()
    }

    // ---- 私有工具 ---------------------------------------------------------

    private fun setGallery(darkTheme: Boolean) {
        composeRule.setContent {
            ComponentGallery(darkTheme = darkTheme)
        }
    }

    private fun assertGalleryKeyContentExists() {
        // 11 个组件各取一处稳定文案 / 语义，确认都已进入组合树（不要求都在首屏可见）。
        composeRule.onNodeWithText("战报列表").assertExists()
        composeRule.onNodeWithText("2026年11月 · 已录 3 / 7 场").assertExists()
        composeRule.onNodeWithText("查看全部").assertExists()
        composeRule.onNodeWithText("导出备份").assertExists()
        composeRule.onNodeWithText("校验失败").assertExists()
        composeRule.onNodeWithText("正在读取战报…").assertExists()
        composeRule.onNodeWithText("本月没有该类型的战报").assertExists()
        composeRule.onNodeWithText("备份文件缺少 events.csv，无法导入。").assertExists()
        composeRule.onNodeWithText("删除这场战报？").assertExists()
        composeRule.onNodeWithContentDescription("有效贡献：2 / 3 星").assertExists()
        composeRule.onNodeWithContentDescription("总星数：87星，有效贡献").assertExists()
    }
}
