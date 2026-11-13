package com.cocwar.next.core.database

import android.content.Context
import android.database.sqlite.SQLiteException
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * 迁移路径必须落地取值域触发器（PRD 4.2.6 / RL-4）。
 *
 * 背景：14 条取值域规则由 SQLite 触发器（INSERT / UPDATE 各一个）实现，原先**只**在
 * [DatabaseConstraints.callback] 的 `onOpen` 里创建，于是任何绕过 callback 的建库路径
 * （迁移、`MigrationTestHelper`、手工建库）都是「无约束的库」——越界值能直接写进去，
 * 统计会带着错但看起来正常。现在 [DatabaseMigrations.MIGRATION_1_2] 也会显式创建，
 * 本测试锁住的就是这条路径：**不注册 callback**，只跑迁移，再查 `sqlite_master`。
 *
 * 为什么不用 Room 的 `MigrationTestHelper`：AGP 给本地单测生成的 `android_merged_assets`
 * 不含 `sourceSets.test.assets` 里的 `app/schemas`，`MigrationTestHelper.createDatabase`
 * 读 `<canonicalName>/1.json` 会抛 FileNotFoundException（不允许改 build 脚本）。
 * 因此与 [DatabaseMigrationTest] 同一降级路径：用 v1 schema JSON 手工建真实 v1 库
 * → 执行 [DatabaseMigrations.MIGRATION_1_2] → 断言真实 `sqlite_master` 与真实拦截行为。
 */
@RunWith(AndroidJUnit4::class)
class DatabaseMigrationTriggerTest {

    @Test
    fun `v1 库本身没有任何取值域触发器`() {
        withV1Database { database ->
            assertTrue(
                "v1 schema 不应自带触发器，实际 ${database.triggerNames()}",
                database.triggerNames().isEmpty(),
            )
        }
    }

    @Test
    fun `迁移后全部触发器按名字逐个存在`() {
        withV1Database { database ->
            DatabaseMigrations.MIGRATION_1_2.migrate(database)

            val actual = database.triggerNames()
            EXPECTED_TRIGGER_NAMES.forEach { name ->
                assertTrue("迁移后缺少触发器 $name（实际 ${actual.sorted()}）", name in actual)
            }
            assertEquals(
                "触发器数量必须与约束注册表一致",
                DatabaseConstraints.ALL_TRIGGER_STATEMENTS.size,
                actual.size,
            )
            assertEquals("迁移建出的触发器集合必须与期望集合完全一致", EXPECTED_TRIGGER_NAMES, actual)
        }
    }

    @Test
    fun `约束语句与期望触发器一一对应且都是幂等形式`() {
        val statements = DatabaseConstraints.ALL_TRIGGER_STATEMENTS
        statements.forEach { statement ->
            assertTrue(
                "触发器语句必须幂等（CREATE TRIGGER IF NOT EXISTS），才能与 onOpen 兜底共存：$statement",
                statement.contains("CREATE TRIGGER IF NOT EXISTS"),
            )
        }
        val namesFromStatements = statements.map { statement ->
            requireNotNull(TRIGGER_NAME_PATTERN.find(statement)) { "无法解析触发器名：$statement" }
                .groupValues[1]
        }.toSet()
        assertEquals("ALL_TRIGGER_STATEMENTS 不能有重名触发器", statements.size, namesFromStatements.size)
        assertEquals("ALL_TRIGGER_STATEMENTS 必须正好覆盖期望触发器", EXPECTED_TRIGGER_NAMES, namesFromStatements)
    }

    @Test
    fun `迁移与 onOpen 兜底重复执行不冲突`() {
        withV1Database { database ->
            DatabaseMigrations.MIGRATION_1_2.migrate(database)
            val afterFirstRun = database.triggerNames()

            // 迁移可重复执行（升级重试）＋ onOpen callback 再次兜底（每次打开库都会跑）。
            DatabaseMigrations.MIGRATION_1_2.migrate(database)
            DatabaseConstraints.ALL_TRIGGER_STATEMENTS.forEach { statement -> database.execSQL(statement) }

            assertEquals("重复创建触发器必须幂等", afterFirstRun, database.triggerNames())
        }
    }

    @Test
    fun `迁移路径建出的触发器真的拦住越界写入`() {
        withV1Database { database ->
            DatabaseMigrations.MIGRATION_1_2.migrate(database)

            insertWarEvent(database, id = "evt-ok", type = "war", round = 0)
            assertEquals("合法行必须能写入", 1, database.warEventCount())

            assertRejected("type 越界必须被触发器 ABORT") {
                insertWarEvent(database, id = "evt-bad-type", type = "bogus", round = 0)
            }
            assertRejected("war 类型轮次必须为 0（PRD 4.2.1）") {
                insertWarEvent(database, id = "evt-bad-round", type = "war", round = 3)
            }
            assertEquals("被拒绝的行不能落库", 1, database.warEventCount())
        }
    }

    private fun assertRejected(message: String, block: () -> Unit) {
        try {
            block()
        } catch (expected: SQLiteException) {
            return
        }
        fail(message)
    }

    private fun insertWarEvent(database: SupportSQLiteDatabase, id: String, type: String, round: Int) {
        database.execSQL(
            "INSERT INTO war_events (id, external_key, name, type, round, clan_total_stars, " +
                "clan_total_destruction, is_sample, created_at, imported_at) VALUES " +
                "('$id', '$id', '0260301', '$type', $round, 5, '75.0%', 0, 1700000000000, 1700000000000)",
        )
    }

    private fun withV1Database(block: (SupportSQLiteDatabase) -> Unit) {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.deleteDatabase(DATABASE_NAME)
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(DATABASE_NAME)
                .callback(
                    object : SupportSQLiteOpenHelper.Callback(1) {
                        override fun onCreate(db: SupportSQLiteDatabase) {
                            v1CreateStatements().forEach(db::execSQL)
                        }

                        override fun onUpgrade(
                            db: SupportSQLiteDatabase,
                            oldVersion: Int,
                            newVersion: Int,
                        ) = Unit
                    },
                )
                .build(),
        )
        try {
            block(helper.writableDatabase)
        } finally {
            helper.close()
            context.deleteDatabase(DATABASE_NAME)
        }
    }

    /** v1 的真实建表 / 建索引语句（直接取导出的 schema JSON，与 [DatabaseMigrationTest] 同源）。 */
    private fun v1CreateStatements(): List<String> =
        readSchema(1)["entities"]!!.jsonArray.flatMap { element ->
            val entity = element.jsonObject
            val tableName = entity["tableName"]!!.jsonPrimitive.content
            buildList {
                add(entity["createSql"]!!.jsonPrimitive.content.replace(TABLE_NAME_PLACEHOLDER, tableName))
                entity["indices"]!!.jsonArray.forEach { index ->
                    add(
                        index.jsonObject["createSql"]!!
                            .jsonPrimitive.content
                            .replace(TABLE_NAME_PLACEHOLDER, tableName),
                    )
                }
            }
        }

    private fun SupportSQLiteDatabase.triggerNames(): Set<String> =
        query("SELECT name FROM sqlite_master WHERE type = 'trigger' AND name NOT LIKE 'sqlite_%'")
            .use { cursor ->
                buildSet {
                    while (cursor.moveToNext()) {
                        add(cursor.getString(0))
                    }
                }
            }

    private fun SupportSQLiteDatabase.warEventCount(): Int =
        query("SELECT COUNT(*) FROM war_events").use { cursor ->
            assertTrue("count 查询必须有结果", cursor.moveToFirst())
            cursor.getInt(0)
        }

    private fun readSchema(version: Int): JsonObject {
        val schemaFile = resolveSchemaFile(version)
        assertTrue("schema 文件必须入库：${schemaFile.absolutePath}", schemaFile.isFile)
        return Json.parseToJsonElement(schemaFile.readText()).jsonObject["database"]!!.jsonObject
    }

    private fun resolveSchemaFile(version: Int): File {
        // Gradle 单测工作目录是 app/；IDE 里可能从仓库根启动，两种都接受。
        val relative = "schemas/${WarToolDatabase::class.java.canonicalName}/$version.json"
        val fromModuleDir = File(relative)
        if (fromModuleDir.isFile) return fromModuleDir
        return File("app/$relative")
    }

    private companion object {
        const val DATABASE_NAME: String = "migration-trigger-1-2-test.db"

        /** Room 导出 schema 里的表名占位符，形如 "`${TABLE_NAME}`"（含反引号）。 */
        const val TABLE_NAME_PLACEHOLDER: String = "`\${TABLE_NAME}`"

        val TRIGGER_NAME_PATTERN: Regex =
            Regex("""CREATE\s+TRIGGER\s+IF\s+NOT\s+EXISTS\s+(\w+)""")

        /**
         * PRD 4.2 的取值域规则 × 「INSERT / UPDATE 各一个触发器」。
         *
         * 这里按名字手写（而不是从 [DatabaseConstraints] 推导），是为了让测试独立于实现：
         * 删掉某条规则时测试必须红，而不是跟着实现一起漂移。
         */
        val EXPECTED_TRIGGER_NAMES: Set<String> = buildSet {
            val rulesByTable = linkedMapOf(
                "war_events" to listOf("type", "round", "clan_total_stars"),
                "war_members" to listOf(
                    "rank",
                    "total_stars",
                    "raw_name",
                    "player_name",
                    "role_snapshot",
                    "link_status",
                ),
                "attacks" to listOf("attack_order", "destruction", "opponent_rank", "raw_stars"),
                "roster_entries" to listOf("role", "sort_order"),
            )
            rulesByTable.forEach { (table, rules) ->
                rules.forEach { rule ->
                    add("trg_${table}_${rule}_insert")
                    add("trg_${table}_${rule}_update")
                }
            }
        }
    }
}
