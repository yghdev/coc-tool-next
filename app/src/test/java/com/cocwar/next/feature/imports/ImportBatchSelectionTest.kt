package com.cocwar.next.feature.imports

import com.cocwar.next.domain.repository.DuplicateSourceBatchException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 截图批次 → 保存请求（阶段3B）。
 *
 * 断言的是「保存请求里到底带没带批次」，以及「批次重复时用户看到的是哪个失败类型」，
 * 不碰 Compose：材料的禁用/空态由 [ScreenshotMaterialTest] 覆盖。
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ImportBatchSelectionTest : ImportViewModelTestBase() {

    @Test
    fun `选中批次后保存请求带上 sourceBatchId`() = runTest(mainDispatcher) {
        val importRepository = FakeWarImportRepository()
        val viewModel = createImportViewModel(importRepository = importRepository)

        viewModel.onSourceBatchSelected("batch-1")
        parseToPreview(viewModel, "甲,1,3,80")
        viewModel.onRequestSave()
        advanceUntilIdle()

        assertEquals("batch-1", importRepository.lastRequest.sourceBatchId)
    }

    @Test
    fun `没有选中批次时保存请求不带批次`() = runTest(mainDispatcher) {
        val importRepository = FakeWarImportRepository()
        val viewModel = createImportViewModel(importRepository = importRepository)

        parseToPreview(viewModel, "甲,1,3,80")
        viewModel.onRequestSave()
        advanceUntilIdle()

        assertNull(importRepository.lastRequest.sourceBatchId)
    }

    @Test
    fun `导入成功后清空选中的批次`() = runTest(mainDispatcher) {
        val importRepository = FakeWarImportRepository()
        val viewModel = createImportViewModel(importRepository = importRepository)

        viewModel.onSourceBatchSelected("batch-1")
        parseToPreview(viewModel, "甲,1,3,80")
        viewModel.onRequestSave()
        advanceUntilIdle()

        assertEquals(1, importRepository.commitCalls)
        assertNull("同一批截图不能连着记两次", viewModel.selectedBatchId.value)
    }

    @Test
    fun `手工粘贴 CSV 会清掉批次来源`() = runTest(mainDispatcher) {
        val importRepository = FakeWarImportRepository()
        val viewModel = createImportViewModel(importRepository = importRepository)

        viewModel.onSourceBatchSelected("batch-1")
        viewModel.onClipboardLoaded("甲,1,3,80")
        viewModel.onParseClicked()
        advanceUntilIdle()
        viewModel.onRequestSave()
        advanceUntilIdle()

        assertNull(importRepository.lastRequest.sourceBatchId)
    }

    @Test
    fun `批次重复导入的失败类型带战报名与场次号`() = runTest(mainDispatcher) {
        val importRepository = FakeWarImportRepository(
            failure = DuplicateSourceBatchException(eventName = "0260301", ordinal = 2),
        )
        val viewModel = createImportViewModel(importRepository = importRepository)

        viewModel.onSourceBatchSelected("batch-1")
        parseToPreview(viewModel, "甲,1,3,80")
        viewModel.onRequestSave()
        advanceUntilIdle()

        val failure = (viewModel.state.value as ImportUiState.Preview).data.saveFailure
        assertTrue("期望重复批次失败类型，实际：$failure", failure is ImportFailure.DuplicateBatch)
        val duplicate = failure as ImportFailure.DuplicateBatch
        assertEquals("0260301", duplicate.eventName)
        assertEquals(2, duplicate.ordinal ?: -1)
    }
}
