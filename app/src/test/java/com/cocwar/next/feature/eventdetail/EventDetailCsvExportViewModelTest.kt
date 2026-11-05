package com.cocwar.next.feature.eventdetail

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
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
 * 详情页单场 CSV 导出 ViewModel 测试（FR-3.6 / FR-8.4 11 列契约）。
 *
 * 期望值来自 PRD 冻结表头与 fixture 手算，不来自历史实现：
 * - 表头必须逐字等于 FR-8.4 的 11 列；
 * - 时间固定东八区 `yyyy-MM-dd HH:mm`；
 * - 空进攻槽补 `0` 与空对手序号；
 * - 成功只通过 SharedFlow 发出文本，ViewModel 不碰剪贴板。
 */
@OptIn(ExperimentalCoroutinesApi::class)
class EventDetailCsvExportViewModelTest {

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
    fun `export emits formatted single event csv`() = runTest(dispatcher) {
        val environment = TestEnvironment()
        environment.viewModel.loadContent()

        val csv = environment.viewModel.awaitNextCsv { environment.viewModel.exportCsv() }

        assertEquals(expectedSingleCsv(), csv)
        assertEquals(listOf(EVENT_ID), environment.csvExportRepository.loadEventCalls)
    }

    @Test
    fun `header is the frozen eleven column contract and csv ends with newline`() = runTest(dispatcher) {
        val environment = TestEnvironment()
        environment.viewModel.loadContent()

        val csv = environment.viewModel.awaitNextCsv { environment.viewModel.exportCsv() }

        val lines = csv.trimEnd('\n').lines()
        assertEquals(CSV_HEADER, lines.first())
        assertEquals(2, lines.size)
        assertTrue("CSV 必须以换行结尾（FR-8.4）", csv.endsWith("\n"))
    }

    @Test
    fun `export before load emits not loaded error and does not read repository`() = runTest(dispatcher) {
        val environment = TestEnvironment()

        val error = environment.viewModel.awaitNextEvent { environment.viewModel.exportCsv() }

        assertEquals(EventDetailUiEvent.Error(EventDetailError.ExportNotLoaded), error)
        assertTrue(environment.csvExportRepository.loadEventCalls.isEmpty())
    }

    @Test
    fun `missing event emits not found error`() = runTest(dispatcher) {
        val environment = TestEnvironment(csvEvents = emptyMap())
        environment.viewModel.loadContent()

        val error = environment.viewModel.awaitNextEvent { environment.viewModel.exportCsv() }

        assertEquals(EventDetailUiEvent.Error(EventDetailError.ExportEventNotFound), error)
    }

    @Test
    fun `read failure emits generic export failed without leaking detail`() = runTest(dispatcher) {
        val environment = TestEnvironment()
        environment.csvExportRepository.loadError =
            IllegalStateException("secret raw csv content")
        environment.viewModel.loadContent()

        val error = environment.viewModel.awaitNextEvent { environment.viewModel.exportCsv() }

        // 错误事件只有分类，不携带异常文本/CSV 内容。
        assertEquals(EventDetailUiEvent.Error(EventDetailError.ExportFailed), error)
    }

    @Test
    fun `export ignores repeated clicks while in flight`() = runTest(dispatcher) {
        val environment = TestEnvironment()
        environment.viewModel.loadContent()
        val gate = CompletableDeferred<Unit>()
        environment.csvExportRepository.gate = gate

        val csvDeferred = async { environment.viewModel.csvExports.first() }
        environment.viewModel.exportCsv()
        environment.viewModel.exportCsv()
        dispatcher.scheduler.runCurrent()

        assertEquals(1, environment.csvExportRepository.loadEventCalls.size)

        gate.complete(Unit)
        val csv = csvDeferred.await()
        dispatcher.scheduler.runCurrent()
        assertEquals(expectedSingleCsv(), csv)
    }

    @Test
    fun `export can run again after the previous export finished`() = runTest(dispatcher) {
        val environment = TestEnvironment()
        environment.viewModel.loadContent()

        val first = environment.viewModel.awaitNextCsv { environment.viewModel.exportCsv() }
        val second = environment.viewModel.awaitNextCsv { environment.viewModel.exportCsv() }

        assertEquals(expectedSingleCsv(), first)
        assertEquals(expectedSingleCsv(), second)
        assertEquals(2, environment.csvExportRepository.loadEventCalls.size)
    }

    @Test
    fun `export uses the loaded event id`() = runTest(dispatcher) {
        val environment = TestEnvironment()
        environment.viewModel.loadContent()

        environment.viewModel.awaitNextCsv { environment.viewModel.exportCsv() }

        assertEquals(listOf(EVENT_ID), environment.csvExportRepository.loadEventCalls)
    }

    // ------------------------------------------------------------------
    // helpers
    // ------------------------------------------------------------------

    /** 先订阅 SharedFlow 再触发导出，避免漏掉无回放的一次性事件。 */
    private suspend fun EventDetailViewModel.awaitNextCsv(trigger: () -> Unit): String =
        coroutineScope {
            val deferred = async { csvExports.first() }
            trigger()
            deferred.await()
        }

    private suspend fun EventDetailViewModel.awaitNextEvent(trigger: () -> Unit): EventDetailUiEvent =
        coroutineScope {
            val deferred = async { events.first() }
            trigger()
            deferred.await()
        }

    private suspend fun EventDetailViewModel.loadContent(): EventDetailUiState.Content {
        load(EVENT_ID)
        return state.first { it is EventDetailUiState.Content } as EventDetailUiState.Content
    }

    /**
     * 手算期望（FR-8.4）：1 场部落战、1 名 rank1 首领，第 1 刀 100% 打对手 1，第 2 刀未打。
     *
     * 事件时间固定为东八区 2026-11-04 18:30。
     */
    private fun expectedSingleCsv(): String = buildString {
        appendLine(CSV_HEADER)
        appendLine("0261101,部落战,2026-11-04 18:30,余味,1,首领,3,100,0,1,")
    }

    private companion object {
        const val CSV_HEADER =
            "事件名称,类型,时间,成员名,排名,职位,总星数,进攻1摧毁率,进攻2摧毁率,进攻1对手序号,进攻2对手序号"
    }
}
