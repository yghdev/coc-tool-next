package com.cocwar.next.feature.stats

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.cocwar.next.core.ui.theme.CocWarToolTheme
import com.cocwar.next.domain.model.WarType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * 统计页无状态内容层渲染测试（Robolectric + Compose UI Test）。
 *
 * 覆盖：总览（Hero + 逐场卡片）、成员数据（未参战灰标 + 逐场明细弹层）、
 * 五类空态中的页面级空态、待确认横幅的「去核对」回调；浅色 + 深色各跑一遍关键视图。
 *
 * 数据由 fixture 手写传入（不经过 use case/DB），期望值对应 PRD FR-4 的展示要求。
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp")
class StatsContentTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `overview renders hero and event cards in light theme`() {
        setContent(
            state = contentState(
                data = statsData(
                    overview = statsOverview(
                        events = listOf(
                            statsEventSummary(eventId = "war-1", eventName = "0261101"),
                            statsEventSummary(eventId = "war-2", eventName = "0261102"),
                        ),
                    ),
                ),
            ),
        )

        composeRule.onNodeWithText("统计").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("场数：2场").assertExists()
        composeRule.onNodeWithText("战报情况").assertExists()
        composeRule.onNodeWithText("共 2 场").assertExists()
        composeRule.onNodeWithText("01").assertExists()
        composeRule.onNodeWithText("02").assertExists()
    }

    @Test
    fun `overview renders in dark theme`() {
        setContent(
            darkTheme = true,
            state = contentState(
                data = statsData(
                    overview = statsOverview(events = listOf(statsEventSummary(eventId = "war-1"))),
                ),
            ),
        )

        composeRule.onNodeWithText("战报情况").assertExists()
        composeRule.onNodeWithText("进攻率").assertExists()
        composeRule.onNodeWithContentDescription("场均摧毁率：78.5%").assertExists()
    }

    @Test
    fun `members view shows non participation chip`() {
        // LazyColumn 只组合可见项：测试用单个成员保证零参战行一定在首屏。
        val memberData = statsMemberData(
            rosterCount = 1,
            participatedCount = 0,
            notParticipatedCount = 1,
            members = listOf(
                statsMemberMonthly(
                    memberId = 2,
                    displayName = "小北",
                    hasParticipation = false,
                    participated = 0,
                    attacked = 0,
                    missedCount = 0,
                    totalStars = 0,
                ),
            ),
        )
        setContent(
            state = contentState(
                selectedTab = StatsTab.MEMBERS,
                data = statsData(
                    overview = statsOverview(events = listOf(statsEventSummary(eventId = "war-1"))),
                    memberData = memberData,
                ),
            ),
        )

        // 「成员数据」同时是视图 Tab 与 SectionHeader 标题，这里改断言唯一的成员名与灰标。
        composeRule.onNodeWithText("小北").assertExists()
        composeRule.onNodeWithContentDescription("出刀/参战：—").assertExists()
    }

    @Test
    fun `members view opens the per event breakdown dialog`() {
        val memberData = statsMemberData(
            rosterCount = 1,
            participatedCount = 1,
            notParticipatedCount = 0,
            members = listOf(
                statsMemberMonthly(
                    memberId = 1,
                    displayName = "阿蛮",
                    eventBreakdown = listOf(statsBreakdown(eventId = "war-1", rank = 3)),
                ),
            ),
        )
        setContent(
            state = contentState(
                selectedTab = StatsTab.MEMBERS,
                data = statsData(
                    overview = statsOverview(events = listOf(statsEventSummary(eventId = "war-1"))),
                    memberData = memberData,
                ),
            ),
        )

        composeRule.onNodeWithText("阿蛮").performClick()
        composeRule.onNodeWithText("阿蛮 · 逐场明细").assertExists()
        composeRule.onNodeWithText("第 1 次进攻：100%").assertExists()
        composeRule.onNodeWithText("排名 3").assertExists()
    }

    @Test
    fun `pending banner shows count and opens the first pending event`() {
        var openedEventId: String? = null
        setContent(
            state = contentState(
                data = statsData(
                    pendingIdentityCount = 2,
                    pendingEventIds = listOf("war-early", "war-late"),
                    overview = statsOverview(events = listOf(statsEventSummary(eventId = "war-early"))),
                ),
            ),
            actions = StatsActions(onOpenPendingCorrection = { openedEventId = it }),
        )

        composeRule.onNodeWithText("本月有 2 条记录的成员身份为自动匹配，统计可能串号").assertExists()
        composeRule.onNodeWithText("去核对").performClick()
        composeRule.runOnIdle { assertEquals("war-early", openedEventId) }
    }

    @Test
    fun `global empty state offers import action`() {
        var importClicked = false
        setContent(
            state = contentState(
                data = statsData(globalEventCount = 0, monthEventCountAllTypes = 0),
            ),
            actions = StatsActions(onOpenImport = { importClicked = true }),
        )

        composeRule.onNodeWithText("还没有可统计的数据").assertExists()
        composeRule.onNodeWithText("去导入").performClick()
        composeRule.runOnIdle { assertTrue(importClicked) }
    }

    @Test
    fun `month empty state keeps the selected month and offers both actions`() {
        setContent(
            darkTheme = true,
            state = contentState(
                data = statsData(
                    year = 2026,
                    month = 3,
                    globalEventCount = 1,
                    monthEventCountAllTypes = 0,
                ),
                filter = StatsFilter(WarType.WAR, 2026, 3),
            ),
        )

        composeRule.onNodeWithText("2026年3月 暂无数据").assertExists()
        composeRule.onNodeWithText("切换月份").assertExists()
        composeRule.onNodeWithText("去导入").assertExists()
    }

    private fun setContent(
        state: StatsUiState,
        darkTheme: Boolean = false,
        actions: StatsActions = StatsActions(),
    ) {
        composeRule.setContent {
            CocWarToolTheme(darkTheme = darkTheme) {
                StatsContent(state = state, actions = actions)
            }
        }
    }

    private fun contentState(
        data: MonthlyStatsDataView = statsData(),
        selectedTab: StatsTab = StatsTab.OVERVIEW,
        filter: StatsFilter = StatsFilter(WarType.WAR, 2026, 11),
    ): StatsUiState = StatsUiState.Content(filter = filter, data = data, selectedTab = selectedTab)
}

/** 别名：让测试代码表达「一份 MonthlyStatsData」。 */
private typealias MonthlyStatsDataView = com.cocwar.next.domain.rule.stats.MonthlyStatsData
