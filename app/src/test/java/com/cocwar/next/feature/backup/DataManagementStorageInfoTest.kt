package com.cocwar.next.feature.backup

import com.cocwar.next.domain.storage.StorageInfo
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

/**
 * 数据管理 ViewModel 的本机占用加载（PRD FR-8.7）：
 * 正常加载、失败静默为 null（不阻塞备份/CSV 功能）、返回概览时刷新。
 */
@OptIn(ExperimentalCoroutinesApi::class)
class DataManagementStorageInfoTest {

    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun createViewModel(
        storageInfoRepository: FakeStorageInfoRepository = FakeStorageInfoRepository(),
        backupRepository: FakeBackupRepository = FakeBackupRepository(localEventCount = 3),
    ): DataManagementViewModel {
        val viewModel = DataManagementViewModel(
            backupRepository,
            FakeBackupStateRepository(),
            FakeCsvExportRepository(),
            storageInfoRepository,
        )
        viewModel.ioDispatcher = dispatcher
        return viewModel
    }

    @Test
    fun `storage info is loaded on page enter`() = runTest(dispatcher) {
        val info = StorageInfo(
            databaseBytes = 2L * 1024 * 1024,
            backupBytes = 3L * 1024 * 1024,
            screenshotBytes = 4L * 1024 * 1024,
        )
        val storageRepository = FakeStorageInfoRepository(info = info)
        val viewModel = createViewModel(storageInfoRepository = storageRepository)

        advanceUntilIdle()

        assertEquals(info, viewModel.storageInfo.value)
        assertEquals(1, storageRepository.loadCalls)
    }

    @Test
    fun `storage info failure is silent and does not block other data`() = runTest(dispatcher) {
        val storageRepository = FakeStorageInfoRepository(failure = IOException("disk probe failed"))
        val viewModel = createViewModel(storageInfoRepository = storageRepository)

        advanceUntilIdle()

        assertNull(viewModel.storageInfo.value)
        // 其他功能不受影响：本机战报数照常读出。
        assertEquals(3, viewModel.localEventCount.value)
    }

    @Test
    fun `storage info refreshes when returning to overview`() = runTest(dispatcher) {
        val storageRepository = FakeStorageInfoRepository()
        val viewModel = createViewModel(storageInfoRepository = storageRepository)
        advanceUntilIdle()

        viewModel.onBackToOverview()
        advanceUntilIdle()

        assertEquals(2, storageRepository.loadCalls)
    }
}
