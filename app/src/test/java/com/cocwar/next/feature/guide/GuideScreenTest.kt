package com.cocwar.next.feature.guide

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.cocwar.next.core.datastore.ThemeMode
import com.cocwar.next.core.ui.theme.CocWarToolTheme
import com.cocwar.next.domain.guide.GuideContent
import com.cocwar.next.domain.guide.GuideEntry
import com.cocwar.next.domain.guide.GuideSection
import com.cocwar.next.feature.settings.SettingsContent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * 使用说明页渲染测试（PRD FR-12 / FR-12.2）。
 *
 * 内容层用固定 fixture 保证断言稳定；另用真实 [GuideContent.sections]
 * 验证「五类以上区块都能滚动到并显示」，防止 domain 文案与 UI 脱节。
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp")
class GuideScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    private var backClicks = 0

    private val sampleSections = listOf(
        GuideSection(
            title = "开始使用",
            entries = listOf(
                GuideEntry.Paragraph("先导入一场战报，再在预览页核对成员身份与数值。"),
                GuideEntry.Term("出刀", "该场至少有一次摧毁率大于 0 的进攻。"),
            ),
        ),
        GuideSection(
            title = GuideContent.KNOWN_LIMITATIONS_TITLE,
            entries = listOf(
                GuideEntry.Paragraph("本工具不做截图识别：截图要先由外部 AI 转成 CSV。"),
            ),
        ),
    )

    @Test
    fun `真实使用说明至少五个区块且都能滚动到`() {
        composeRule.setContent {
            CocWarToolTheme(themeMode = ThemeMode.LIGHT) {
                GuideScreenContent(
                    sections = GuideContent.sections,
                    onNavigateBack = { backClicks++ },
                )
            }
        }

        assertTrue("使用说明应至少五类区块", GuideContent.sections.size >= 5)
        GuideContent.sections.forEach { section ->
            composeRule.onNodeWithTag(GUIDE_LIST_TEST_TAG)
                .performScrollToNode(hasText(section.title))
            composeRule.onNodeWithText(section.title).assertIsDisplayed()
        }
    }

    @Test
    fun `内容层渲染段落正文`() {
        renderSample()

        composeRule.onNodeWithText("先导入一场战报，再在预览页核对成员身份与数值。").assertIsDisplayed()
    }

    @Test
    fun `词条与解释分两段显示`() {
        renderSample()

        composeRule.onNodeWithText("出刀").assertIsDisplayed()
        composeRule.onNodeWithText("该场至少有一次摧毁率大于 0 的进攻。").assertIsDisplayed()
    }

    @Test
    fun `已知局限区块可见`() {
        renderSample()

        composeRule.onNodeWithTag(GUIDE_LIST_TEST_TAG)
            .performScrollToNode(hasText(GuideContent.KNOWN_LIMITATIONS_TITLE))
        composeRule.onNodeWithText(GuideContent.KNOWN_LIMITATIONS_TITLE).assertIsDisplayed()
        composeRule.onNodeWithText("本工具不做截图识别：截图要先由外部 AI 转成 CSV。")
            .assertIsDisplayed()
    }

    @Test
    fun `返回按钮存在且点击回调`() {
        renderSample()

        composeRule.onNodeWithContentDescription("返回").assertIsDisplayed().performClick()
        assertEquals(1, backClicks)
    }

    @Test
    fun `深色主题下可渲染`() {
        composeRule.setContent {
            CocWarToolTheme(themeMode = ThemeMode.DARK) {
                GuideScreenContent(
                    sections = sampleSections,
                    onNavigateBack = { backClicks++ },
                )
            }
        }

        composeRule.onNodeWithText("开始使用").assertIsDisplayed()
        composeRule.onNodeWithText("出刀").assertIsDisplayed()
    }

    @Test
    fun `真实内容每个区块都有条目且标题唯一`() {
        assertTrue(GuideContent.sections.all { it.entries.isNotEmpty() })
        assertEquals(
            GuideContent.sections.size,
            GuideContent.sections.map { it.title }.distinct().size,
        )
    }

    @Test
    fun `设置页显示使用说明入口并触发回调`() {
        var guideClicks = 0
        composeRule.setContent {
            CocWarToolTheme(themeMode = ThemeMode.LIGHT) {
                SettingsContent(
                    themeMode = ThemeMode.SYSTEM,
                    onThemeModeSelected = {},
                    onNavigateBack = {},
                    onOpenDataManagement = {},
                    onOpenIdentity = {},
                    onOpenGuide = { guideClicks++ },
                )
            }
        }

        // 设置页现在很长（备份卡 + 五组），入口在首屏之外：断言存在并滚动后点击。
        composeRule.onNodeWithText("使用说明").assertExists()
        composeRule.onNodeWithText("功能说明与统计口径").assertExists()
        composeRule.onNodeWithText("字段释义、常见流程与术语").assertExists()
        composeRule.onNodeWithText("功能说明与统计口径").performScrollTo().performClick()
        assertEquals(1, guideClicks)
    }

    private fun renderSample() {
        composeRule.setContent {
            CocWarToolTheme(themeMode = ThemeMode.LIGHT) {
                GuideScreenContent(
                    sections = sampleSections,
                    onNavigateBack = { backClicks++ },
                )
            }
        }
    }
}

/** 320dp 小屏：最小宽度下不横向溢出且关键区块可见。 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w320dp-h640dp")
class GuideSmallScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `320dp 小屏可渲染使用说明`() {
        composeRule.setContent {
            CocWarToolTheme(themeMode = ThemeMode.LIGHT) {
                GuideScreen(
                    onNavigateBack = {},
                )
            }
        }

        composeRule.onNodeWithText("使用说明").assertIsDisplayed()
        composeRule.onNodeWithText(GuideContent.sections.first().title).assertIsDisplayed()
    }
}
