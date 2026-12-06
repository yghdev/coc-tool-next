package com.cocwar.next.data.repository

import com.cocwar.next.data.storage.StorageInfoRepositoryImpl
import com.cocwar.next.domain.backup.BackupRepository
import com.cocwar.next.domain.export.CsvExportRepository
import com.cocwar.next.domain.repository.IdentityCommandRepository
import com.cocwar.next.domain.repository.IdentityRepository
import com.cocwar.next.domain.repository.MemberDetailRepository
import com.cocwar.next.domain.repository.MemberRepository
import com.cocwar.next.core.datastore.SettingsDataStore
import com.cocwar.next.core.platform.capture.AndroidTraceStore
import com.cocwar.next.core.platform.capture.TraceStore
import com.cocwar.next.domain.repository.RecognitionTraceRepository
import com.cocwar.next.domain.repository.RosterCommandRepository
import com.cocwar.next.domain.repository.RosterRepository
import com.cocwar.next.domain.repository.ScreenshotIndexRepository
import com.cocwar.next.domain.repository.ScreenshotRetentionSettings
import com.cocwar.next.domain.repository.UpdateRepository
import com.cocwar.next.domain.repository.WarEventRepository
import com.cocwar.next.domain.repository.WarImportRepository
import com.cocwar.next.domain.storage.StorageInfoRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * Repository 接口 → 实现的 Hilt 绑定（PRD 9.1 / 9.2 依赖方向）。
 *
 * `domain` 只暴露接口，`data` 提供实现并在编译期完成绑定；
 * UI / ViewModel 只依赖 domain 接口，不接触 DAO。
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {

    @Binds
    @Singleton
    abstract fun bindWarEventRepository(implementation: WarEventRepositoryImpl): WarEventRepository

    /** 截图保留期偏好由 DataStore 承载（PRD FR-11.8）；窄接口让测试只替身这两个成员。 */
    @Binds
    @Singleton
    abstract fun bindScreenshotRetentionSettings(
        implementation: SettingsDataStore,
    ): ScreenshotRetentionSettings

    @Binds
    @Singleton
    abstract fun bindMemberRepository(implementation: MemberRepositoryImpl): MemberRepository

    @Binds
    @Singleton
    abstract fun bindRosterRepository(implementation: RosterRepositoryImpl): RosterRepository

    /** PRD FR-1.6：导入保存需要「身份 + 在册 + 战报」的同一事务，单独一个领域接口。 */
    @Binds
    @Singleton
    abstract fun bindWarImportRepository(implementation: WarImportRepositoryImpl): WarImportRepository

    /** PRD FR-8.1 / 8.2 / 8.3 / 8.8：备份导出、导入事务与危险操作前自动备份。 */
    @Binds
    @Singleton
    abstract fun bindBackupRepository(implementation: BackupRepositoryImpl): BackupRepository

    /** PRD FR-6.2 / 6.3 / 6.4 / 6.8：花名册写路径（Member + RosterEntry 同一事务）。 */
    @Binds
    @Singleton
    abstract fun bindRosterCommandRepository(
        implementation: RosterCommandRepositoryImpl,
    ): RosterCommandRepository

    /** PRD FR-6.5：成员详情只读查询（入册时间兜底 / 参战记录数 / 待确认条数）。 */
    @Binds
    @Singleton
    abstract fun bindMemberDetailRepository(
        implementation: MemberDetailRepositoryImpl,
    ): MemberDetailRepository

    /** PRD FR-6.6 / 6.7 / 6.10：身份管理只读查询（待确认 / 影响面 / 操作历史 / 合并建议输入）。 */
    @Binds
    @Singleton
    abstract fun bindIdentityRepository(implementation: IdentityRepositoryImpl): IdentityRepository

    /** PRD FR-6.6 / 6.7 / 6.10：身份写路径（改名 / 合并 / 批量纠正，单事务 + 操作记录）。 */
    @Binds
    @Singleton
    abstract fun bindIdentityCommandRepository(
        implementation: IdentityCommandRepositoryImpl,
    ): IdentityCommandRepository

    // ---------------------------------------------------------------------
    // M5 导出（PRD FR-3.6 / FR-8.4）：CSV 宽表数据源，只读
    // ---------------------------------------------------------------------

    /** 全量 / 单场 CSV 导出的数据读取实现（UI 只依赖 domain 接口）。 */
    @Binds
    @Singleton
    abstract fun bindCsvExportRepository(implementation: CsvExportRepositoryImpl): CsvExportRepository

    // ---------------------------------------------------------------------
    // M6 存储信息（PRD FR-8.7）：本地数据库 / 备份目录 / 截图图库占用，只读
    // ---------------------------------------------------------------------

    /** 存储信息只读实现（UI 只显示数字，不接触 File/数据库路径）。 */
    @Binds
    @Singleton
    abstract fun bindStorageInfoRepository(
        implementation: StorageInfoRepositoryImpl,
    ): StorageInfoRepository

    /** 花名册截图分类索引（PRD FR-11.5 扩展）。 */
    @Binds
    @Singleton
    abstract fun bindScreenshotIndexRepository(
        implementation: ScreenshotIndexRepositoryImpl,
    ): ScreenshotIndexRepository

    // ---------------------------------------------------------------------
    // v3.8 上传行溯源图（PRD FR-7.7）
    // ---------------------------------------------------------------------

    /** 溯源图索引与文件（删行必删文件）。 */
    @Binds
    @Singleton
    abstract fun bindRecognitionTraceRepository(
        implementation: RecognitionTraceRepositoryImpl,
    ): RecognitionTraceRepository

    /** 溯源图文件目录（与截图图库分目录）。 */
    @Binds
    @Singleton
    abstract fun bindTraceStore(implementation: AndroidTraceStore): TraceStore

    // ---------------------------------------------------------------------
    // v3.15 应用内更新（PRD FR-13）
    // ---------------------------------------------------------------------

    /** 检查 / 下载 / 校验 / 交给系统安装器；实现依赖平台安装器，故绑定在本模块。 */
    @Binds
    @Singleton
    abstract fun bindUpdateRepository(implementation: AndroidUpdateRepository): UpdateRepository
}
