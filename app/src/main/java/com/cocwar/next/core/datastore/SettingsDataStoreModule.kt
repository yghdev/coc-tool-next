package com.cocwar.next.core.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStoreFile
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/** UI 偏好 DataStore 的文件名（位于应用私有目录 `datastore/` 下）。 */
private const val SETTINGS_FILE_NAME = "settings"

/**
 * 提供主题偏好的 [DataStore]。
 *
 * 用 [PreferenceDataStoreFactory] 而不是 `Context.preferencesDataStore` 委托，
 * 是为了让 [SettingsDataStore] 保持可注入、可测试（测试用临时文件构造同一个 DataStore）。
 */
@Module
@InstallIn(SingletonComponent::class)
object SettingsDataStoreModule {

    @Provides
    @Singleton
    fun providePreferencesDataStore(
        @ApplicationContext context: Context,
    ): DataStore<Preferences> = PreferenceDataStoreFactory.create(
        produceFile = { context.preferencesDataStoreFile(SETTINGS_FILE_NAME) },
    )
}
