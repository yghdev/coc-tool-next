package com.cocwar.next.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.cocwar.next.data.local.dao.AttackDao
import com.cocwar.next.data.local.dao.MemberDao
import com.cocwar.next.data.local.dao.MemberOperationDao
import com.cocwar.next.data.local.dao.RecognitionTraceDao
import com.cocwar.next.data.local.dao.RosterDao
import com.cocwar.next.data.local.dao.ScreenshotBatchDao
import com.cocwar.next.data.local.dao.WarEventDao
import com.cocwar.next.data.local.dao.WarMemberDao
import com.cocwar.next.data.local.entity.AttackEntity
import com.cocwar.next.data.local.entity.MemberEntity
import com.cocwar.next.data.local.entity.MemberOperationEntity
import com.cocwar.next.data.local.entity.RosterEntryEntity
import com.cocwar.next.data.local.entity.RecognitionTraceEntity
import com.cocwar.next.data.local.entity.ScreenshotBatchEntity
import com.cocwar.next.data.local.entity.WarEventEntity
import com.cocwar.next.data.local.entity.WarMemberEntity

/**
 * 应用唯一数据权威（PRD 1.1 D3 / 9.1：Room 是唯一权威）。
 *
 * 六张表对应 PRD 4.1 的实体关系：
 * `Member 1—n WarMember n—1 WarEvent`，`WarMember 1—n Attack`，`RosterEntry 1—1 Member`；
 * 另有本地操作历史 `member_operations`（FR-6.6 / 6.7 / 6.10，不建外键、不进备份）。
 *
 * 迁移红线（PRD 8.2 / 8.4）：
 * - schema 变更必须提升 [VERSION]、在 [DatabaseMigrations.ALL] 注册 Migration、
 *   提交新的 schema JSON 并补迁移测试；
 * - **禁止 `fallbackToDestructiveMigration`**：那会在升级时静默清空用户战报。
 *
 * 取值域兜底见 [DatabaseConstraints]：Room 注解无法声明 CHECK，改用 SQLite 触发器。
 */
@Database(
    entities = [
        WarEventEntity::class,
        MemberEntity::class,
        WarMemberEntity::class,
        AttackEntity::class,
        RosterEntryEntity::class,
        MemberOperationEntity::class,
        ScreenshotBatchEntity::class,
        RecognitionTraceEntity::class,
    ],
    version = WarToolDatabase.VERSION,
    exportSchema = true,
)
abstract class WarToolDatabase : RoomDatabase() {

    abstract fun warEventDao(): WarEventDao

    abstract fun memberDao(): MemberDao

    abstract fun warMemberDao(): WarMemberDao

    abstract fun attackDao(): AttackDao

    abstract fun rosterDao(): RosterDao

    abstract fun memberOperationDao(): MemberOperationDao

    abstract fun screenshotBatchDao(): ScreenshotBatchDao

    abstract fun recognitionTraceDao(): RecognitionTraceDao

    companion object {
        const val DB_NAME: String = "coc_war_tool.db"

        /**
         * 当前 schema 版本；必须与 [Database] 注解中的 version 保持一致。
         *
         * v2（M3 3B）：新增本地操作历史表 `member_operations`（PRD FR-6.6 / 6.7 / 6.10），
         * 迁移见 [DatabaseMigrations.MIGRATION_1_2]；备份四文件格式不变。
         *
         * v3（阶段3A）：`war_events` 新增可空列 `source_batch_id` + UNIQUE 索引
         * （截图批次与战报 1:1），迁移见 [DatabaseMigrations.MIGRATION_2_3]；
         * 升级后既有场次该列为 NULL，备份四文件格式不变。
         *
         * v4（花名册截图分类）：新增截图批次索引 `screenshot_batches`，迁移见
         * [DatabaseMigrations.MIGRATION_3_4]；该表只是截图元数据，不进备份。
         *
         * v5（同名成员）：`members.canonical_name` 去掉 UNIQUE（允许同名），
         * `war_members(event_id, player_name)` 去掉 UNIQUE（不再自动编号）；
         * 迁移见 [DatabaseMigrations.MIGRATION_4_5]。
         */
        const val VERSION: Int = 6

        /**
         * 生产库装配（Hilt 通过 `DatabaseModule` 调用本函数）。
         *
         * 注册约束触发器与迁移列表；没有破坏性回退，找不到迁移路径时 Room 会直接抛错，
         * 即「升级失败也不丢数据」（PRD 8.2）。
         */
        fun create(context: Context): WarToolDatabase =
            Room.databaseBuilder(context, WarToolDatabase::class.java, DB_NAME)
                .addCallback(DatabaseConstraints.callback())
                .addMigrations(*DatabaseMigrations.ALL)
                .build()
    }
}
