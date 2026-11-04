package com.cocwar.next.feature.identity

import app.cash.turbine.ReceiveTurbine
import app.cash.turbine.test
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * 成员身份页 ViewModel 的列表/选择/批量纠正/失败重试测试（PRD FR-6.10）。
 *
 * 用真实 ViewModel + fake repositories（不碰 DB）；危险操作的备份顺序与撤销在
 * `IdentityRenameMergeTest` 中覆盖。
 */
@OptIn(ExperimentalCoroutinesApi::class)
class IdentityViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `initial load exposes pending operations members and suggestions`() = runTest(dispatcher) {
        val environment = IdentityTestEnvironment()

        environment.viewModel.state.test {
            assertEquals(IdentityUiState.Loading, awaitItem())
            val content = awaitContent()
            assertEquals(2, content.pending.size)
            assertEquals(2, content.operations.size)
            assertEquals(5, content.allMembers.size)
            assertEquals(1, content.suggestions.size)
            assertEquals("ClashKing", content.suggestions.single().first.canonicalName)
            assertEquals("ClashKing1", content.suggestions.single().second.canonicalName)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `tab switch updates selected tab`() = runTest(dispatcher) {
        val environment = IdentityTestEnvironment()

        environment.viewModel.state.test {
            awaitContent()
            environment.viewModel.selectTab(IdentityTab.OPERATIONS)
            val content = awaitContent { it.tab == IdentityTab.OPERATIONS }
            assertEquals(IdentityTab.OPERATIONS, content.tab)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `toggle pending selection adds and removes record`() = runTest(dispatcher) {
        val environment = IdentityTestEnvironment()

        environment.viewModel.state.test {
            awaitContent()
            environment.viewModel.togglePendingSelection(101L)
            val selected = awaitContent { it.selectedPendingIds == setOf(101L) }
            assertEquals(setOf(101L), selected.selectedPendingIds)

            environment.viewModel.togglePendingSelection(101L)
            val cleared = awaitContent { it.selectedPendingIds.isEmpty() }
            assertTrue(cleared.selectedPendingIds.isEmpty())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `batch correct sends selected ids and reports corrected versus skipped`() = runTest(dispatcher) {
        val environment = IdentityTestEnvironment()

        environment.viewModel.state.test {
            awaitContent()
            environment.viewModel.togglePendingSelection(101L)
            environment.viewModel.togglePendingSelection(102L)
            awaitContent { it.selectedPendingIds.size == 2 }

            environment.viewModel.openPendingTargetPicker()
            val picker = awaitContent { it.dialog is IdentityDialog.PickPendingTarget }
            assertEquals(setOf(101L, 102L), (picker.dialog as IdentityDialog.PickPendingTarget).recordIds)

            environment.viewModel.selectPendingTarget(IdentityFixture.bob.id)
            val done = awaitContent { it.dialog == null && it.selectedPendingIds.isEmpty() && !it.busy }
            assertTrue(done.selectedPendingIds.isEmpty())
            assertEquals(
                listOf(listOf(101L, 102L) to IdentityFixture.bob.id),
                environment.commandRepository.correctCalls,
            )
            assertEquals(listOf("correct"), environment.log.entries)
            val event = environment.viewModel.events.first()
            assertTrue(event is IdentityUiEvent.Message)
            assertEquals(
                IdentityMessage.PendingCorrected(corrected = 2, skipped = 1),
                (event as IdentityUiEvent.Message).message,
            )
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `batch correct failure keeps selection and reports error`() = runTest(dispatcher) {
        val environment = IdentityTestEnvironment()
        environment.commandRepository.correctError = IllegalStateException("db locked")

        environment.viewModel.state.test {
            awaitContent()
            environment.viewModel.togglePendingSelection(101L)
            awaitContent { it.selectedPendingIds == setOf(101L) }
            environment.viewModel.openPendingTargetPicker()
            awaitContent { it.dialog is IdentityDialog.PickPendingTarget }

            environment.viewModel.selectPendingTarget(IdentityFixture.bob.id)
            val content = awaitContent { !it.busy }
            assertEquals(setOf(101L), content.selectedPendingIds)
            assertEquals(
                IdentityMessage.OperationFailed("db locked"),
                (environment.viewModel.events.first() as IdentityUiEvent.Message).message,
            )
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `member search filters visible members`() = runTest(dispatcher) {
        val environment = IdentityTestEnvironment()

        environment.viewModel.state.test {
            awaitContent()
            environment.viewModel.onMemberSearchChange("clash")
            val content = awaitContent { it.memberSearch == "clash" }
            assertEquals(listOf("ClashKing", "ClashKing1"), content.members.map { it.canonicalName })
            assertEquals(5, content.allMembers.size)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `empty pending list is content not failure`() = runTest(dispatcher) {
        val environment = IdentityTestEnvironment(pending = emptyList())

        environment.viewModel.state.test {
            val content = awaitContent()
            assertTrue(content.pending.isEmpty())
            assertEquals(5, content.allMembers.size)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `operation history flow updates are reflected`() = runTest(dispatcher) {
        val environment = IdentityTestEnvironment()

        environment.viewModel.state.test {
            awaitContent()
            environment.identityRepository.operationsFlow.value = emptyList()
            val content = awaitContent { it.operations.isEmpty() }
            assertTrue(content.operations.isEmpty())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `pending flow updates are reflected`() = runTest(dispatcher) {
        val environment = IdentityTestEnvironment()

        environment.viewModel.state.test {
            awaitContent()
            environment.identityRepository.pendingFlow.value = emptyList()
            val content = awaitContent { it.pending.isEmpty() }
            assertTrue(content.pending.isEmpty())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `load failure exposes Failed and retry recovers`() = runTest(dispatcher) {
        val environment = IdentityTestEnvironment()
        environment.identityRepository.historiesError = IllegalStateException("db down")

        environment.viewModel.state.test {
            assertEquals(IdentityUiState.Loading, awaitItem())
            val failed = awaitItem()
            assertTrue(failed is IdentityUiState.Failed)

            environment.identityRepository.historiesError = null
            environment.viewModel.retry()
            val content = awaitContent()
            assertEquals(2, content.pending.size)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `opening target picker without selection does nothing`() = runTest(dispatcher) {
        val environment = IdentityTestEnvironment()

        environment.viewModel.state.test {
            val before = awaitContent()
            environment.viewModel.openPendingTargetPicker()
            val after = environment.viewModel.state.value as IdentityUiState.Content
            assertEquals(before, after)
            assertEquals(null, after.dialog)
            cancelAndIgnoreRemainingEvents()
        }
    }

    private suspend fun ReceiveTurbine<IdentityUiState>.awaitContent(
        predicate: (IdentityUiState.Content) -> Boolean = { true },
    ): IdentityUiState.Content {
        while (true) {
            val item = awaitItem()
            if (item is IdentityUiState.Content && predicate(item)) return item
        }
    }
}
