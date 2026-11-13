package com.cocwar.next.feature.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.cocwar.next.core.datastore.SettingsDataStore
import com.cocwar.next.core.datastore.ThemeMode
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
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
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
        // 取消 DataStore 内部协程后临时目录才能被删除。
        scope.cancel()
    }

    @Test
    fun `starts on SYSTEM before anything is stored`() = runBlocking {
        val viewModel = SettingsViewModel(settingsDataStore)

        assertEquals(ThemeMode.SYSTEM, viewModel.themeMode.first())
    }

    @Test
    fun `selecting a theme emits the new mode`() = runBlocking {
        val viewModel = SettingsViewModel(settingsDataStore)

        viewModel.setThemeMode(ThemeMode.DARK)

        val mode = withTimeout(READ_TIMEOUT_MILLIS) { viewModel.themeMode.first { it == ThemeMode.DARK } }
        assertEquals(ThemeMode.DARK, mode)
    }

    @Test
    fun `rebuilding the view model reads the persisted mode`() = runBlocking {
        SettingsViewModel(settingsDataStore).setThemeMode(ThemeMode.LIGHT)
        val rebuilt = SettingsViewModel(settingsDataStore)

        val mode = withTimeout(READ_TIMEOUT_MILLIS) { rebuilt.themeMode.first { it == ThemeMode.LIGHT } }
        assertEquals(ThemeMode.LIGHT, mode)
    }

    private companion object {
        /** 真实 IO 上界；正常几十毫秒，超时说明落盘链路断了。 */
        const val READ_TIMEOUT_MILLIS = 5_000L
    }
}
