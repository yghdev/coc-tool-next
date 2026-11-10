package com.cocwar.next.feature.roster

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.cocwar.next.core.ui.theme.CocWarToolTheme
import com.cocwar.next.domain.model.Role
import com.cocwar.next.domain.roster.RosterAddOutcome
import com.cocwar.next.domain.roster.RosterAddPlan
import com.cocwar.next.domain.roster.RosterAddTarget
import com.cocwar.next.domain.roster.RosterBatchEntry
import com.cocwar.next.domain.roster.RosterBatchParseResult
import com.cocwar.next.domain.roster.RosterReplaceOutcome
import com.cocwar.next.domain.roster.RosterReplacePlan
import com.cocwar.next.domain.roster.RosterRoleChange
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * 花名册内容层渲染测试（Robolectric + Compose UI Test）：
 * 列表浅/深色、空态、筛选无结果、加人弹层、批量差异预览、320dp 小屏。
 *
 * 搜索回归锁（用户反馈：常驻搜索框太占空间 → 顶栏搜索按钮 + 搜索页）：
 * 列表页不得再有常驻输入框；顶栏搜索图标必须存在且排在最靠标题一侧。
 * 搜索页内的输入/退出/返回键行为见 [RosterSearchPageTest]。
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp")
class RosterContentTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val roster = listOf(
        rosterMember(id = 1, name = "阿蛮", role = Role.LEADER, sortOrder = 1024),
        rosterMember(id = 2, name = "小北", role = Role.ELDER, sortOrder = 2048),
        rosterMember(id = 3, name = "余味", role = Role.MEMBER, sortOrder = 3072),
    )

    @Test
    fun `list renders subtitle names and role labels in light theme`() {
        setContent(contentState())

        composeRule.onNodeWithText("在册 3 / 50 人").assertIsDisplayed()
        composeRule.onNodeWithText("阿蛮").assertIsDisplayed()
        composeRule.onNodeWithText("小北").assertExists()
        composeRule.onNodeWithText("首领").assertExists()
        // v2.0：行内不再常驻移出按钮，改为左滑 + 成员详情弹层里的可见入口。
        composeRule.onNodeWithContentDescription("移出「阿蛮」").assertDoesNotExist()
    }

    @Test
    fun `list renders in dark theme`() {
        setContent(contentState(), darkTheme = true)

        composeRule.onNodeWithText("在册 3 / 50 人").assertExists()
        composeRule.onNodeWithText("余味").assertExists()
        composeRule.onNodeWithText("长老").assertExists()
    }

    @Test
    @Config(sdk = [35], qualifiers = "w320dp-h891dp")
    fun `list renders on 320dp small screen`() {
        setContent(contentState())

        composeRule.onNodeWithText("在册 3 / 50 人").assertExists()
        composeRule.onNodeWithText("阿蛮").assertExists()
    }

    @Test
    fun `empty roster shows neutral empty state with add action`() {
        setContent(
            RosterUiState.Content(
                roster = emptyList(),
                visible = emptyList(),
            ),
        )

        composeRule.onNodeWithText("花名册为空").assertExists()
        composeRule.onNodeWithText("添加成员").assertExists()
    }

    @Test
    fun `filter without match shows filter empty state`() {
        setContent(
            contentState(
                visible = emptyList(),
                filterQuery = "不存在",
            ),
        )

        composeRule.onNodeWithText("没有符合条件的成员").assertExists()
        composeRule.onNodeWithText("清除筛选").assertExists()
    }

    @Test
    fun `list page has no resident search field`() {
        setContent(contentState())

        // 搜索框不再常驻列表页：列表页里不存在任何输入框，也没有旧占位文案。
        composeRule.onAllNodes(hasSetTextAction()).assertCountEquals(0)
        composeRule.onNodeWithText("按名字筛选").assertDoesNotExist()
    }

    @Test
    fun `search action in top bar opens search page with input field`() {
        setContent(contentState())

        composeRule.onNodeWithContentDescription("搜索成员").assertIsDisplayed().performClick()

        // 搜索页：顶栏变成「退出 + 输入框」，列表正文仍在（复用同一套渲染）。
        composeRule.onNode(hasSetTextAction()).assertExists()
        composeRule.onNodeWithContentDescription("退出搜索").assertExists()
        composeRule.onNodeWithText("输入名字搜索").assertExists()
        composeRule.onNodeWithText("在册 3 / 50 人").assertExists()
    }

    @Test
    fun `search action sits closest to the title among top bar actions`() {
        setContent(contentState())

        val search = composeRule.onNodeWithContentDescription("搜索成员").getBoundsInRoot()
        val batch = composeRule.onNodeWithContentDescription("批量更新花名册").getBoundsInRoot()
        val add = composeRule.onNodeWithContentDescription("添加成员").getBoundsInRoot()

        assertTrue("搜索图标必须在「批量更新」左侧", search.left < batch.left)
        assertTrue("搜索图标必须在「新增」左侧", search.left < add.left)
    }

    @Test
    fun `member detail dialog shows derived joined time`() {
        val row = rosterMember(id = 1, name = "阿蛮", joinedAt = null)
        val detail = memberDetail(
            member = row.member,
            rosterEntry = row.entry.copy(joinedAt = null),
            warRecordCount = 7,
            firstWarCreatedAt = 1_760_000_000_000L,
            pendingWarRecordCount = 2,
        )
        setContent(
            RosterUiState.Content(
                roster = listOf(row),
                visible = listOf(row),
                memberDetail = RosterMemberDetailState.Ready(
                    memberName = row.member.canonicalName,
                    detail = detail,
                    joinedAt = RosterJoinedAtDisplay.DerivedFromFirstWar(1_760_000_000_000L),
                ),
            ),
        )

        composeRule.onNodeWithText("「阿蛮」成员详情").assertExists()
        composeRule.onNodeWithText("2025-10-09 16:53（首次参战，推导值）").assertExists()
        composeRule.onNodeWithText("7 场").assertExists()
        composeRule.onNodeWithText("2 条").assertExists()
    }

    @Test
    fun `batch preview shows four difference sections and apply action`() {
        val plan = RosterReplacePlan(
            toAdd = listOf(
                RosterBatchEntry(name = "新人", role = Role.MEMBER),
                RosterBatchEntry(name = "新人2", role = Role.ELDER),
            ),
            roleChanges = listOf(
                RosterRoleChange(member = roster[0].member, from = Role.LEADER, to = Role.CO_LEADER),
            ),
            toRemove = listOf(roster[2]),
            unchanged = listOf(roster[1]),
            newMemberNames = listOf("新人", "新人2"),
        )
        setContent(
            contentState(
                batchUpdate = RosterBatchUpdateState(
                    rawText = "阿蛮,副首领\n小北,长老\n新人\n新人2,长老",
                    parsed = RosterBatchParseResult(
                        entries = listOf(
                            RosterBatchEntry("阿蛮", Role.CO_LEADER),
                            RosterBatchEntry("小北", Role.ELDER),
                        ),
                    ),
                    outcome = RosterReplaceOutcome.Ready(plan),
                    identityPrompt = "花名册提示词",
                ),
            ),
        )

        composeRule.onNodeWithText("新增（2）").assertExists()
        composeRule.onNodeWithText("职位变更（1）").assertExists()
        composeRule.onNodeWithText("移出（1）").assertExists()
        composeRule.onNodeWithText("无变化（1）").assertExists()
        composeRule.onNodeWithText("阿蛮：首领 → 副首领").assertExists()
        composeRule.onNodeWithText("应用新名单").assertExists()
    }

    private fun setContent(state: RosterUiState, darkTheme: Boolean = false) {
        composeRule.setContent {
            CocWarToolTheme(darkTheme = darkTheme) {
                RosterContent(state = state, actions = RosterActions())
            }
        }
    }

    private fun contentState(
        visible: List<com.cocwar.next.domain.model.RosterMember> = roster,
        filterQuery: String = "",
        addDialog: RosterAddDialogState? = null,
        batchUpdate: RosterBatchUpdateState? = null,
    ): RosterUiState.Content = RosterUiState.Content(
        roster = roster,
        visible = visible,
        filterQuery = filterQuery,
        addDialog = addDialog,
        batchUpdate = batchUpdate,
    )
}
