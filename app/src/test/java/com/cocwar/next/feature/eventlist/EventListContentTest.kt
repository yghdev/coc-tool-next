package com.cocwar.next.feature.eventlist

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.cocwar.next.core.datastore.ThemeMode
import com.cocwar.next.core.ui.theme.CocWarToolTheme
import com.cocwar.next.domain.model.WarType
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * 战报列表内容层渲染冒烟测试：
 * 三类空态各自显示正确的中性文案与引导动作，联赛分组头显示「已录 N / 7 场」。
 *
 * 不是端到端测试（导入 → 列表 → 详情由 M1 手工验收），但把「空月份不是错误态」前移到 CI。
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp")
class EventListContentTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `全库无数据时显示去导入引导而不是错误态`() {
        setContent(
            EventListUiState(
                filter = EventListFilter(WarType.WAR, 2026, 11),
                isLoading = false,
                emptyState = EventListEmptyState.NoEventsAnywhere,
            ),
        )

        composeRule.onNodeWithText("还没有战报").assertIsDisplayed()
        composeRule.onNodeWithText("去导入").assertIsDisplayed()
        composeRule.onNodeWithText("切换月份").assertDoesNotExist()
    }

    @Test
    fun `空月份显示当月文案与切换月份入口`() {
        setContent(
            EventListUiState(
                filter = EventListFilter(WarType.WAR, 2026, 3),
                isLoading = false,
                emptyState = EventListEmptyState.NoEventsInMonth(2026, 3),
            ),
        )

        composeRule.onNodeWithText("2026年3月 暂无战报").assertIsDisplayed()
        composeRule.onNodeWithText("切换月份").assertIsDisplayed()
        composeRule.onNodeWithText("去导入").assertIsDisplayed()
    }

    @Test
    fun `当月有另一种类型时引导切换类型`() {
        setContent(
            EventListUiState(
                filter = EventListFilter(WarType.WAR, 2026, 11),
                isLoading = false,
                emptyState = EventListEmptyState.NoEventsOfType(WarType.WAR),
            ),
        )

        composeRule.onNodeWithText("本月没有该类型的战报").assertIsDisplayed()
        composeRule.onNodeWithText("切换到联赛").assertIsDisplayed()
    }

    @Test
    fun `联赛列表显示分组头已录场次与行内容`() {
        val events = (1..3).map { round ->
            EventListItem(
                event = leagueEvent(round = round, createdAt = utc8Millis(2026, 11, round)),
                memberCount = 40 + round,
            )
        }
        setContent(
            EventListUiState(
                filter = EventListFilter(WarType.LEAGUE, 2026, 11),
                isLoading = false,
                items = events,
                leagueGroup = EventListLeagueGroup(2026, 11, recordedCount = 3),
            ),
        )

        composeRule.onNodeWithText("2026年11月 · 联赛（已录 3 / 7 场）").assertIsDisplayed()
        composeRule.onNodeWithText("第 1 场").assertIsDisplayed()
        composeRule.onNodeWithText("成员 41 人").assertIsDisplayed()
        // v2.0：行内不再常驻垃圾桶，删除改为左滑（本文件只测渲染），
        // 可见的删除入口在详情页顶栏；这里断言行里没有删除图标语义节点。
        composeRule.onNodeWithContentDescription("删除「第 1 场」").assertDoesNotExist()
    }

    @Test
    fun `联赛分组头点击进入该月赛季视图`() {
        var openedSeason: Pair<Int, Int>? = null
        val event = leagueEvent(round = 1, createdAt = utc8Millis(2026, 11, 2))
        setContent(
            state = EventListUiState(
                filter = EventListFilter(WarType.LEAGUE, 2026, 11),
                isLoading = false,
                items = listOf(EventListItem(event = event, memberCount = 41)),
                leagueGroup = EventListLeagueGroup(2026, 11, recordedCount = 1),
            ),
            actions = EventListActions(onOpenSeason = { year, month -> openedSeason = year to month }),
        )

        composeRule.onNodeWithContentDescription("查看2026年11月联赛赛季").performClick()
        composeRule.runOnIdle { assertEquals(2026 to 11, openedSeason) }
    }

    private fun setContent(
        state: EventListUiState,
        actions: EventListActions = EventListActions(),
    ) {
        composeRule.setContent {
            CocWarToolTheme(themeMode = ThemeMode.LIGHT) {
                EventListContent(state = state, actions = actions)
            }
        }
    }
}
