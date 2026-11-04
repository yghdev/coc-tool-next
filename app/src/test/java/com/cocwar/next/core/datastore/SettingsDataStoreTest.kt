package com.cocwar.next.core.datastore

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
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

/**
 * 主题偏好持久化测试：用临时文件构造真实 Preferences DataStore，验证写入后 Flow 值更新。
 *
 * 不依赖 Android 环境（JVM 单测），不 mock DataStore —— 测的是真实的读写路径。
 */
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
