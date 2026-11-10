package com.cocwar.next.feature.identity

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.cocwar.next.core.ui.theme.CocWarToolTheme
import com.cocwar.next.domain.model.Member
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * 成员身份搜索页测试（Robolectric + Compose UI Test）。
 *
 * 锁定用户确认的交互契约：
 * 1. 搜索入口只在「全部成员」tab 顶栏出现，其它 tab 不显示（避免误导）；
 * 2. 点击进入搜索页：TabRow 隐藏、顶栏换成可输入框；
 * 3. 关闭图标 / 系统返回键都退出搜索并**一定清空关键字**（下次进入不带旧词）；
 * 4. 无结果给中性空态 + 「清除」动作。
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp")
class IdentitySearchPageTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun `全部成员 tab 顶栏有搜索入口`() {
        setContent(contentState(tab = IdentityTab.MEMBERS))

        composeRule.onNodeWithContentDescription("搜索成员").assertIsDisplayed()
    }

    @Test
    fun `其它 tab 不显示搜索入口`() {
        setContent(contentState(tab = IdentityTab.PENDING))

        composeRule.onNodeWithContentDescription("搜索成员").assertDoesNotExist()
    }

    @Test
    fun `点击搜索入口进入搜索页并隐藏 tab`() {
        setContent(contentState(tab = IdentityTab.MEMBERS))

        composeRule.onNodeWithContentDescription("搜索成员").performClick()

        composeRule.onNode(hasSetTextAction()).assertExists()
        composeRule.onNodeWithText("全部成员").assertDoesNotExist()
        composeRule.onNodeWithText("待确认").assertDoesNotExist()
    }

    @Test
    fun `搜索页输入关键字回调搜索词`() {
        val queries = mutableListOf<String>()
        setContent(contentState(tab = IdentityTab.MEMBERS), IdentityActions(onMemberSearchChange = { queries += it }))

        composeRule.onNodeWithContentDescription("搜索成员").performClick()
        composeRule.onNode(hasSetTextAction()).performTextInput("Bob")

        assertEquals(listOf("Bob"), queries)
    }

    @Test
    fun `关闭搜索回到列表并清空关键字`() {
        val queries = mutableListOf<String>()
        setContent(contentState(tab = IdentityTab.MEMBERS), IdentityActions(onMemberSearchChange = { queries += it }))

        composeRule.onNodeWithContentDescription("搜索成员").performClick()
        composeRule.onNodeWithContentDescription("退出搜索").performClick()

        assertEquals(listOf(""), queries)
        composeRule.onAllNodes(hasSetTextAction()).assertCountEquals(0)
        composeRule.onNodeWithText("全部成员").assertExists()
        composeRule.onNodeWithContentDescription("搜索成员").assertExists()
    }

    @Test
    fun `系统返回键退出搜索并清空关键字`() {
        val queries = mutableListOf<String>()
        setContent(contentState(tab = IdentityTab.MEMBERS), IdentityActions(onMemberSearchChange = { queries += it }))

        composeRule.onNodeWithContentDescription("搜索成员").performClick()
        // BackHandler 要等重组把回调注册到 dispatcher，先等空闲再按返回键。
        composeRule.waitForIdle()
        composeRule.runOnUiThread {
            composeRule.activity.onBackPressedDispatcher.onBackPressed()
        }

        assertEquals(listOf(""), queries)
        composeRule.onAllNodes(hasSetTextAction()).assertCountEquals(0)
        composeRule.onNodeWithContentDescription("搜索成员").assertExists()
    }

    @Test
    fun `搜索无结果给空态与清除动作`() {
        val queries = mutableListOf<String>()
        setContent(
            state = contentState(
                tab = IdentityTab.MEMBERS,
                members = emptyList(),
                memberSearch = "不存在",
            ),
            actions = IdentityActions(onMemberSearchChange = { queries += it }),
        )

        composeRule.onNodeWithContentDescription("搜索成员").performClick()
        composeRule.onNodeWithText("没有匹配的成员").assertIsDisplayed()
        composeRule.onNodeWithText("清除").performClick()

        assertEquals(listOf(""), queries)
    }

    private fun setContent(
        state: IdentityUiState,
        actions: IdentityActions = IdentityActions(),
    ) {
        composeRule.setContent {
            CocWarToolTheme {
                IdentityContent(state = state, actions = actions)
            }
        }
    }

    private fun contentState(
        tab: IdentityTab,
        members: List<Member> = IdentityFixture.members,
        memberSearch: String = "",
    ): IdentityUiState.Content = IdentityUiState.Content(
        tab = tab,
        pending = emptyList(),
        selectedPendingIds = emptySet(),
        suggestions = emptyList(),
        operations = emptyList(),
        members = members,
        allMembers = IdentityFixture.members,
        rosterMemberIds = setOf(IdentityFixture.alice.id, IdentityFixture.bob.id),
        memberSearch = memberSearch,
        dialog = null,
        busy = false,
    )
}
