package com.cocwar.next.feature.backup

import com.cocwar.next.core.datastore.BackupState
import com.cocwar.next.domain.export.BackupReminder
import com.cocwar.next.domain.export.CsvExportFormatter
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.OutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * 数据管理 M5：全量 CSV 导出 + 14 天备份提醒 ViewModel 测试。
 *
 * 全部使用内存 fake（不碰 SAF/文件系统/DataStore），验证编码（UTF-8 BOM）、
 * 防重入、失败路径与提醒策略的页面接线。
 */
@OptIn(ExperimentalCoroutinesApi::class)
class DataManagementCsvExportTest {

    private val dispatcher = StandardTestDispatcher()

    private val dayMillis = 86_400_000L

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun createViewModel(
        repository: FakeBackupRepository = FakeBackupRepository(),
        csvRepository: FakeCsvExportRepository = FakeCsvExportRepository(),
        stateRepository: FakeBackupStateRepository = FakeBackupStateRepository(),
        now: Long = BACKUP_NOW,
        storageInfoRepository: FakeStorageInfoRepository = FakeStorageInfoRepository(),
    ): DataManagementViewModel {
        val viewModel = DataManagementViewModel(
            repository,
            stateRepository,
            csvRepository,
            storageInfoRepository,
        )
        viewModel.ioDispatcher = dispatcher
        viewModel.nowMillis = { now }
        return viewModel
    }

    // ------------------------------------------------------------------
    // CSV 导出
    // ------------------------------------------------------------------

    @Test
    fun `csv export writes UTF-8 BOM header and rows`() = runTest(dispatcher) {
        val csvRepository = FakeCsvExportRepository()
        val viewModel = createViewModel(csvRepository = csvRepository)
        advanceUntilIdle()

        val output = ByteArrayOutputStream()
        viewModel.exportAllCsv(openOutput = { output })
        advanceUntilIdle()

        val bytes = output.toByteArray()
        assertTrue("文件必须非空", bytes.size > 3)
        assertEquals(0xEF, bytes[0].toInt() and 0xFF)
        assertEquals(0xBB, bytes[1].toInt() and 0xFF)
        assertEquals(0xBF, bytes[2].toInt() and 0xFF)

        val content = String(bytes, Charsets.UTF_8)
        assertTrue(content.startsWith("\uFEFF" + CsvExportFormatter.HEADER))
        assertTrue(content.contains("余味"))
        assertTrue(content.contains("阿丙"))
        assertEquals(BackupUserMessage.CsvExported(2), viewModel.message.value)
        assertFalse(viewModel.csvExportInProgress.value)
    }

    @Test
    fun `empty database exports header only and reports zero rows`() = runTest(dispatcher) {
        val csvRepository = FakeCsvExportRepository().apply { events = emptyList() }
        val viewModel = createViewModel(csvRepository = csvRepository)
        advanceUntilIdle()

        val output = ByteArrayOutputStream()
        viewModel.exportAllCsv(openOutput = { output })
        advanceUntilIdle()

        val content = String(output.toByteArray(), Charsets.UTF_8)
        assertEquals("\uFEFF" + CsvExportFormatter.HEADER + "\n", content)
        assertEquals(BackupUserMessage.CsvExported(0), viewModel.message.value)
    }

    @Test
    fun `open output returning null reports failure`() = runTest(dispatcher) {
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.exportAllCsv(openOutput = { null })
        advanceUntilIdle()

        assertEquals(BackupUserMessage.CsvExportFailed, viewModel.message.value)
        assertFalse(viewModel.csvExportInProgress.value)
    }

    @Test
    fun `repository failure reports failure`() = runTest(dispatcher) {
        val csvRepository = FakeCsvExportRepository().apply {
            loadFailure = IOException("db broken")
        }
        val viewModel = createViewModel(csvRepository = csvRepository)
        advanceUntilIdle()

        viewModel.exportAllCsv(openOutput = { ByteArrayOutputStream() })
        advanceUntilIdle()

        assertEquals(BackupUserMessage.CsvExportFailed, viewModel.message.value)
    }

    @Test
    fun `write failure reports failure`() = runTest(dispatcher) {
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.exportAllCsv(openOutput = { FailingOutputStream })
        advanceUntilIdle()

        assertEquals(BackupUserMessage.CsvExportFailed, viewModel.message.value)
    }

    @Test
    fun `second export while in progress is ignored`() = runTest(dispatcher) {
        val csvRepository = FakeCsvExportRepository()
        val viewModel = createViewModel(csvRepository = csvRepository)
        advanceUntilIdle()

        viewModel.exportAllCsv(openOutput = { ByteArrayOutputStream() })
        viewModel.exportAllCsv(openOutput = { ByteArrayOutputStream() })
        advanceUntilIdle()

        assertEquals(1, csvRepository.loadAllCalls)
    }

    @Test
    fun `csv export refreshes reminder hash`() = runTest(dispatcher) {
        val repository = FakeBackupRepository(localEventCount = 3)
        val viewModel = createViewModel(repository = repository)
        advanceUntilIdle()
        val before = repository.hashCalls

        viewModel.exportAllCsv(openOutput = { ByteArrayOutputStream() })
        advanceUntilIdle()

        assertTrue("导出后应重新计算提醒（刷新 hash）", repository.hashCalls > before)
    }

    // ------------------------------------------------------------------
    // 14 天备份提醒
    // ------------------------------------------------------------------

    @Test
    fun `never exported with data shows never exported reminder`() = runTest(dispatcher) {
        val viewModel = createViewModel(repository = FakeBackupRepository(localEventCount = 5))
        advanceUntilIdle()

        val reminder = viewModel.reminder.value
        assertEquals(BackupReminder.Kind.NEVER_EXPORTED, reminder?.kind)
        assertNull(reminder?.daysSinceExport)
    }

    @Test
    fun `empty database never shows reminder`() = runTest(dispatcher) {
        val viewModel = createViewModel(repository = FakeBackupRepository(localEventCount = 0))
        advanceUntilIdle()

        assertNull(viewModel.reminder.value)
    }

    @Test
    fun `13 days old with changed data does not remind`() = runTest(dispatcher) {
        val repository = FakeBackupRepository(localEventCount = 5).apply { currentHash = "hash-new" }
        val state = FakeBackupStateRepository(
            BackupState(lastExportAt = BACKUP_NOW - 13 * dayMillis, lastExportHash = "hash-old"),
        )
        val viewModel = createViewModel(repository = repository, stateRepository = state)
        advanceUntilIdle()

        assertNull(viewModel.reminder.value)
    }

    @Test
    fun `15 days old with changed data shows stale reminder`() = runTest(dispatcher) {
        val repository = FakeBackupRepository(localEventCount = 5).apply { currentHash = "hash-new" }
        val state = FakeBackupStateRepository(
            BackupState(lastExportAt = BACKUP_NOW - 15 * dayMillis, lastExportHash = "hash-old"),
        )
        val viewModel = createViewModel(repository = repository, stateRepository = state)
        advanceUntilIdle()

        val reminder = viewModel.reminder.value
        assertEquals(BackupReminder.Kind.STALE_AND_CHANGED, reminder?.kind)
        assertEquals(15L, reminder?.daysSinceExport)
        assertEquals(true, reminder?.dataChanged)
    }

    @Test
    fun `15 days old with unchanged hash does not remind`() = runTest(dispatcher) {
        val repository = FakeBackupRepository(localEventCount = 5).apply { currentHash = "hash-same" }
        val state = FakeBackupStateRepository(
            BackupState(lastExportAt = BACKUP_NOW - 15 * dayMillis, lastExportHash = "hash-same"),
        )
        val viewModel = createViewModel(repository = repository, stateRepository = state)
        advanceUntilIdle()

        assertNull("打开页面时 hash 未变不应误报", viewModel.reminder.value)
    }

    @Test
    fun `exactly 14 days old does not remind`() = runTest(dispatcher) {
        val repository = FakeBackupRepository(localEventCount = 5).apply { currentHash = "hash-new" }
        val state = FakeBackupStateRepository(
            BackupState(lastExportAt = BACKUP_NOW - 14 * dayMillis, lastExportHash = "hash-old"),
        )
        val viewModel = createViewModel(repository = repository, stateRepository = state)
        advanceUntilIdle()

        assertNull("阈值是严格大于 14 天", viewModel.reminder.value)
    }

    @Test
    fun `missing last export hash treats data as changed`() = runTest(dispatcher) {
        val repository = FakeBackupRepository(localEventCount = 5).apply { currentHash = "hash-new" }
        val state = FakeBackupStateRepository(
            BackupState(lastExportAt = BACKUP_NOW - 15 * dayMillis, lastExportHash = null),
        )
        val viewModel = createViewModel(repository = repository, stateRepository = state)
        advanceUntilIdle()

        assertEquals(BackupReminder.Kind.STALE_AND_CHANGED, viewModel.reminder.value?.kind)
    }

    @Test
    fun `clock rollback is treated as zero days`() = runTest(dispatcher) {
        val repository = FakeBackupRepository(localEventCount = 5).apply { currentHash = "hash-new" }
        val state = FakeBackupStateRepository(
            BackupState(lastExportAt = BACKUP_NOW + dayMillis, lastExportHash = "hash-old"),
        )
        val viewModel = createViewModel(repository = repository, stateRepository = state)
        advanceUntilIdle()

        assertNull(viewModel.reminder.value)
    }

    @Test
    fun `refresh reminder hides banner after hash matches last export`() = runTest(dispatcher) {
        val repository = FakeBackupRepository(localEventCount = 5).apply { currentHash = "hash-new" }
        val state = FakeBackupStateRepository(
            BackupState(lastExportAt = BACKUP_NOW - 15 * dayMillis, lastExportHash = "hash-old"),
        )
        val viewModel = createViewModel(repository = repository, stateRepository = state)
        advanceUntilIdle()
        assertTrue(viewModel.reminder.value != null)

        repository.currentHash = "hash-old"
        viewModel.refreshReminder()
        advanceUntilIdle()

        assertNull(viewModel.reminder.value)
    }

    @Test
    fun `zip export refreshes reminder after recording last export`() = runTest(dispatcher) {
        val repository = FakeBackupRepository(localEventCount = 5).apply { currentHash = "hash-new" }
        repository.exportResult = repository.exportResult.copy(
            logicalHash = "hash-new",
            exportedAt = BACKUP_NOW,
        )
        val state = FakeBackupStateRepository(
            BackupState(lastExportAt = BACKUP_NOW - 15 * dayMillis, lastExportHash = "hash-old"),
        )
        val viewModel = createViewModel(repository = repository, stateRepository = state)
        advanceUntilIdle()
        assertEquals(BackupReminder.Kind.STALE_AND_CHANGED, viewModel.reminder.value?.kind)

        viewModel.onExportTargetReady(openOutput = { ByteArrayOutputStream() }, appVersion = "0.6.0")
        advanceUntilIdle()

        assertNull("导出成功后应重新记录 hash 并隐藏黄条", viewModel.reminder.value)
    }

    @Test
    fun `back to overview refreshes reminder`() = runTest(dispatcher) {
        val repository = FakeBackupRepository(localEventCount = 5).apply { currentHash = "hash-new" }
        val state = FakeBackupStateRepository(
            BackupState(lastExportAt = BACKUP_NOW - 15 * dayMillis, lastExportHash = "hash-old"),
        )
        val viewModel = createViewModel(repository = repository, stateRepository = state)
        advanceUntilIdle()
        assertTrue(viewModel.reminder.value != null)

        repository.currentHash = "hash-old"
        viewModel.onBackToOverview()
        advanceUntilIdle()

        assertNull(viewModel.reminder.value)
    }

    /** 写入即抛 IO 异常的流，用于覆盖「写文件失败」。 */
    private object FailingOutputStream : OutputStream() {
        override fun write(b: Int) {
            throw IOException("磁盘已满")
        }

        override fun write(b: ByteArray, off: Int, len: Int) {
            throw IOException("磁盘已满")
        }
    }
}
