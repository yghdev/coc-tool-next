package com.cocwar.next.core.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * schema 迁移注册表（PRD 8.2 可靠性 / 8.4 可维护性）。
 *
 * 当前 schema 版本为 v3：v1（阶段一基线）→ v2（M3 3B 新增本地操作历史表 `member_operations`）
 * → v3（阶段3A：`war_events` 新增可空列 `source_batch_id` + UNIQUE 索引）。
 *
 * **今后每次修改 Entity / 索引 / 表结构必须同批完成**：
 * 1. 提升 `WarToolDatabase` 的 version；
 * 2. 在本文件新增 `Migration(n, n + 1)` 并加入 [ALL]；
 * 3. 运行构建导出新的 `app/schemas/…/n+1.json` 并入库（schema 是迁移测试的输入）；
 * 4. 在迁移测试里用 `MigrationTestHelper` 从旧版本建库 → `runMigrationsAndValidate`
 *    验证表结构与数据迁移。
 *
 * **禁止 `fallbackToDestructiveMigration`**：破坏性回退会在版本升级时静默清空用户战报，
 * 这是本产品「Room 是唯一权威、备份是唯一后路」定位下不可接受的失败模式。
 */
object DatabaseMigrations {

    /** 首次发布（阶段一）的 schema 基线。 */
    const val BASELINE_VERSION: Int = 1

    /**
     * v1 → v2（M3 3B）：新增 `member_operations` 本地操作历史表（PRD FR-6.6 / 6.7 / 6.10）。
     *
     * 只做 `CREATE TABLE` + `CREATE INDEX`，**不触碰任何既有表**，所以 v1 的战报/成员/在册数据
     * 原样保留；该表不进入备份 ZIP（PRD 7.8），因此备份四文件格式不变。
     * 不建外键：合并会删除 source `Member`，历史记录必须保留当时名字快照。
     */
    val MIGRATION_1_2: Migration = object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `member_operations` (" +
                    "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`type` TEXT NOT NULL, " +
                    "`source_member_id` INTEGER, " +
                    "`source_name` TEXT NOT NULL, " +
                    "`target_member_id` INTEGER, " +
                    "`target_name` TEXT NOT NULL, " +
                    "`affected_war_records` INTEGER NOT NULL, " +
                    "`created_at` INTEGER NOT NULL)",
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_member_operations_created_at` " +
                    "ON `member_operations` (`created_at`)",
            )
            // PRD 4.2.6 / RL-4：取值域兜底触发器同样是 schema 的一部分，必须随迁移落地。
            // 否则迁移出来的库（以及 MigrationTestHelper / 手工建库等绕过 onOpen callback 的路径）
            // 没有取值域兜底，越界值能直接写进库、把统计带错却「看起来正常」。
            // SQL 只从 [DatabaseConstraints.ALL_TRIGGER_STATEMENTS] 取（单一事实来源，禁止复制副本）；
            // 全部是 `CREATE TRIGGER IF NOT EXISTS`，因此与 onOpen callback 的兜底重复执行不冲突。
            DatabaseConstraints.ALL_TRIGGER_STATEMENTS.forEach { statement -> db.execSQL(statement) }
        }
    }

    /**
     * v2 → v3（阶段3A）：`war_events` 新增可空列 `source_batch_id` + UNIQUE 索引。
     *
     * 「这批截图已经导入过」完全依赖这一列判断，所以索引必须是 UNIQUE：
     * 一个截图批次最多落一场战报。列可空是因为 CSV 导入 / 本机新建 / 备份恢复的场次没有批次来源；
     * SQLite 的唯一索引允许多行 `NULL`，因此升级后既有场次全部为 NULL 且互不冲突。
     *
     * 只做 `ALTER TABLE ADD COLUMN` + `CREATE UNIQUE INDEX`，**不重建表、不触碰既有数据**，
     * 升级后旧战报原样保留。注意 `ALTER TABLE ADD COLUMN` 不支持 `IF NOT EXISTS`，
     * 所以本迁移与 1→2 不同，**不承诺可重复执行**（Room 对同一条迁移只执行一次）。
     */
    val MIGRATION_2_3: Migration = object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE `war_events` ADD COLUMN `source_batch_id` TEXT")
            db.execSQL(
                "CREATE UNIQUE INDEX IF NOT EXISTS `index_war_events_source_batch_id` " +
                    "ON `war_events` (`source_batch_id`)",
            )
        }
    }

    /** 按 `startVersion` 升序登记的全部迁移。 */
    /**
     * v3 → v4（花名册截图分类）：新增截图批次索引表。
     *
     * 只做 CREATE TABLE，不触碰既有五张业务表与 member_operations；
     * 旧截图没有索引行，读取时按「未分类」处理。
     */
    val MIGRATION_3_4: Migration = object : Migration(3, 4) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `screenshot_batches` (" +
                    "`batch_id` TEXT NOT NULL, " +
                    "`kind` TEXT NOT NULL, " +
                    "`source` TEXT NOT NULL, " +
                    "`confidence` REAL, " +
                    "`captured_at` INTEGER NOT NULL, " +
                    "`roster_updated_at` INTEGER, " +
                    "PRIMARY KEY(`batch_id`))",
            )
        }
    }

    /**
     * v4 → v5（同名成员）：
     * - 删除 `members.canonical_name` 的 UNIQUE 索引，改为普通索引；
     * - 删除 `war_members(event_id, player_name)` 的 UNIQUE 索引，展示名允许同名。
     *
     * 不重建表、不改写任何历史名字；旧数据中的「余味1」原样保留。
     */
    val MIGRATION_4_5: Migration = object : Migration(4, 5) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("DROP INDEX IF EXISTS `index_members_canonical_name`")
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_members_canonical_name` " +
                    "ON `members` (`canonical_name`)",
            )
            db.execSQL("DROP INDEX IF EXISTS `index_war_members_event_id_player_name`")
        }
    }

    /**
     * v5 → v6（上传行溯源图，PRD FR-7.7）：
     * - 新增 `recognition_traces` 表 + 两个索引（batch_id 唯一、event_id 普通）。
     *
     * 只做 CREATE TABLE / CREATE INDEX，不触碰既有七张表与任何历史数据；
     * 升级后旧的识别批次没有溯源图，查看入口按「无溯源图」处理，不报错。
     */
    val MIGRATION_5_6: Migration = object : Migration(5, 6) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `recognition_traces` (" +
                    "`trace_id` TEXT NOT NULL, " +
                    "`batch_id` TEXT, " +
                    "`kind` TEXT NOT NULL, " +
                    "`file_name` TEXT NOT NULL, " +
                    "`row_count` INTEGER NOT NULL, " +
                    "`width` INTEGER NOT NULL, " +
                    "`height` INTEGER NOT NULL, " +
                    "`bytes` INTEGER NOT NULL, " +
                    "`created_at` INTEGER NOT NULL, " +
                    "`event_id` TEXT, " +
                    "PRIMARY KEY(`trace_id`))",
            )
            db.execSQL(
                "CREATE UNIQUE INDEX IF NOT EXISTS `index_recognition_traces_batch_id` " +
                    "ON `recognition_traces` (`batch_id`)",
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_recognition_traces_event_id` " +
                    "ON `recognition_traces` (`event_id`)",
            )
        }
    }

    /** 按 `startVersion` 升序登记的全部迁移。 */
    val ALL: Array<Migration> = arrayOf(
        MIGRATION_1_2,
        MIGRATION_2_3,
        MIGRATION_3_4,
        MIGRATION_4_5,
        MIGRATION_5_6,
    )

    /**
     * 计算 [fromVersion] → [toVersion] 需要的迁移链。
     *
     * - 版本相同返回空链（无需迁移）；
     * - 找不到某一步时返回 null，由装配方明确失败，**绝不**退化成清库重建。
     */
    fun findPath(fromVersion: Int, toVersion: Int): List<Migration>? {
        if (fromVersion == toVersion) return emptyList()
        if (fromVersion > toVersion) return null
        val path = mutableListOf<Migration>()
        var current = fromVersion
        while (current < toVersion) {
            val next = ALL.firstOrNull { it.startVersion == current } ?: return null
            path += next
            current = next.endVersion
        }
        return path
    }
}
