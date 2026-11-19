package com.cocwar.next.feature.roster

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.cocwar.next.core.ui.theme.CocWarToolTheme
import com.cocwar.next.domain.model.Role
import com.cocwar.next.domain.model.RosterMember
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * 花名册搜索页测试（Robolectric + Compose UI Test）。
 *
 * 锁定用户确认的交互契约：顶栏搜索图标进入搜索页 → 输入框（自动聚焦）承接输入 →
 * 关闭图标 / 系统返回键退出，且退出一定清空关键字（下次进入不带旧词）。
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp")
class RosterSearchPageTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val roster = listOf(
        rosterMember(id = 1, name = "阿蛮", role = Role.LEADER, sortOrder = 1024),
        rosterMember(id = 2, name = "小北", role = Role.ELDER, sortOrder = 2048),
    )

    @Test
    fun `typing in search field reports query change`() {
        val queries = mutableListOf<String>()
        setContent(actions = RosterActions(onFilterChange = { queries += it }))

        composeRule.onNodeWithContentDescription("搜索成员").performClick()
        composeRule.onNode(hasSetTextAction()).performTextInput("小")

        assertEquals(listOf("小"), queries)
    }

    @Test
    fun `closing search returns to list and clears query`() {
        val queries = mutableListOf<String>()
        setContent(actions = RosterActions(onFilterChange = { queries += it }))

        composeRule.onNodeWithContentDescription("搜索成员").performClick()
        composeRule.onNodeWithContentDescription("退出搜索").performClick()

        assertEquals(listOf(""), queries)
        composeRule.onAllNodes(hasSetTextAction()).assertCountEquals(0)
        composeRule.onNodeWithContentDescription("搜索成员").assertExists()
    }

    @Test
    fun `system back exits search mode and clears query`() {
        val queries = mutableListOf<String>()
        setContent(actions = RosterActions(onFilterChange = { queries += it }))

        composeRule.onNodeWithContentDescription("搜索成员").performClick()
        // BackHandler 要等重组把回调注册到 dispatcher，先等空闲再按返回键。
        composeRule.waitForIdle()
        composeRule.runOnUiThread {
            composeRule.activity.onBackPressedDispatcher.onBackPressed()
        }

        assertEquals(listOf(""), queries)
        composeRule.onAllNodes(hasSetTextAction()).assertCountEquals(0)
        // v2.4：批量更新已收进「更多」菜单，退出搜索后顶栏只应看到搜索与更多。
        composeRule.onNodeWithContentDescription("搜索成员").assertExists()
        composeRule.onNodeWithContentDescription("更多操作").assertExists()
    }

    @Test
    fun `search without match shows empty state and clear resets query`() {
        val queries = mutableListOf<String>()
        setContent(
            state = contentState(visible = emptyList(), filterQuery = "不存在"),
            actions = RosterActions(onFilterChange = { queries += it }),
        )

        composeRule.onNodeWithContentDescription("搜索成员").performClick()
        composeRule.onNodeWithText("没有符合条件的成员").assertExists()
        composeRule.onNodeWithText("清除筛选").performClick()

        assertEquals(listOf(""), queries)
    }

    private fun setContent(
        state: RosterUiState = contentState(),
        actions: RosterActions = RosterActions(),
    ) {
        composeRule.setContent {
            CocWarToolTheme {
                RosterContent(state = state, actions = actions)
            }
        }
    }

    private fun contentState(
        visible: List<RosterMember> = roster,
        filterQuery: String = "",
    ): RosterUiState.Content = RosterUiState.Content(
        roster = roster,
        visible = visible,
        filterQuery = filterQuery,
    )
}
