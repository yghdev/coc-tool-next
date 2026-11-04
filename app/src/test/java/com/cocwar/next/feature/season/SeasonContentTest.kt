package com.cocwar.next.feature.season

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.cocwar.next.core.ui.theme.CocWarToolTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * 联赛赛季内容层的 Compose 渲染测试（Robolectric，JVM 真组合）。
 *
 * 只喂临时 [SeasonUiState]：验证 Hero/场次总览/成员轮换在浅色与深色下都能真实渲染，
 * 以及空月份走中性空态而不是错误态。断言文案来自 `strings_season.xml`。
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w411dp-h1600dp")
class SeasonContentTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `content renders hero rounds and member rotation in light theme`() {
        render(state = SeasonUiState.Content(SeasonFixture.expectedContent()), darkTheme = false)

        composeRule.onNodeWithText("2026年11月联赛").assertIsDisplayed()
        composeRule.onNodeWithText("70.8%").assertIsDisplayed()
        composeRule.onNodeWithText("星数完成").assertIsDisplayed()
        // StatItem 为了读屏合并语义，标签以 contentDescription 暴露，不是独立 Text 节点。
        composeRule.onNodeWithContentDescription("满场率", substring = true).assertIsDisplayed()
        composeRule.onNodeWithContentDescription("总星数", substring = true).assertIsDisplayed()
        composeRule.onNodeWithContentDescription("已录场次：", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("场次总览").assertIsDisplayed()
        composeRule.onNodeWithText("第 1 场").assertIsDisplayed()
        composeRule.onNodeWithText("满场").assertIsDisplayed()
        composeRule.onNodeWithText("成员出战轮换").assertIsDisplayed()
        composeRule.onNodeWithText("Alpha").assertIsDisplayed()
        composeRule.onNodeWithText("已离队").assertIsDisplayed()
    }

    @Test
    fun `content renders in dark theme`() {
        render(state = SeasonUiState.Content(SeasonFixture.expectedContent()), darkTheme = true)

        composeRule.onNodeWithText("2026年11月联赛").assertIsDisplayed()
        composeRule.onNodeWithText("70.8%").assertIsDisplayed()
        composeRule.onNodeWithText("场次总览").assertIsDisplayed()
        composeRule.onNodeWithText("成员出战轮换").assertIsDisplayed()
    }

    @Test
    fun `empty month shows neutral empty state instead of failure`() {
        render(state = SeasonUiState.Empty, darkTheme = false)

        composeRule.onNodeWithText("本月还没有联赛场次").assertIsDisplayed()
        composeRule.onNodeWithText("加载失败").assertDoesNotExist()
    }

    @Test
    fun `failure state shows error with retry action`() {
        render(state = SeasonUiState.Failure, darkTheme = true)

        composeRule.onNodeWithText("加载失败").assertIsDisplayed()
        composeRule.onNodeWithText("重试").assertIsDisplayed()
    }

    @Test
    @Config(sdk = [35], qualifiers = "w320dp-h1600dp")
    fun `content renders on a 320dp wide screen without clipping layout`() {
        render(state = SeasonUiState.Content(SeasonFixture.expectedContent()), darkTheme = false)

        composeRule.onNodeWithText("2026年11月联赛").assertIsDisplayed()
        composeRule.onNodeWithText("70.8%").assertIsDisplayed()
        composeRule.onNodeWithText("场次总览").assertIsDisplayed()
    }

    private fun render(state: SeasonUiState, darkTheme: Boolean) {
        composeRule.setContent {
            CocWarToolTheme(darkTheme = darkTheme) {
                SeasonContent(
                    state = state,
                    year = SEASON_YEAR,
                    month = SEASON_MONTH,
                    onNavigateBack = {},
                    onOpenEventDetail = {},
                    onRetry = {},
                )
            }
        }
    }
}
