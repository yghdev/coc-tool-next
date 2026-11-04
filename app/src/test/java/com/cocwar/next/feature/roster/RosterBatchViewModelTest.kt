package com.cocwar.next.feature.roster

import com.cocwar.next.domain.backup.AutoBackupFailedException
import com.cocwar.next.domain.model.Role
import com.cocwar.next.domain.roster.RosterReplaceOutcome
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * 批量更新 ViewModel 测试（PRD FR-6.8 / 6.9）：
 * 四类差异互斥、空名单保护、超 50 禁止、解析 error 阻止、warnings、应用结果与失败。
 */
@OptIn(ExperimentalCoroutinesApi::class)
class RosterBatchViewModelTest {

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
    fun `preview produces four exclusive difference categories`() = runTest(mainDispatcher) {
        val harness = batchHarness()
        val viewModel = harness.viewModel()
        viewModel.awaitContent()

        viewModel.openBatchUpdate()
        viewModel.onBatchTextChange("阿蛮,副首领\n小北,成员\n新人,长老")
        viewModel.previewBatch()

        val batch = viewModel.awaitContent { it.batchUpdate?.outcome is RosterReplaceOutcome.Ready }
            .batchUpdate!!
        val plan = (batch.outcome as RosterReplaceOutcome.Ready).plan
        assertEquals(listOf("新人"), plan.toAdd.map { it.name })
        assertEquals(1, plan.roleChanges.size)
        assertEquals(Role.CO_LEADER, plan.roleChanges.single().to)
        assertEquals(listOf("阿丙"), plan.toRemove.map { it.member.canonicalName })
        assertEquals(listOf("小北"), plan.unchanged.map { it.member.canonicalName })
        assertEquals(3, plan.totalAfter)
    }

    @Test
    fun `applying ready plan calls replace and exposes result`() = runTest(mainDispatcher) {
        val harness = batchHarness()
        val viewModel = harness.viewModel()
        viewModel.awaitContent()

        viewModel.openBatchUpdate()
        viewModel.onBatchTextChange("阿蛮,副首领\n小北,成员\n新人,长老")
        viewModel.previewBatch()
        viewModel.awaitContent { it.batchUpdate?.outcome is RosterReplaceOutcome.Ready }
        viewModel.applyBatch()

        val batch = viewModel.awaitContent { it.batchUpdate?.result != null }.batchUpdate!!
        val result = batch.result!!
        assertNotNull(result)
        assertEquals(1, result.addedCount)
        assertEquals(1, result.roleChangedCount)
        assertEquals(1, result.removedCount)
        assertEquals(1, harness.commandRepository.replaceCalls)
        assertEquals(1, harness.backupRepository.autoBackupCalls)
        assertEquals(3, harness.store.roster.value.size)
        assertTrue(harness.store.roster.value.none { it.member.canonicalName == "阿丙" })
    }

    @Test
    fun `empty list is protected and cannot be applied`() = runTest(mainDispatcher) {
        val harness = batchHarness()
        val viewModel = harness.viewModel()
        viewModel.awaitContent()

        viewModel.openBatchUpdate()
        viewModel.onBatchTextChange("")
        viewModel.previewBatch()

        val batch = viewModel.awaitContent { it.batchUpdate?.outcome != null }.batchUpdate!!
        assertEquals(RosterReplaceOutcome.Empty, batch.outcome)
        viewModel.applyBatch()
        mainDispatcher.scheduler.runCurrent()
        assertEquals(0, harness.commandRepository.replaceCalls)
        assertEquals(3, harness.store.roster.value.size)
    }

    @Test
    fun `more than fifty names is blocked before applying`() = runTest(mainDispatcher) {
        val harness = batchHarness()
        val viewModel = harness.viewModel()
        viewModel.awaitContent()

        val names = (1..51).joinToString("\n") { "成员$it" }
        viewModel.openBatchUpdate()
        viewModel.onBatchTextChange(names)
        viewModel.previewBatch()

        val batch = viewModel.awaitContent { it.batchUpdate?.outcome is RosterReplaceOutcome.TooMany }
            .batchUpdate!!
        assertEquals(51, (batch.outcome as RosterReplaceOutcome.TooMany).total)
        viewModel.applyBatch()
        mainDispatcher.scheduler.runCurrent()
        assertEquals(0, harness.commandRepository.replaceCalls)
    }

    @Test
    fun `parse errors block preview`() = runTest(mainDispatcher) {
        val harness = batchHarness()
        val viewModel = harness.viewModel()
        viewModel.awaitContent()

        viewModel.openBatchUpdate()
        viewModel.onBatchTextChange(",首领\n小北,成员")
        viewModel.previewBatch()

        val batch = viewModel.awaitContent { it.batchUpdate?.outcome is RosterReplaceOutcome.Invalid }
            .batchUpdate!!
        val invalid = batch.outcome as RosterReplaceOutcome.Invalid
        assertTrue(invalid.errors.isNotEmpty())
        assertTrue(batch.parsed!!.errors.isNotEmpty())
        viewModel.applyBatch()
        mainDispatcher.scheduler.runCurrent()
        assertEquals(0, harness.commandRepository.replaceCalls)
    }

    @Test
    fun `unknown role is a warning and falls back to member`() = runTest(mainDispatcher) {
        val harness = batchHarness()
        val viewModel = harness.viewModel()
        viewModel.awaitContent()

        viewModel.openBatchUpdate()
        viewModel.onBatchTextChange("阿蛮,长老级\n小北,长者\n阿丙")
        viewModel.previewBatch()

        val batch = viewModel.awaitContent { it.batchUpdate?.parsed != null }.batchUpdate!!
        assertTrue(batch.parsed!!.warnings.isNotEmpty())
        val plan = (batch.outcome as RosterReplaceOutcome.Ready).plan
        // 阿蛮：长老级无法识别 → member（首领降为成员，职位变更）；小北：长者 → elder（职位变更）。
        assertEquals(2, plan.roleChanges.size)
        assertTrue(plan.roleChanges.any { it.to == Role.ELDER })
        assertTrue(plan.roleChanges.any { it.to == Role.MEMBER })
        assertTrue(plan.warnings.isNotEmpty())
    }

    @Test
    fun `apply failure keeps preview and reports failure`() = runTest(mainDispatcher) {
        val harness = batchHarness()
        harness.commandRepository.failReplaceWith = IllegalStateException("db down")
        val viewModel = harness.viewModel()
        viewModel.awaitContent()

        viewModel.openBatchUpdate()
        viewModel.onBatchTextChange("阿蛮,副首领\n小北,成员")
        viewModel.previewBatch()
        viewModel.awaitContent { it.batchUpdate?.outcome is RosterReplaceOutcome.Ready }
        viewModel.applyBatch()

        val batch = viewModel.awaitContent {
            it.batchUpdate?.failure == RosterBatchApplyError.WRITE_FAILED
        }.batchUpdate!!
        assertEquals(RosterBatchApplyError.WRITE_FAILED, batch.failure)
        assertNull(batch.result)
        assertEquals(1, harness.backupRepository.autoBackupCalls)
        assertEquals(1, harness.commandRepository.replaceCalls)
    }

    @Test
    fun `auto backup runs before write`() = runTest(mainDispatcher) {
        val harness = batchHarness()
        var replaceCallsAtBackup = -1
        harness.backupRepository.onBackup = {
            replaceCallsAtBackup = harness.commandRepository.replaceCalls
        }
        val viewModel = harness.viewModel()
        viewModel.awaitContent()

        viewModel.openBatchUpdate()
        viewModel.onBatchTextChange("阿蛮,副首领\n小北,成员")
        viewModel.previewBatch()
        viewModel.awaitContent { it.batchUpdate?.outcome is RosterReplaceOutcome.Ready }
        viewModel.applyBatch()
        viewModel.awaitContent { it.batchUpdate?.result != null }

        // 备份那一刻尚未发生任何写库（FR-8.8：先备份，后写库）。
        assertEquals(0, replaceCallsAtBackup)
        assertEquals(1, harness.backupRepository.autoBackupCalls)
    }

    @Test
    fun `auto backup failure aborts without writing and keeps preview`() = runTest(mainDispatcher) {
        val harness = batchHarness()
        harness.backupRepository.autoBackupFailure = AutoBackupFailedException("磁盘已满")
        val viewModel = harness.viewModel()
        viewModel.awaitContent()

        viewModel.openBatchUpdate()
        viewModel.onBatchTextChange("阿蛮,副首领\n小北,成员")
        viewModel.previewBatch()
        viewModel.awaitContent { it.batchUpdate?.outcome is RosterReplaceOutcome.Ready }
        val rosterBefore = harness.store.roster.value

        viewModel.applyBatch()

        val batch = viewModel.awaitContent {
            it.batchUpdate?.failure == RosterBatchApplyError.AUTO_BACKUP_FAILED
        }.batchUpdate!!
        assertEquals(RosterBatchApplyError.AUTO_BACKUP_FAILED, batch.failure)
        assertNull(batch.result)
        assertTrue(batch.outcome is RosterReplaceOutcome.Ready)
        assertEquals(0, harness.commandRepository.replaceCalls)
        assertEquals(rosterBefore, harness.store.roster.value)
    }

    @Test
    fun `batch dialog carries the roster prompt built from current names`() = runTest(mainDispatcher) {
        val harness = batchHarness()
        val viewModel = harness.viewModel()
        viewModel.awaitContent()

        viewModel.openBatchUpdate()

        val batch = viewModel.awaitContent { it.batchUpdate != null }.batchUpdate!!
        assertTrue(batch.identityPrompt.contains("阿蛮"))
        assertTrue(batch.identityPrompt.contains("小北"))
    }

    /** 当前花名册：阿蛮(首领) / 小北(成员) / 阿丙(成员)。 */
    private fun batchHarness(): RosterTestHarness = RosterTestHarness(
        roster = listOf(
            rosterMember(id = 1, name = "阿蛮", role = Role.LEADER, sortOrder = 1024),
            rosterMember(id = 2, name = "小北", role = Role.MEMBER, sortOrder = 2048),
            rosterMember(id = 3, name = "阿丙", role = Role.MEMBER, sortOrder = 3072),
        ),
    )

    private suspend fun RosterViewModel.awaitContent(
        predicate: (RosterUiState.Content) -> Boolean = { true },
    ): RosterUiState.Content {
        val state = state.first { current ->
            current is RosterUiState.Content && predicate(current)
        }
        return state as RosterUiState.Content
    }
}
