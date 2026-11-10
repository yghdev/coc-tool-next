package com.cocwar.next.core.datastore

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * 主题偏好持久化测试：用临时文件构造真实 Preferences DataStore，验证写入后 Flow 值更新。
 *
 * 用 Robolectric 而不是纯 JVM：DataStore 的落盘按 `Build.VERSION.SDK_INT` 分支
 * （>=26 走 `Files.move(ATOMIC_MOVE, REPLACE_EXISTING)`，否则退回 `File.renameTo`）。
 * 纯 JVM 单测里 SDK_INT=0，会落到 App 真机永远不会走的 legacy 分支，且该分支在
 * Windows 上无法覆盖已存在文件（NTFS 语义）。跑在 sdk=35 上才是真机路径。
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class SettingsDataStoreTest {

    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private lateinit var scope: CoroutineScope
    private lateinit var dataStore: DataStore<Preferences>
    private lateinit var settingsDataStore: SettingsDataStore

    @Before
    fun setUp() {
        scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        val dataStoreFile = File(temporaryFolder.newFolder("datastore"), "settings.preferences_pb")
        dataStore = PreferenceDataStoreFactory.create(
            scope = scope,
            produceFile = { dataStoreFile },
        )
        settingsDataStore = SettingsDataStore(dataStore)
    }

    @After
    fun tearDown() {
        // 取消 DataStore 内部协程后临时目录才能被删除。
        scope.cancel()
    }

    @Test
    fun `defaults to SYSTEM when no preference has been stored`() = runTest {
        assertEquals(ThemeMode.SYSTEM, settingsDataStore.themeMode.first())
    }

    @Test
    fun `observes the light theme after writing it`() = runTest {
        settingsDataStore.setThemeMode(ThemeMode.LIGHT)

        assertEquals(ThemeMode.LIGHT, settingsDataStore.themeMode.first())
    }

    @Test
    fun `observes every theme mode change`() = runTest {
        settingsDataStore.setThemeMode(ThemeMode.DARK)
        assertEquals(ThemeMode.DARK, settingsDataStore.themeMode.first())

        settingsDataStore.setThemeMode(ThemeMode.LIGHT)
        assertEquals(ThemeMode.LIGHT, settingsDataStore.themeMode.first())

        settingsDataStore.setThemeMode(ThemeMode.SYSTEM)
        assertEquals(ThemeMode.SYSTEM, settingsDataStore.themeMode.first())
    }

    @Test
    fun `falls back to SYSTEM when the stored wire value is unknown`() = runTest {
        dataStore.edit { preferences ->
            preferences[ThemeModePreferenceKey] = "broken-wire-value"
        }

        assertEquals(ThemeMode.SYSTEM, settingsDataStore.themeMode.first())
    }
}
