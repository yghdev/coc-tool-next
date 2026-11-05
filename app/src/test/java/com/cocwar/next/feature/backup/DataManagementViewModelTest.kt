package com.cocwar.next.feature.backup

import com.cocwar.next.domain.backup.AutoBackupFailedException
import com.cocwar.next.domain.backup.BackupFailureReason
import com.cocwar.next.domain.backup.BackupImportException
import com.cocwar.next.domain.backup.BackupParseOutcome
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * 数据管理 ViewModel 单测（PRD FR-8.1 / 8.2 / 8.3 / 8.8）。
 *
 * 仓库与「最近导出记录」都是内存替身；真实 DataStore 的持久化由
 * `BackupStateStoreTest` 覆盖，这里只验证状态机与参数传递，因此断言完全确定。
 */
@OptIn(ExperimentalCoroutinesApi::class)
class DataManagementViewModelTest {

    private val mainDispatcher = StandardTestDispatcher()

    private val fakeStateRepository = FakeBackupStateRepository()

    @Before
    fun setUp() {
        Dispatchers.setMain(mainDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun createViewModel(
        repository: FakeBackupRepository = FakeBackupRepository(),
        csvExportRepository: FakeCsvExportRepository = FakeCsvExportRepository(),
        storageInfoRepository: FakeStorageInfoRepository = FakeStorageInfoRepository(),
    ): DataManagementViewModel {
        val viewModel = DataManagementViewModel(
            repository,
            fakeStateRepository,
            csvExportRepository,
            storageInfoRepository,
        )
        viewModel.ioDispatcher = mainDispatcher
        return viewModel
    }

    // ------------------------------------------------------------------
    // 导出（FR-8.1）
    // ------------------------------------------------------------------

    @Test
    fun `导出成功记录最近导出并提示已导出场数`() = runTest(mainDispatcher) {
        val repository = FakeBackupRepository(localEventCount = 12)
        repository.exportResult = repository.exportResult.copy(eventCount = 12, exportedAt = BACKUP_NOW)
        val viewModel = createViewModel(repository)
        advanceUntilIdle()
        val output = ByteArrayOutputStream()

        viewModel.onExportTargetReady(openOutput = { output }, appVersion = "0.2.0")
        advanceUntilIdle()

        assertEquals(1, repository.exportCalls)
        assertEquals("0.2.0", repository.lastAppVersion)
        assertEquals(BackupUserMessage.Exported(12), viewModel.message.value)
        assertTrue(viewModel.page.value is BackupPage.Overview)
        assertTrue(output.size() > 0)

        val stored = fakeStateRepository.state.first()
        assertEquals(BACKUP_NOW, stored.lastExportAt)
        assertEquals("hash-1", stored.lastExportHash)
    }

    @Test
    fun `打开输出流失败时提示导出失败且不记录`() = runTest(mainDispatcher) {
        val repository = FakeBackupRepository()
        val viewModel = createViewModel(repository)
        advanceUntilIdle()

        viewModel.onExportTargetReady(openOutput = { null }, appVersion = "0.2.0")
        advanceUntilIdle()

        assertEquals(0, repository.exportCalls)
        assertEquals(BackupUserMessage.ExportFailed, viewModel.message.value)
        assertTrue(viewModel.page.value is BackupPage.Overview)
        assertNull(fakeStateRepository.state.first().lastExportAt)
    }

    @Test
    fun `导出抛出异常时回到概览并提示失败`() = runTest(mainDispatcher) {
        val repository = FakeBackupRepository(exportFailure = IOException("disk full"))
        val viewModel = createViewModel(repository)
        advanceUntilIdle()

        viewModel.onExportTargetReady(openOutput = { ByteArrayOutputStream() }, appVersion = "0.2.0")
        advanceUntilIdle()

        assertEquals(1, repository.exportCalls)
        assertEquals(BackupUserMessage.ExportFailed, viewModel.message.value)
        assertTrue(viewModel.page.value is BackupPage.Overview)
    }

    @Test
    fun `空库也可以导出且提示已导出 0 场`() = runTest(mainDispatcher) {
        val repository = FakeBackupRepository(localEventCount = 0)
        repository.exportResult = repository.exportResult.copy(eventCount = 0)
        val viewModel = createViewModel(repository)
        advanceUntilIdle()

        viewModel.onExportTargetReady(openOutput = { ByteArrayOutputStream() }, appVersion = "0.2.0")
        advanceUntilIdle()

        assertEquals(BackupUserMessage.Exported(0), viewModel.message.value)
    }

    // ------------------------------------------------------------------
    // 读取与预览（FR-8.2 第一段）
    // ------------------------------------------------------------------

    @Test
    fun `读取失败按原因进入失败页`() = runTest(mainDispatcher) {
        val repository = FakeBackupRepository(
            parseOutcome = BackupParseOutcome.Failure(
                reason = BackupFailureReason.MISSING_EVENTS_CSV,
                message = "缺少 events.csv",
            ),
        )
        val viewModel = createViewModel(repository)
        advanceUntilIdle()

        viewModel.onImportFileReady(openInput = { ByteArrayInputStream(byteArrayOf(1)) })
        advanceUntilIdle()

        val page = viewModel.page.value
        assertTrue(page is BackupPage.Failure)
        val failure = (page as BackupPage.Failure).failure
        assertEquals(BackupFailureReason.MISSING_EVENTS_CSV, failure.reason)
        assertEquals("缺少 events.csv", failure.message)
        assertEquals(1, repository.readCalls)
    }

    @Test
    fun `读取成功生成预览并显示计数冲突与格式版本警告`() = runTest(mainDispatcher) {
        val content = sampleBackupContent(formatVersionWarning = "该备份由更新版本生成，可能有内容无法还原")
        val repository = FakeBackupRepository(
            localEventCount = 5,
            parseOutcome = BackupParseOutcome.Success(
                content = content,
                warnings = listOf("meta.json 缺失，已忽略"),
            ),
        )
        val viewModel = createViewModel(repository)
        advanceUntilIdle()

        viewModel.onImportFileReady(openInput = { ByteArrayInputStream(byteArrayOf(1)) })
        advanceUntilIdle()

        val page = viewModel.page.value
        assertTrue(page is BackupPage.Preview)
        val preview = page as BackupPage.Preview
        assertEquals(2, preview.summary.newEventCount)
        assertEquals(1, preview.summary.sameEventCount)
        assertEquals(1, preview.summary.conflicts.size)
        assertEquals(3, preview.summary.newMemberCount)
        assertEquals(2, preview.summary.newRosterEntryCount)
        assertEquals(5, preview.localEventCount)
        assertTrue(preview.adoptedKeys.isEmpty())
        assertEquals(listOf("meta.json 缺失，已忽略"), preview.readWarnings)
        assertEquals("该备份由更新版本生成，可能有内容无法还原", preview.formatVersionWarning)
    }

    // ------------------------------------------------------------------
    // 冲突选择与写入（FR-8.2 第二段）
    // ------------------------------------------------------------------

    @Test
    fun `切换采用备份会刷新预览并传递 adoptKeys`() = runTest(mainDispatcher) {
        val repository = FakeBackupRepository()
        val viewModel = createViewModel(repository)
        advanceUntilIdle()
        viewModel.onImportFileReady(openInput = { ByteArrayInputStream(byteArrayOf(1)) })
        advanceUntilIdle()

        viewModel.onToggleAdoptBackup("event-conflict")
        advanceUntilIdle()

        val adopted = viewModel.page.value as BackupPage.Preview
        assertEquals(setOf("event-conflict"), adopted.adoptedKeys)
        assertEquals(setOf("event-conflict"), repository.previewAdoptKeys.last())

        viewModel.onToggleAdoptBackup("event-conflict")
        advanceUntilIdle()
        assertTrue((viewModel.page.value as BackupPage.Preview).adoptedKeys.isEmpty())
        assertTrue(repository.previewAdoptKeys.last().isEmpty())
    }

    @Test
    fun `确认导入把 adoptKeys 传给事务并进入结果页`() = runTest(mainDispatcher) {
        val repository = FakeBackupRepository()
        val viewModel = createViewModel(repository)
        advanceUntilIdle()
        viewModel.onImportFileReady(openInput = { ByteArrayInputStream(byteArrayOf(1)) })
        advanceUntilIdle()
        viewModel.onToggleAdoptBackup("event-conflict")
        advanceUntilIdle()

        viewModel.onConfirmImport()
        advanceUntilIdle()

        assertEquals(1, repository.importCalls)
        assertEquals(setOf("event-conflict"), repository.importAdoptKeys.last())
        assertFalse(repository.lastClearExisting)
        val page = viewModel.page.value
        assertTrue(page is BackupPage.Result)
        assertEquals(repository.importResult, (page as BackupPage.Result).result)
    }

    @Test
    fun `导入失败退回预览并声明本地数据未改变`() = runTest(mainDispatcher) {
        val repository = FakeBackupRepository(
            importFailure = BackupImportException("事务失败"),
        )
        val viewModel = createViewModel(repository)
        advanceUntilIdle()
        viewModel.onImportFileReady(openInput = { ByteArrayInputStream(byteArrayOf(1)) })
        advanceUntilIdle()

        viewModel.onConfirmImport()
        advanceUntilIdle()

        assertEquals(1, repository.importCalls)
        val page = viewModel.page.value
        assertTrue(page is BackupPage.Preview)
        val preview = page as BackupPage.Preview
        assertNotNull(preview.failure)
        assertEquals("事务失败", preview.failure?.message)
        // 预览内容仍在，用户可以重试或取消。
        assertEquals(2, preview.summary.newEventCount)
    }

    // ------------------------------------------------------------------
    // 清空后导入（FR-8.2 / 8.8）
    // ------------------------------------------------------------------

    @Test
    fun `清空后导入必须输入清空二字`() = runTest(mainDispatcher) {
        val repository = FakeBackupRepository()
        val viewModel = createViewModel(repository)
        advanceUntilIdle()
        viewModel.onImportFileReady(openInput = { ByteArrayInputStream(byteArrayOf(1)) })
        advanceUntilIdle()

        viewModel.onRequestClearImport()
        advanceUntilIdle()
        val dialogPage = viewModel.page.value as BackupPage.Preview
        assertNotNull(dialogPage.clearImport)

        viewModel.onClearConfirmTextChange("清")
        viewModel.onConfirmClearImport()
        advanceUntilIdle()
        assertEquals(0, repository.importCalls)
        assertNotNull((viewModel.page.value as BackupPage.Preview).clearImport)

        viewModel.onClearConfirmTextChange("清空")
        viewModel.onConfirmClearImport()
        advanceUntilIdle()

        assertEquals(1, repository.importCalls)
        assertTrue(repository.lastClearExisting)
        assertTrue(viewModel.page.value is BackupPage.Result)
    }

    @Test
    fun `清空后导入自动备份失败时数据不动`() = runTest(mainDispatcher) {
        val repository = FakeBackupRepository(
            importFailure = AutoBackupFailedException("自动备份失败"),
        )
        val viewModel = createViewModel(repository)
        advanceUntilIdle()
        viewModel.onImportFileReady(openInput = { ByteArrayInputStream(byteArrayOf(1)) })
        advanceUntilIdle()

        viewModel.onRequestClearImport()
        viewModel.onClearConfirmTextChange("清空")
        viewModel.onConfirmClearImport()
        advanceUntilIdle()

        val page = viewModel.page.value
        assertTrue(page is BackupPage.Preview)
        assertEquals("自动备份失败", (page as BackupPage.Preview).failure?.message)
        assertEquals(repository.localEventCount, viewModel.localEventCount.value)
    }

    // ------------------------------------------------------------------
    // 概览刷新
    // ------------------------------------------------------------------

    @Test
    fun `导入成功后刷新本机场次数`() = runTest(mainDispatcher) {
        val repository = FakeBackupRepository(localEventCount = 3)
        val viewModel = createViewModel(repository)
        advanceUntilIdle()
        viewModel.onImportFileReady(openInput = { ByteArrayInputStream(byteArrayOf(1)) })
        advanceUntilIdle()

        repository.localEventCount = 6
        viewModel.onConfirmImport()
        advanceUntilIdle()

        assertEquals(6, viewModel.localEventCount.value)
        assertTrue(viewModel.page.value is BackupPage.Result)
    }
}
