package com.cocwar.next.core.datastore

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** 最近一次导出的记录（PRD FR-8.1「导出成功后记录 lastExportAt 与数据指纹」）。 */
data class BackupState(
    /** 最近导出时间（epoch ms）；从未导出为 null。 */
    val lastExportAt: Long?,
    /** 当时的数据指纹 `logicalHash`（PRD 7.7）；从未导出为 null。 */
    val lastExportHash: String?,
)

/**
 * 最近导出记录的读写契约（PRD FR-8.1 / 8.6）。
 *
 * 抽成接口是为了让 ViewModel 的 JVM 单测注入内存实现，
 * 不必在断言里与真实 DataStore 的异步写回赛跑。
 */
interface BackupStateRepository {

    /** 最近导出记录；未导出过时两个字段都是 null。 */
    val state: Flow<BackupState>

    /** 导出成功后记录时间与指纹；返回即代表写入完成。 */
    suspend fun recordExport(exportedAt: Long, logicalHash: String)
}

/** Preferences DataStore 里的键。键名属于持久化契约，改名会让已有记录失效。 */
internal val LastExportAtPreferenceKey = longPreferencesKey("last_export_at")
internal val LastExportHashPreferenceKey = stringPreferencesKey("last_export_hash")

/**
 * 最近导出记录的持久化实现（PRD FR-8.1）。
 *
 * 与 [SettingsDataStore] 共用同一个偏好文件、但职责分开：
 * 这里只记录「最近导出时间 + 内容指纹」，用于数据管理页展示与后续 14 天提醒。
 *
 * ⚠️ 这些值属于 **UI/诊断偏好，不是业务数据，不进备份**（PRD 7.8）：
 * 换机后主题、最近导出记录都会重新开始，业务数据靠备份 ZIP 恢复。
 */
@Singleton
class BackupStateStore @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) : BackupStateRepository {

    override val state: Flow<BackupState> = dataStore.data.map { preferences ->
        BackupState(
            lastExportAt = preferences[LastExportAtPreferenceKey],
            lastExportHash = preferences[LastExportHashPreferenceKey],
        )
    }

    override suspend fun recordExport(exportedAt: Long, logicalHash: String) {
        dataStore.edit { preferences ->
            preferences[LastExportAtPreferenceKey] = exportedAt
            preferences[LastExportHashPreferenceKey] = logicalHash
        }
    }
}

/** Hilt 绑定：ViewModel 只依赖契约，不依赖 DataStore 实现细节。 */
@Module
@InstallIn(SingletonComponent::class)
abstract class BackupStateModule {

    @Binds
    @Singleton
    abstract fun bindBackupStateRepository(implementation: BackupStateStore): BackupStateRepository
}
