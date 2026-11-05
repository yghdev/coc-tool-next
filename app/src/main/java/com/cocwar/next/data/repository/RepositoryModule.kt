package com.cocwar.next.data.repository

import com.cocwar.next.data.cloud.CloudConfigRepositoryImpl
import com.cocwar.next.data.cloud.CloudOcrClientImpl
import com.cocwar.next.data.cloud.CloudOcrServiceImpl
import com.cocwar.next.data.storage.StorageInfoRepositoryImpl
import com.cocwar.next.domain.backup.BackupRepository
import com.cocwar.next.domain.cloud.CloudConfigRepository
import com.cocwar.next.domain.cloud.CloudOcrClient
import com.cocwar.next.domain.cloud.CloudOcrService
import com.cocwar.next.domain.export.CsvExportRepository
import com.cocwar.next.domain.repository.IdentityCommandRepository
import com.cocwar.next.domain.repository.IdentityRepository
import com.cocwar.next.domain.repository.MemberDetailRepository
import com.cocwar.next.domain.repository.MemberRepository
import com.cocwar.next.domain.repository.RosterCommandRepository
import com.cocwar.next.domain.repository.RosterRepository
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
    // M4 云端 OCR（可选云通道）：UI 只依赖 CloudOcrService / CloudConfigRepository
    // ---------------------------------------------------------------------

    /** 低层协议客户端（data 层内部/测试用）：按 protocol 分派三种协议。 */
    @Binds
    @Singleton
    abstract fun bindCloudOcrClient(implementation: CloudOcrClientImpl): CloudOcrClient

    /** 面向 UI 的云 OCR 服务：内部解析加密 Key，Key 不暴露给 UI/日志。 */
    @Binds
    @Singleton
    abstract fun bindCloudOcrService(implementation: CloudOcrServiceImpl): CloudOcrService

    /** 云配置 / Key 存在性 / 提示词设置的读写入口（DataStore + Keystore）。 */
    @Binds
    @Singleton
    abstract fun bindCloudConfigRepository(
        implementation: CloudConfigRepositoryImpl,
    ): CloudConfigRepository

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
}
