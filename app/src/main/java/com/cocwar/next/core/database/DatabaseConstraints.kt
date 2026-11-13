package com.cocwar.next.core.database

import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * 数据库取值域兜底（PRD 4.2.6 / 6.8 / RL-4）。
 *
 * **为什么不用 CHECK**：Room 的注解体系只能表达主键、唯一索引与外键，
 * 无法在 Entity 上声明 SQLite 的 `CHECK` 约束；而 PRD 4.2.6 明确要求
 * `type/round` 联动、`destruction`、`rawStars`、`opponentRank`、职位、关联状态、
 * 进攻序号、`sortOrder` 等取值域由数据库兜底（RL-4：任何路径都不能把越界值写进库，
 * 否则统计会带着错但「看起来正常」）。因此这里用 SQLite 的
 * `BEFORE INSERT` / `BEFORE UPDATE` 触发器 + `RAISE(ABORT)` 等价实现表级 CHECK。
 *
 * 触发器有**两个**创建入口，共用同一份 SQL（[ALL_TRIGGER_STATEMENTS]）：
 * 1. [DatabaseMigrations.MIGRATION_1_2]：迁移结束时显式 `execSQL`，保证迁移出来的库同样带约束；
 * 2. [callback] 的 `onOpen`：每次打开幂等补齐，兜住新装库（v2 fresh create）与其它路径。
 *
 * 语句全部是 `CREATE TRIGGER IF NOT EXISTS`，两个入口重复执行不会冲突。
 * 它们不进入 Room 导出的 schema JSON，也不参与 schema 版本比对。
 */
object DatabaseConstraints {

    /** 注册给 Room `databaseBuilder().addCallback(...)`；每次打开都确保触发器齐全。 */
    fun callback(): RoomDatabase.Callback = TriggerCallback

    /** 全部触发生成语句；测试据此核对库内触发器是否齐全。 */
    val ALL_TRIGGER_STATEMENTS: List<String> = buildList {
        // ---- war_events（PRD 4.2.1）----
        addAll(checkTriggers("war_events", "type", "NEW.type IN ('war', 'league')"))
        addAll(
            checkTriggers(
                "war_events",
                "round",
                "(NEW.type = 'war' AND NEW.round = 0) OR " +
                    "(NEW.type = 'league' AND NEW.round BETWEEN 1 AND 7)",
            ),
        )
        addAll(checkTriggers("war_events", "clan_total_stars", "NEW.clan_total_stars >= 0"))

        // ---- war_members（PRD 4.2.3）----
        addAll(checkTriggers("war_members", "rank", "NEW.rank >= 1"))
        addAll(checkTriggers("war_members", "total_stars", "NEW.total_stars >= 0"))
        addAll(checkTriggers("war_members", "raw_name", "NEW.raw_name <> ''"))
        addAll(checkTriggers("war_members", "player_name", "NEW.player_name <> ''"))
        addAll(
            checkTriggers(
                "war_members",
                "role_snapshot",
                "NEW.role_snapshot IN ('leader', 'coLeader', 'elder', 'member')",
            ),
        )
        addAll(
            checkTriggers(
                "war_members",
                "link_status",
                "NEW.link_status IN ('confirmed', 'pending')",
            ),
        )

        // ---- attacks（PRD 4.2.4 / 6.8）----
        addAll(checkTriggers("attacks", "attack_order", "NEW.attack_order IN (1, 2)"))
        addAll(checkTriggers("attacks", "destruction", "NEW.destruction BETWEEN 0 AND 100"))
        addAll(
            checkTriggers(
                "attacks",
                "opponent_rank",
                "NEW.opponent_rank IS NULL OR NEW.opponent_rank BETWEEN 1 AND 50",
            ),
        )
        addAll(
            checkTriggers(
                "attacks",
                "raw_stars",
                "NEW.raw_stars IS NULL OR NEW.raw_stars BETWEEN 0 AND 3",
            ),
        )

        // ---- roster_entries（PRD 4.2.5）----
        addAll(
            checkTriggers(
                "roster_entries",
                "role",
                "NEW.role IN ('leader', 'coLeader', 'elder', 'member')",
            ),
        )
        addAll(checkTriggers("roster_entries", "sort_order", "NEW.sort_order >= 0"))
    }

    private object TriggerCallback : RoomDatabase.Callback() {
        override fun onOpen(db: SupportSQLiteDatabase) {
            super.onOpen(db)
            // PRD 4.2.6：删除仍有历史的 Member 必须被外键 RESTRICT 拒绝。
            // `PRAGMA foreign_keys` 只能在事务外修改；onOpen 正是事务外。
            db.execSQL("PRAGMA foreign_keys = ON")
            ALL_TRIGGER_STATEMENTS.forEach { statement -> db.execSQL(statement) }
        }
    }

    /**
     * 为一条取值域规则生成 INSERT / UPDATE 两个触发器。
     *
     * [predicate] 使用 `NEW.` 限定列，确保同一条 SQL 在 INSERT 与 UPDATE 触发器里都成立；
     * 谓词必须对 NULL 有明确语义（例如 `IS NULL OR ...`），否则 `NOT (NULL)` 不会触发 ABORT。
     */
    private fun checkTriggers(table: String, rule: String, predicate: String): List<String> {
        val name = "trg_${table}_${rule}"
        val message = "$table.$rule violates PRD 4.2 frozen constraint"
        return listOf(
            """
            CREATE TRIGGER IF NOT EXISTS ${name}_insert
            BEFORE INSERT ON $table
            WHEN NOT ($predicate)
            BEGIN
                SELECT RAISE(ABORT, '$message');
            END
            """.trimIndent(),
            """
            CREATE TRIGGER IF NOT EXISTS ${name}_update
            BEFORE UPDATE ON $table
            WHEN NOT ($predicate)
            BEGIN
                SELECT RAISE(ABORT, '$message');
            END
            """.trimIndent(),
        )
    }
}
