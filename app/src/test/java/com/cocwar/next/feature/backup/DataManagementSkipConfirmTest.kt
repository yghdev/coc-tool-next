package com.cocwar.next.feature.backup

import com.cocwar.next.domain.backup.BackupParseOutcome
import com.cocwar.next.domain.backup.SkippedEvent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.ByteArrayInputStream

/**
 * 异常场次确认流程（PRD 第 10 章）。
 *
 * 用户必须在**动数据之前**看到「导入几场 / 跳过几场」，而不是导入完才发现少了场次。
 */
@OptIn(ExperimentalCoroutinesApi::class)
class DataManagementSkipConfirmTest {

    private val mainDispatcher = StandardTestDispatcher()
    private val fakeStateRepository = FakeBackupStateRepository()

    @Before
    fun setUp() = Dispatchers.setMain(mainDispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `backup with skipped events asks for confirmation first`() = runTest(mainDispatcher) {
        val viewModel = createViewModel(anomalousBackup())

        viewModel.onImportFileReady(openInput = { ByteArrayInputStream(byteArrayOf(1)) })
        advanceUntilIdle()

        val page = viewModel.page.value
        assertTrue("应先停在确认页，实际 $page", page is BackupPage.SkipConfirm)
        val confirm = page as BackupPage.SkipConfirm
        assertEquals("正常 1 场 + 异常 1 场", 2, confirm.total)
        assertEquals(1, confirm.kept)
        assertEquals(1, confirm.skipped.size)
        assertEquals("2026110402", confirm.skipped.single().eventName)
    }

    @Test
    fun `confirming proceeds to the normal preview`() = runTest(mainDispatcher) {
        val viewModel = createViewModel(anomalousBackup())
        viewModel.onImportFileReady(openInput = { ByteArrayInputStream(byteArrayOf(1)) })
        advanceUntilIdle()

        viewModel.onConfirmSkipAnomalies()
        advanceUntilIdle()

        assertTrue("确认后应进入预览，实际 ${viewModel.page.value}", viewModel.page.value is BackupPage.Preview)
    }

    @Test
    fun `cancelling returns to overview without touching data`() = runTest(mainDispatcher) {
        val repository = anomalousBackup()
        val viewModel = createViewModel(repository)
        viewModel.onImportFileReady(openInput = { ByteArrayInputStream(byteArrayOf(1)) })
        advanceUntilIdle()

        viewModel.onCancelSkipAnomalies()

        assertEquals(BackupPage.Overview, viewModel.page.value)
        assertEquals("取消不写库", 0, repository.importCalls)
        assertEquals("取消不重复读取", 1, repository.readCalls)
    }

    @Test
    fun `clean backup skips the confirmation page`() = runTest(mainDispatcher) {
        val viewModel = createViewModel(FakeBackupRepository())

        viewModel.onImportFileReady(openInput = { ByteArrayInputStream(byteArrayOf(1)) })
        advanceUntilIdle()

        assertTrue(viewModel.page.value is BackupPage.Preview)
    }

    private fun anomalousBackup() = FakeBackupRepository(
        parseOutcome = BackupParseOutcome.Success(
            sampleBackupContent().copy(
                skippedEvents = listOf(
                    SkippedEvent(
                        eventKey = "event-bad",
                        eventName = "2026110402",
                        reason = "该场没有任何成员数据",
                    ),
                ),
            ),
        ),
    )

    private fun createViewModel(repository: FakeBackupRepository): DataManagementViewModel {
        val viewModel = DataManagementViewModel(
            repository,
            fakeStateRepository,
            FakeCsvExportRepository(),
            FakeStorageInfoRepository(),
        )
        viewModel.ioDispatcher = mainDispatcher
        return viewModel
    }
}
