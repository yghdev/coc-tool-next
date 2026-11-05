package com.cocwar.next.feature.stats

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.cocwar.next.core.ui.theme.CocWarToolTheme
import com.cocwar.next.domain.model.WarType
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * 统计页「分享月报」入口（PRD FR-8.5）：
 * 无数据时禁用、有数据时点击回调；浅/深/320dp 可渲染。
 *
 * 真正的 Android 分享 Intent 在 StatsScreen 中发出；这里验证内容层按钮与回调。
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp")
class StatsShareReportUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `share button is disabled when there is no shareable report`() {
        render(shareEnabled = false)

        composeRule.onNodeWithContentDescription("分享月报").assertIsNotEnabled()
    }

    @Test
    fun `share button is enabled and invokes callback when report exists`() {
        var shareClicks = 0
        render(
            shareEnabled = true,
            actions = StatsActions(onShareReport = { shareClicks++ }),
        )

        composeRule.onNodeWithContentDescription("分享月报").assertIsEnabled().performClick()
        composeRule.runOnIdle { assertEquals(1, shareClicks) }
    }

    @Test
    fun `share button renders in dark theme`() {
        render(shareEnabled = true, darkTheme = true)

        composeRule.onNodeWithContentDescription("分享月报").assertIsDisplayed()
    }

    @Test
    @Config(sdk = [35], qualifiers = "w320dp-h891dp")
    fun `share button renders on 320dp small screen`() {
        render(shareEnabled = true)

        composeRule.onNodeWithContentDescription("分享月报").assertIsDisplayed()
    }

    private fun render(
        shareEnabled: Boolean,
        darkTheme: Boolean = false,
        actions: StatsActions = StatsActions(),
    ) {
        composeRule.setContent {
            CocWarToolTheme(darkTheme = darkTheme) {
                StatsContent(
                    state = contentState(),
                    actions = actions,
                    shareEnabled = shareEnabled,
                )
            }
        }
    }

    private fun contentState(): StatsUiState.Content = StatsUiState.Content(
        filter = StatsFilter(WarType.WAR, 2026, 11),
        data = statsData(
            overview = statsOverview(
                events = listOf(statsEventSummary(eventId = "war-1")),
            ),
        ),
    )
}
