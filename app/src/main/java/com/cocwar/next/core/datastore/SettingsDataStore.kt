package com.cocwar.next.core.datastore

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** Preferences DataStore 里主题模式的键。键名属于持久化契约，改名会让已有偏好失效。 */
internal val ThemeModePreferenceKey = stringPreferencesKey("theme_mode")

/**
 * UI 偏好的唯一读写入口（当前只有主题模式）。
 *
 * 为什么单独一层：UI 偏好不是业务数据，不写 Room、不进备份（PRD 7.8）；
 * 屏幕与 ViewModel 只依赖本类，不直接碰 DataStore API。
 *
 * 持久化文件由 [SettingsDataStoreModule] 提供，进程内单例（DataStore 同一文件只允许一个实例）。
 */
@Singleton
class SettingsDataStore @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) {

    /** 主题模式流；未设置过或存值损坏时发射 [ThemeMode.SYSTEM]。 */
    val themeMode: Flow<ThemeMode> = dataStore.data.map { preferences ->
        ThemeMode.fromWireValue(preferences[ThemeModePreferenceKey])
    }

    /** 持久化主题模式；返回即代表写入完成。 */
    suspend fun setThemeMode(mode: ThemeMode) {
        dataStore.edit { preferences ->
            preferences[ThemeModePreferenceKey] = mode.wireValue
        }
    }
}
