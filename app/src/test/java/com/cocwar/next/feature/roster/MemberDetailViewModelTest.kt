package com.cocwar.next.feature.roster

import com.cocwar.next.domain.model.Role
import com.cocwar.next.domain.model.RosterMember
import com.cocwar.next.domain.model.WarType
import com.cocwar.next.domain.rule.scope.MonthWindow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * 成员详情页 ViewModel（PRD FR-6.5 / UI-DESIGN-SPEC §7.5）。
 *
 * 覆盖：基本信息与入册时间兜底、已离队判定、改职位、移出 → 撤销、月份翻页边界，
 * 以及月度视图的「在册补零行」口径（fake 仓储走真实的 domain 计算器默认出零值行）。
 * 月度视图的合并规则由 [MemberDetailStateTest] 单独覆盖（纯函数）。
 */
@OptIn(ExperimentalCoroutinesApi::class)
class MemberDetailViewModelTest {

    private val mainDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(mainDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `load 后展示基本信息与入册时间`() = runTest(mainDispatcher) {
        val row = rosterMember(id = 1, name = "阿蛮", role = Role.LEADER, joinedAt = ROSTER_NOW - 1_000)
        val (viewModel, harness) = createViewModel(roster = listOf(row))
        harness.detailRepository.details[row.member.id] = memberDetail(
            member = row.member,
            rosterEntry = row.entry,
            warRecordCount = 7,
            pendingWarRecordCount = 2,
            firstWarCreatedAt = ROSTER_NOW - 500_000,
        )

        viewModel.load(row.member.id)
        val content = viewModel.awaitContent()

        assertEquals("阿蛮", content.member.canonicalName)
        assertEquals(Role.LEADER, content.role)
        assertTrue(content.inRoster)
        assertEquals(RosterJoinedAtDisplay.Recorded(ROSTER_NOW - 1_000), content.joinedAt)
        assertEquals(7, content.totalWarCount)
        assertEquals(2, content.pendingCount)
    }

    @Test
    fun `没有入册时间时用首次参战推导并标注`() = runTest(mainDispatcher) {
        val row = rosterMember(id = 1, name = "阿蛮", joinedAt = null)
        val (viewModel, harness) = createViewModel(roster = listOf(row))
        harness.detailRepository.details[row.member.id] = memberDetail(
            member = row.member,
            rosterEntry = row.entry.copy(joinedAt = null),
            firstWarCreatedAt = ROSTER_NOW - 500_000,
        )

        viewModel.load(row.member.id)
        val content = viewModel.awaitContent()

        assertEquals(
            RosterJoinedAtDisplay.DerivedFromFirstWar(ROSTER_NOW - 500_000),
            content.joinedAt,
        )
    }

    @Test
    fun `成员不存在时为失败态`() = runTest(mainDispatcher) {
        val (viewModel, _) = createViewModel()

        viewModel.load(99L)

        val state = viewModel.awaitState { it is MemberDetailUiState.Failed }
        assertTrue(state is MemberDetailUiState.Failed)
    }

    @Test
    fun `已离队成员不在册但保留历史职位`() = runTest(mainDispatcher) {
        val row = rosterMember(id = 1, name = "阿蛮", role = Role.ELDER)
        val (viewModel, harness) = createViewModel(roster = emptyList())
        harness.detailRepository.details[row.member.id] = memberDetail(
            member = row.member,
            rosterEntry = row.entry,
        )

        viewModel.load(row.member.id)
        val content = viewModel.awaitContent()

        assertFalse(content.inRoster)
        assertEquals(Role.ELDER, content.role)
    }

    @Test
    fun `改职位走命令仓储并实时反映到页面`() = runTest(mainDispatcher) {
        val row = rosterMember(id = 1, name = "阿蛮", role = Role.MEMBER)
        val (viewModel, harness) = createViewModel(roster = listOf(row))
        harness.detailRepository.details[row.member.id] = memberDetail(
            member = row.member,
            rosterEntry = row.entry,
        )

        viewModel.load(row.member.id)
        viewModel.awaitContent()

        viewModel.onOpenRolePicker()
        viewModel.awaitContent { it.rolePicker != null }
        viewModel.onSelectRole(Role.CO_LEADER)

        val updated = viewModel.awaitContent { it.role == Role.CO_LEADER }
        assertEquals(listOf(1L to Role.CO_LEADER), harness.commandRepository.roleUpdates)
        assertTrue(updated.inRoster)
    }

    @Test
    fun `移出后可在本页撤销`() = runTest(mainDispatcher) {
        val row = rosterMember(id = 1, name = "阿蛮")
        val (viewModel, harness) = createViewModel(roster = listOf(row))
        harness.detailRepository.details[row.member.id] = memberDetail(
            member = row.member,
            rosterEntry = row.entry,
        )

        viewModel.load(row.member.id)
        viewModel.awaitContent()

        viewModel.onRequestRemove()
        viewModel.awaitContent { it.removeConfirm != null }
        viewModel.onConfirmRemove()

        // 在册状态由 Room 流回推，和 Snackbar 不是同一次发射：分别等。
        viewModel.awaitContent { !it.inRoster }
        assertEquals(1, harness.commandRepository.removeCalls)
        viewModel.awaitContent { it.snackbar is RosterSnackbar.Removed }

        viewModel.onUndoRemove()

        viewModel.awaitContent { it.inRoster }
        assertEquals(1, harness.commandRepository.restoreCalls)
        viewModel.awaitContent { it.snackbar is RosterSnackbar.Restored }
    }

    @Test
    fun `月份翻页不越过当前月`() = runTest(mainDispatcher) {
        val row = rosterMember(id = 1, name = "阿蛮")
        val (viewModel, harness) = createViewModel(roster = listOf(row))
        harness.detailRepository.details[row.member.id] = memberDetail(
            member = row.member,
            rosterEntry = row.entry,
        )

        viewModel.load(row.member.id)
        val current = viewModel.awaitContent()
        assertEquals(MonthWindow.yearMonthOf(ROSTER_NOW), current.month)
        assertFalse("默认停在当前月，不能再往后翻", current.canGoNextMonth)

        viewModel.onPreviousMonth()
        val previous = viewModel.awaitContent { it.month != current.month }
        assertEquals(current.month.previousMonth(), previous.month)
        assertTrue(previous.canGoNextMonth)

        viewModel.onNextMonth()
        viewModel.onNextMonth()
        val back = viewModel.awaitContent { it.month == current.month }
        assertFalse(back.canGoNextMonth)
    }

    @Test
    fun `月度表现为两个类型各一行`() = runTest(mainDispatcher) {
        val row = rosterMember(id = 1, name = "阿蛮")
        val (viewModel, harness) = createViewModel(roster = listOf(row))
        harness.detailRepository.details[row.member.id] = memberDetail(
            member = row.member,
            rosterEntry = row.entry,
        )

        viewModel.load(row.member.id)
        val content = viewModel.awaitContent()

        // 当月没有任何战报：在册成员仍按两个类型各得到一行零值（显示「当月未参战」）。
        assertEquals(listOf(WarType.WAR, WarType.LEAGUE), content.monthView.rows.map { it.type })
        assertTrue(content.monthView.rows.all { it.stats.participated == 0 })
        assertTrue(content.monthView.breakdown.isEmpty())
    }

    // ---- fixtures ---------------------------------------------------------

    private fun createViewModel(
        roster: List<RosterMember> = listOf(rosterMember(id = 1, name = "阿蛮")),
    ): Pair<MemberDetailViewModel, RosterTestHarness> {
        val harness = RosterTestHarness(roster = roster)
        val viewModel = MemberDetailViewModel(
            memberDetailRepository = harness.detailRepository,
            memberRepository = harness.memberRepository,
            rosterRepository = harness.rosterRepository,
            rosterCommandRepository = harness.commandRepository,
            defaultDispatcher = mainDispatcher,
        )
        viewModel.nowMillis = { ROSTER_NOW }
        return viewModel to harness
    }

    private suspend fun MemberDetailViewModel.awaitState(
        predicate: (MemberDetailUiState) -> Boolean,
    ): MemberDetailUiState = state.first(predicate)

    private suspend fun MemberDetailViewModel.awaitContent(
        predicate: (MemberDetailUiState.Content) -> Boolean = { true },
    ): MemberDetailUiState.Content = awaitState { state ->
        state is MemberDetailUiState.Content && predicate(state)
    } as MemberDetailUiState.Content
}
