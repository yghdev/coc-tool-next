package com.cocwar.next.feature.roster

import com.cocwar.next.domain.model.Role
import com.cocwar.next.domain.repository.RosterLimitExceededException
import com.cocwar.next.domain.roster.RosterAddOutcome
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * 花名册 ViewModel 测试（PRD FR-6.1 ~ FR-6.5）：
 * 排序/筛选、手动加人（净增 50 边界/复用身份/失败保留输入）、改职位、
 * 移出 → 撤销（原 sortOrder/占用提示/5 秒窗口）、成员详情（入册时间兜底）、异常与重试。
 */
@OptIn(ExperimentalCoroutinesApi::class)
class RosterViewModelTest {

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
    fun `loads roster sorted by role level then sort order`() = runTest(mainDispatcher) {
        val harness = RosterTestHarness(
            roster = listOf(
                rosterMember(id = 1, name = "甲", role = Role.MEMBER, sortOrder = 300),
                rosterMember(id = 2, name = "乙", role = Role.LEADER, sortOrder = 2000),
                rosterMember(id = 3, name = "丙", role = Role.ELDER, sortOrder = 100),
                rosterMember(id = 4, name = "丁", role = Role.CO_LEADER, sortOrder = 500),
            ),
        )
        val viewModel = harness.viewModel()
        assertEquals(RosterUiState.Loading, viewModel.state.value)

        val content = viewModel.awaitContent()
        assertEquals(listOf(2L, 4L, 3L, 1L), content.roster.map { it.member.id })
        assertEquals(listOf(2L, 4L, 3L, 1L), content.visible.map { it.member.id })
    }

    @Test
    fun `filter matches canonical name case-insensitively and keeps sorted order`() = runTest(mainDispatcher) {
        val harness = RosterTestHarness(
            roster = listOf(
                rosterMember(id = 1, name = "Alpha", sortOrder = 3000),
                rosterMember(id = 2, name = "beta", sortOrder = 1000),
                rosterMember(id = 3, name = "ALPHA2", sortOrder = 2000),
            ),
        )
        val viewModel = harness.viewModel()
        viewModel.awaitContent()

        viewModel.onFilterChange("alph")

        val filtered = viewModel.awaitContent { content ->
            content.filterQuery == "alph" && content.visible.size == 2
        }
        assertEquals(listOf(3L, 1L), filtered.visible.map { it.member.id })
        assertEquals(3, filtered.roster.size)
    }

    @Test
    fun `filter with no match keeps roster but visible empty`() = runTest(mainDispatcher) {
        val harness = RosterTestHarness(roster = listOf(rosterMember(id = 1, name = "阿蛮")))
        val viewModel = harness.viewModel()
        viewModel.awaitContent()

        viewModel.onFilterChange("不存在的名字")

        val content = viewModel.awaitContent { it.visible.isEmpty() && it.roster.isNotEmpty() }
        assertTrue(content.visible.isEmpty())
    }

    @Test
    fun `add planner reuses existing identity and reports already in roster`() = runTest(mainDispatcher) {
        val existing = rosterMember(id = 1, name = "阿蛮", sortOrder = 1024)
        val harness = RosterTestHarness(
            roster = listOf(rosterMember(id = 2, name = "小北")),
            members = listOf(existing.member, rosterMember(id = 2, name = "小北").member),
        )
        val viewModel = harness.viewModel()
        viewModel.awaitContent()

        viewModel.openAddDialog()
        viewModel.onAddTextChange("阿蛮\n小北\n新人")

        val dialog = viewModel.awaitContent { content ->
            content.addDialog?.outcome is RosterAddOutcome.Ready
        }.addDialog!!
        val plan = (dialog.outcome as RosterAddOutcome.Ready).plan
        assertEquals(2, plan.netNewCount)
        assertEquals(1, plan.targets.count { it.existingMemberId == 1L })
        assertTrue(plan.alreadyInRoster.contains("小北"))
    }

    @Test
    fun `confirm add saves and refreshes roster`() = runTest(mainDispatcher) {
        val harness = RosterTestHarness()
        val viewModel = harness.viewModel()
        viewModel.awaitContent()

        viewModel.openAddDialog()
        viewModel.onAddTextChange("阿蛮\n小北")
        viewModel.awaitContent { content ->
            content.addDialog?.outcome is RosterAddOutcome.Ready
        }
        viewModel.confirmAdd()

        val content = viewModel.awaitContent { state ->
            state.addDialog == null &&
                state.snackbar is RosterSnackbar.Added &&
                state.roster.size == 2
        }
        assertEquals(2, (content.snackbar as RosterSnackbar.Added).addedCount)
        assertEquals(1, harness.commandRepository.addCalls)
        assertEquals(2, harness.store.roster.value.size)
    }

    @Test
    fun `add is blocked before writing when net new exceeds fifty`() = runTest(mainDispatcher) {
        val roster = (1..50).map { id ->
            rosterMember(id = id.toLong(), name = "成员$id", sortOrder = id * 1024)
        }
        val harness = RosterTestHarness(roster = roster)
        val viewModel = harness.viewModel()
        viewModel.awaitContent()

        viewModel.openAddDialog()
        viewModel.onAddTextChange("第 51 人")

        val content = viewModel.awaitContent { content ->
            content.addDialog?.outcome is RosterAddOutcome.LimitExceeded
        }
        val exceeded = content.addDialog!!.outcome as RosterAddOutcome.LimitExceeded
        assertEquals(50, exceeded.currentCount)
        assertEquals(1, exceeded.netNewCount)

        viewModel.confirmAdd()
        mainDispatcher.scheduler.runCurrent()
        assertEquals(0, harness.commandRepository.addCalls)
        assertEquals(50, harness.store.roster.value.size)
    }

    @Test
    fun `add failure keeps dialog input and reports save failed`() = runTest(mainDispatcher) {
        val harness = RosterTestHarness()
        harness.commandRepository.failAddWith = IllegalStateException("db down")
        val viewModel = harness.viewModel()
        viewModel.awaitContent()

        viewModel.openAddDialog()
        viewModel.onAddTextChange("阿蛮")
        viewModel.awaitContent { it.addDialog?.outcome is RosterAddOutcome.Ready }
        viewModel.confirmAdd()

        val content = viewModel.awaitContent { content ->
            content.addDialog?.error == RosterAddError.SAVE_FAILED
        }
        assertEquals("阿蛮", content.addDialog!!.rawText)
    }

    @Test
    fun `limit exception maps to limit error and keeps input`() = runTest(mainDispatcher) {
        val harness = RosterTestHarness()
        harness.commandRepository.failAddWith = RosterLimitExceededException(50, 49, 2)
        val viewModel = harness.viewModel()
        viewModel.awaitContent()

        viewModel.openAddDialog()
        viewModel.onAddTextChange("阿蛮")
        viewModel.awaitContent { it.addDialog?.outcome is RosterAddOutcome.Ready }
        viewModel.confirmAdd()

        val content = viewModel.awaitContent { content ->
            content.addDialog?.error == RosterAddError.LIMIT_EXCEEDED
        }
        assertEquals("阿蛮", content.addDialog!!.rawText)
    }

    @Test
    fun `role picker updates role immediately`() = runTest(mainDispatcher) {
        val harness = RosterTestHarness(roster = listOf(rosterMember(id = 1, name = "阿蛮")))
        val viewModel = harness.viewModel()
        val content = viewModel.awaitContent()

        viewModel.openRolePicker(content.roster.single())
        viewModel.awaitContent { it.rolePicker != null }
        viewModel.selectRole(Role.ELDER)

        val updated = viewModel.awaitContent { content ->
            content.rolePicker == null &&
                content.roster.single().entry.role == Role.ELDER
        }
        assertEquals(Role.ELDER, updated.roster.single().entry.role)
        assertEquals(listOf(1L to Role.ELDER), harness.commandRepository.roleUpdates)
    }

    @Test
    fun `role update failure closes picker and shows action failed`() = runTest(mainDispatcher) {
        val harness = RosterTestHarness(roster = listOf(rosterMember(id = 1, name = "阿蛮")))
        harness.commandRepository.failRoleUpdateWith = IllegalStateException("db down")
        val viewModel = harness.viewModel()
        val content = viewModel.awaitContent()

        viewModel.openRolePicker(content.roster.single())
        viewModel.awaitContent { it.rolePicker != null }
        viewModel.selectRole(Role.LEADER)

        val failed = viewModel.awaitContent { it.snackbar == RosterSnackbar.ActionFailed }
        assertNull(failed.rolePicker)
    }

    @Test
    fun `remove and undo restore the original sort order`() = runTest(mainDispatcher) {
        val harness = RosterTestHarness(
            roster = listOf(rosterMember(id = 1, name = "阿蛮", sortOrder = 1024)),
        )
        val viewModel = harness.viewModel()
        val content = viewModel.awaitContent()

        viewModel.requestRemove(content.roster.single())
        viewModel.awaitContent { it.removeConfirm != null }
        viewModel.confirmRemove()

        viewModel.awaitContent { content ->
            content.snackbar is RosterSnackbar.Removed && content.roster.isEmpty()
        }
        assertEquals(1, harness.commandRepository.removeCalls)

        viewModel.undoRemove()

        val restored = viewModel.awaitContent { content ->
            content.snackbar is RosterSnackbar.Restored && content.roster.size == 1
        }
        assertEquals(Role.MEMBER, restored.roster.single().entry.role)
        assertEquals(1024, restored.roster.single().entry.sortOrder)
        assertEquals(1, harness.commandRepository.restoreCalls)
    }

    @Test
    fun `undo reports adjusted sort order when original slot is occupied`() = runTest(mainDispatcher) {
        val harness = RosterTestHarness(
            roster = listOf(rosterMember(id = 1, name = "阿蛮", sortOrder = 1024)),
        )
        val viewModel = harness.viewModel()
        val content = viewModel.awaitContent()

        viewModel.requestRemove(content.roster.single())
        viewModel.confirmRemove()
        viewModel.awaitContent { it.snackbar is RosterSnackbar.Removed }

        // 模拟撤销前原 sortOrder 被占用的极端情况。
        harness.store.roster.value = harness.store.roster.value + rosterMember(
            id = 2,
            name = "新成员",
            sortOrder = 1024,
        )

        viewModel.undoRemove()

        val restored = viewModel.awaitContent { it.snackbar == RosterSnackbar.RestoreOrderAdjusted }
        assertEquals(RosterSnackbar.RestoreOrderAdjusted, restored.snackbar)
        assertTrue(harness.store.roster.value.any { it.entry.sortOrder != 1024 })
    }

    @Test
    fun `undo is discarded after five seconds`() = runTest(mainDispatcher) {
        val harness = RosterTestHarness(roster = listOf(rosterMember(id = 1, name = "阿蛮")))
        val viewModel = harness.viewModel()
        val content = viewModel.awaitContent()

        viewModel.requestRemove(content.roster.single())
        viewModel.confirmRemove()
        viewModel.awaitContent { it.snackbar is RosterSnackbar.Removed }

        mainDispatcher.scheduler.advanceTimeBy(RosterTiming.UNDO_WINDOW_MILLIS + 1)
        mainDispatcher.scheduler.runCurrent()
        viewModel.awaitContent { it.snackbar == null }

        viewModel.undoRemove()
        mainDispatcher.scheduler.runCurrent()
        assertEquals(0, harness.commandRepository.restoreCalls)
    }

    @Test
    fun `member detail prefers recorded joined time`() = runTest(mainDispatcher) {
        val row = rosterMember(id = 1, name = "阿蛮", joinedAt = ROSTER_NOW - 1_000)
        val harness = RosterTestHarness(roster = listOf(row))
        harness.detailRepository.details[row.member.id] = memberDetail(
            member = row.member,
            rosterEntry = row.entry,
            firstWarCreatedAt = ROSTER_NOW - 500_000,
        )
        val viewModel = harness.viewModel()
        val content = viewModel.awaitContent()

        viewModel.openMemberDetail(content.roster.single())

        val detail = viewModel.awaitContent { it.memberDetail is RosterMemberDetailState.Ready }
            .memberDetail as RosterMemberDetailState.Ready
        assertEquals(
            RosterJoinedAtDisplay.Recorded(ROSTER_NOW - 1_000),
            detail.joinedAt,
        )
    }

    @Test
    fun `member detail falls back to first war with derived display`() = runTest(mainDispatcher) {
        val row = rosterMember(id = 1, name = "阿蛮", joinedAt = null)
        val harness = RosterTestHarness(roster = listOf(row))
        harness.detailRepository.details[row.member.id] = memberDetail(
            member = row.member,
            rosterEntry = row.entry.copy(joinedAt = null),
            firstWarCreatedAt = ROSTER_NOW - 500_000,
        )
        val viewModel = harness.viewModel()
        val content = viewModel.awaitContent()

        viewModel.openMemberDetail(content.roster.single())

        val detail = viewModel.awaitContent { it.memberDetail is RosterMemberDetailState.Ready }
            .memberDetail as RosterMemberDetailState.Ready
        assertEquals(
            RosterJoinedAtDisplay.DerivedFromFirstWar(ROSTER_NOW - 500_000),
            detail.joinedAt,
        )
    }

    @Test
    fun `member detail without joined time or first war shows none`() = runTest(mainDispatcher) {
        val row = rosterMember(id = 1, name = "阿蛮", joinedAt = null)
        val harness = RosterTestHarness(roster = listOf(row))
        harness.detailRepository.details[row.member.id] = memberDetail(
            member = row.member,
            rosterEntry = row.entry.copy(joinedAt = null),
            firstWarCreatedAt = null,
        )
        val viewModel = harness.viewModel()
        val content = viewModel.awaitContent()

        viewModel.openMemberDetail(content.roster.single())

        val detail = viewModel.awaitContent { it.memberDetail is RosterMemberDetailState.Ready }
            .memberDetail as RosterMemberDetailState.Ready
        assertEquals(RosterJoinedAtDisplay.None, detail.joinedAt)
    }

    @Test
    fun `member detail failure shows failed state`() = runTest(mainDispatcher) {
        val row = rosterMember(id = 1, name = "阿蛮")
        val harness = RosterTestHarness(roster = listOf(row))
        harness.detailRepository.failWith = IllegalStateException("db down")
        val viewModel = harness.viewModel()
        val content = viewModel.awaitContent()

        viewModel.openMemberDetail(content.roster.single())

        viewModel.awaitContent { it.memberDetail is RosterMemberDetailState.Failed }
    }

    @Test
    fun `read failure becomes failed state and retry recovers`() = runTest(mainDispatcher) {
        val harness = RosterTestHarness(roster = listOf(rosterMember(id = 1, name = "阿蛮")))
        harness.rosterRepository.remainingReadFailures = 1
        val viewModel = harness.viewModel()

        viewModel.awaitState { it is RosterUiState.Failed }
        viewModel.retry()

        val content = viewModel.awaitContent()
        assertEquals(1, content.roster.size)
    }

    private suspend fun RosterViewModel.awaitState(
        predicate: (RosterUiState) -> Boolean,
    ): RosterUiState = state.first(predicate)

    private suspend fun RosterViewModel.awaitContent(
        predicate: (RosterUiState.Content) -> Boolean = { true },
    ): RosterUiState.Content = awaitState { state ->
        state is RosterUiState.Content && predicate(state)
    } as RosterUiState.Content
}
