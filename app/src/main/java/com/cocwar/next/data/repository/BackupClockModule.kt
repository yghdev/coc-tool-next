package com.cocwar.next.data.repository

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * 备份仓储的可注入时钟（PRD 7.3：`exportedAt` / 自动备份文件名需要可测试地取「现在」）。
 *
 * 生产绑定 `System.currentTimeMillis`；测试直接构造 [BackupRepositoryImpl] 并传入固定时钟，
 * 从而让导出的 `exportedAt`、`importedAt` 与 `pre_import_<ts>.zip` 文件名可断言。
 */
@Module
@InstallIn(SingletonComponent::class)
object BackupClockModule {

    @Provides
    @Singleton
    fun provideBackupClock(): () -> Long = { System.currentTimeMillis() }
}
