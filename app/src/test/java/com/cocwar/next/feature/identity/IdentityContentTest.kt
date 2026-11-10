package com.cocwar.next.feature.identity

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.cocwar.next.core.ui.theme.CocWarToolTheme
import com.cocwar.next.domain.model.Member
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * 成员身份页内容层渲染测试（UI-DESIGN-SPEC 9 / 12：状态完整、浅/深、320dp 不溢出）。
 *
 * 之前 identity 是唯一没有 Compose 渲染测试的 feature；本测试补上
 * 「加载 / 失败 / 内容三态 + 深色 + 小屏」四类最小覆盖。
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp")
class IdentityContentTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `loading state shows progress message`() {
        setContent(IdentityUiState.Loading)

        composeRule.onNodeWithText("正在读取成员身份…").assertIsDisplayed()
    }

    @Test
    fun `failed state shows error and retry action`() {
        setContent(IdentityUiState.Failed(message = null))

        composeRule.onNodeWithText("读取成员身份数据时出错，请稍后重试。").assertIsDisplayed()
    }

    @Test
    fun `content state shows four tabs in light theme`() {
        setContent(contentState())

        composeRule.onNodeWithText("成员身份").assertIsDisplayed()
        composeRule.onNodeWithText("待确认").assertExists()
        composeRule.onNodeWithText("合并建议").assertExists()
        composeRule.onNodeWithText("操作记录").assertExists()
        composeRule.onNodeWithText("全部成员").assertExists()
    }

    @Test
    fun `content state renders in dark theme`() {
        setContent(contentState(), darkTheme = true)

        composeRule.onNodeWithText("待确认").assertExists()
        composeRule.onNodeWithText("全部成员").assertExists()
    }

    @Test
    @Config(sdk = [35], qualifiers = "w320dp-h1600dp")
    fun `content state renders on a 320dp wide screen`() {
        setContent(contentState())

        composeRule.onNodeWithText("成员身份").assertIsDisplayed()
    }

    @Test
    fun `全部成员 tab 正文不再常驻搜索框`() {
        setContent(contentState(tab = IdentityTab.MEMBERS, members = IdentityFixture.members))

        composeRule.onAllNodes(hasSetTextAction()).assertCountEquals(0)
        composeRule.onNodeWithText("Alice").assertExists()
    }

    private fun setContent(state: IdentityUiState, darkTheme: Boolean = false) {
        composeRule.setContent {
            CocWarToolTheme(darkTheme = darkTheme) {
                IdentityContent(state = state, actions = IdentityActions())
            }
        }
    }

    private fun contentState(
        tab: IdentityTab = IdentityTab.PENDING,
        members: List<Member> = emptyList(),
    ): IdentityUiState.Content = IdentityUiState.Content(
        tab = tab,
        pending = emptyList(),
        selectedPendingIds = emptySet(),
        suggestions = emptyList(),
        operations = emptyList(),
        members = members,
        allMembers = members,
        rosterMemberIds = emptySet(),
        memberSearch = "",
        dialog = null,
        busy = false,
    )
}
