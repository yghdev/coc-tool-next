package com.cocwar.next.feature.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.cocwar.next.core.datastore.BackupState
import com.cocwar.next.core.datastore.BackupStateRepository
import com.cocwar.next.core.datastore.SettingsDataStore
import com.cocwar.next.core.datastore.ThemeMode
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * 设置页 ViewModel（PRD FR-10.3 主题三选一）。
 *
 * 用真实 Preferences DataStore（临时文件）而不是假实现：这一层要验证的正是
 * 「三选一真的落盘、重建后能读回」，用假存储会把最容易坏的地方测掉。
 * viewModelScope 默认跑在 Dispatchers.Main 上，这里换成 Unconfined 测试调度器，
 * 避免 Robolectric 主线程被 runBlocking 堵住。
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class SettingsViewModelTest {

    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private lateinit var scope: CoroutineScope
    private lateinit var settingsDataStore: SettingsDataStore
    private lateinit var backupStateRepository: FakeBackupStateRepository

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        val file = File(temporaryFolder.newFolder("settings-datastore"), "settings.preferences_pb")
        val dataStore: DataStore<Preferences> = PreferenceDataStoreFactory.create(
            scope = scope,
            produceFile = { file },
        )
        settingsDataStore = SettingsDataStore(dataStore)
        backupStateRepository = FakeBackupStateRepository()
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
        // 取消 DataStore 内部协程后临时目录才能被删除。
        scope.cancel()
    }

    @Test
    fun `starts on SYSTEM before anything is stored`() = runBlocking {
        val viewModel = SettingsViewModel(settingsDataStore, backupStateRepository)

        assertEquals(ThemeMode.SYSTEM, viewModel.themeMode.first())
    }

    @Test
    fun `selecting a theme emits the new mode`() = runBlocking {
        val viewModel = SettingsViewModel(settingsDataStore, backupStateRepository)

        viewModel.setThemeMode(ThemeMode.DARK)

        val mode = withTimeout(READ_TIMEOUT_MILLIS) { viewModel.themeMode.first { it == ThemeMode.DARK } }
        assertEquals(ThemeMode.DARK, mode)
    }

    @Test
    fun `rebuilding the view model reads the persisted mode`() = runBlocking {
        SettingsViewModel(settingsDataStore, backupStateRepository).setThemeMode(ThemeMode.LIGHT)
        val rebuilt = SettingsViewModel(settingsDataStore, backupStateRepository)

        val mode = withTimeout(READ_TIMEOUT_MILLIS) { rebuilt.themeMode.first { it == ThemeMode.LIGHT } }
        assertEquals(ThemeMode.LIGHT, mode)
    }

    @Test
    fun `last export time comes from the backup state repository`() = runBlocking {
        val repo = FakeBackupStateRepository(
            BackupState(lastExportAt = 1_700_000_000_000L, lastExportHash = null),
        )
        val viewModel = SettingsViewModel(settingsDataStore, repo)

        val at = withTimeout(READ_TIMEOUT_MILLIS) { viewModel.lastExportAt.first { it != null } }
        assertEquals(1_700_000_000_000L, at)
    }

    private companion object {
        /** 真实 IO 上界；正常几十毫秒，超时说明落盘链路断了。 */
        const val READ_TIMEOUT_MILLIS = 5_000L
    }
}

/** 内存版最近备份记录：设置页只读它的 lastExportAt。 */
private class FakeBackupStateRepository(
    initial: BackupState = BackupState(lastExportAt = null, lastExportHash = null),
) : BackupStateRepository {

    private val stateFlow = MutableStateFlow(initial)

    override val state: Flow<BackupState> = stateFlow

    override suspend fun recordExport(exportedAt: Long, logicalHash: String) {
        stateFlow.value = BackupState(lastExportAt = exportedAt, lastExportHash = logicalHash)
    }
}
