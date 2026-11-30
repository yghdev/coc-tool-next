package com.cocwar.next.core.database

import android.content.Context
import com.cocwar.next.data.local.dao.AttackDao
import com.cocwar.next.data.local.dao.MemberDao
import com.cocwar.next.data.local.dao.MemberOperationDao
import com.cocwar.next.data.local.dao.RecognitionTraceDao
import com.cocwar.next.data.local.dao.RosterDao
import com.cocwar.next.data.local.dao.ScreenshotBatchDao
import com.cocwar.next.data.local.dao.WarEventDao
import com.cocwar.next.data.local.dao.WarMemberDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * Room 数据库与 DAO 的 Hilt 装配（PRD 9.1：DI 用 Hilt，编译期校验依赖）。
 *
 * - 数据库单例：进程内只有一个 Room 实例，保证 invalidation tracker 一致；
 * - 迁移通过 [WarToolDatabase.create]（内部注册 [DatabaseMigrations.ALL]）完成；
 * - 不使用任何破坏性回退（PRD 8.2）。
 *
 * DAO 不设 scope：Room 的 DAO 实现本身无状态，按需注入即可。
 */
@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideWarToolDatabase(@ApplicationContext context: Context): WarToolDatabase =
        WarToolDatabase.create(context)

    @Provides
    fun provideWarEventDao(database: WarToolDatabase): WarEventDao = database.warEventDao()

    @Provides
    fun provideMemberDao(database: WarToolDatabase): MemberDao = database.memberDao()

    @Provides
    fun provideWarMemberDao(database: WarToolDatabase): WarMemberDao = database.warMemberDao()

    @Provides
    fun provideAttackDao(database: WarToolDatabase): AttackDao = database.attackDao()

    @Provides
    fun provideRosterDao(database: WarToolDatabase): RosterDao = database.rosterDao()

    @Provides
    fun provideMemberOperationDao(database: WarToolDatabase): MemberOperationDao =
        database.memberOperationDao()

    @Provides
    fun provideScreenshotBatchDao(database: WarToolDatabase): ScreenshotBatchDao =
        database.screenshotBatchDao()

    @Provides
    fun provideRecognitionTraceDao(database: WarToolDatabase): RecognitionTraceDao =
        database.recognitionTraceDao()
}
