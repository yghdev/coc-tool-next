package com.cocwar.next.core.database

import android.content.Context
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.cocwar.next.data.TestDatabase
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * 迁移与 schema 入库测试（PRD 8.2 可靠性 / 8.4 可维护性：每次改 schema 必须带迁移测试）。
 *
 * **本环境为什么不用 `MigrationTestHelper`**：AGP 给本地单测生成的
 * `android_merged_assets` 只包含主 source set 的 assets
 * （`build/intermediates/assets/debug/mergeDebugAssets`），
 * `sourceSets.test.assets` 里的 `app/schemas` 不会进入 Robolectric 的资源管理器，
 * 因此 `MigrationTestHelper.createDatabase` 读 `<canonicalName>/1.json` 时会
 * 抛 FileNotFoundException（阶段一不允许改 build 脚本，写集也不含它）。
 *
 * 替代方案是三条**等价且可复跑**的断言（任务书允许的降级路径）：
 * 1. `app/schemas` 里的 schema JSON 必须入库，且其 `identityHash` 必须与真实建库后
 *    `room_master_table.identity_hash` 完全一致；
 * 2. 用 v1 schema JSON 手工建一个真实 v1 库 → 执行 [DatabaseMigrations.MIGRATION_1_2]
 *    → 断言既有数据未丢、新表存在且可写、迁移可重复执行；
 * 3. [DatabaseMigrations] 必须能从基线走到当前版本，找不到路径时返回 null，
 *    绝不允许退化成语义上的「清库重建」。
 *
 * 后续接入 androidTest / 模拟器后，可把 `MigrationTestHelper` 版本原样加回本文件。
 */
@RunWith(AndroidJUnit4::class)
class DatabaseMigrationTest {

    @Test
    fun `schema 文件已导出并包含八张业务表`() {
        val database = readSchema(WarToolDatabase.VERSION)
        assertEquals(
            "schema 文件版本必须与数据库版本一致",
            WarToolDatabase.VERSION,
            database["version"]!!.jsonPrimitive.int,
        )
        val tableNames = database["entities"]!!.jsonArray
            .map { element -> element.jsonObject["tableName"]!!.jsonPrimitive.content }
            .toSet()
        assertEquals(
            setOf(
                "war_events",
                "members",
                "war_members",
                "attacks",
                "roster_entries",
                "member_operations",
                "screenshot_batches",
                // v3.8 上传行溯源图（PRD FR-7.7）。
                "recognition_traces",
            ),
            tableNames,
        )
    }

    @Test
    fun `导出的 schema 与编译期 schema 完全一致`() {
        val exportedHash = readSchema(WarToolDatabase.VERSION)["identityHash"]!!.jsonPrimitive.content
        val database = TestDatabase.create()
        try {
            val liveHash = database
                .query("SELECT identity_hash FROM room_master_table WHERE id = 42", null)
                .use { cursor ->
                    assertTrue("room_master_table 必须存在", cursor.moveToFirst())
                    cursor.getString(0)
                }
            assertEquals(
                "导出 schema 与编译期 schema 不一致：改了 Entity/索引却没重新导出 app/schemas",
                exportedHash,
                liveHash,
            )
        } finally {
            database.close()
        }
    }

    @Test
    fun `迁移注册表可覆盖基线到当前版本`() {
        val expectedSteps = WarToolDatabase.VERSION - DatabaseMigrations.BASELINE_VERSION
        assertEquals(
            "基线到当前版本必须存在完整迁移链（v1→v2 一步）",
            expectedSteps,
            DatabaseMigrations.findPath(
                DatabaseMigrations.BASELINE_VERSION,
                WarToolDatabase.VERSION,
            )?.size ?: -1,
        )
        assertEquals(
            "同版本不需要迁移",
            emptyList<Any>(),
            DatabaseMigrations.findPath(WarToolDatabase.VERSION, WarToolDatabase.VERSION),
        )
        assertNull(
            "降级没有迁移路径，必须明确失败而不是清库",
            DatabaseMigrations.findPath(WarToolDatabase.VERSION, DatabaseMigrations.BASELINE_VERSION),
        )
        DatabaseMigrations.ALL.forEach { migration ->
            assertEquals(
                "迁移必须是相邻版本（${migration.startVersion} → ${migration.endVersion}）",
                migration.startVersion + 1,
                migration.endVersion,
            )
            assertNotNull(
                "迁移 ${migration.startVersion} → ${migration.endVersion} 未登记到 ALL",
                DatabaseMigrations.findPath(migration.startVersion, migration.endVersion),
            )
        }
    }

    @Test
    fun `v1 到 v2 迁移保留数据并新增操作记录表`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val databaseName = "migration-1-2-test.db"
        context.deleteDatabase(databaseName)
        val createStatements = readSchema(1)["entities"]!!.jsonArray.flatMap { element ->
            val entity = element.jsonObject
            val tableName = entity["tableName"]!!.jsonPrimitive.content
            val statements = mutableListOf(
                entity["createSql"]!!.jsonPrimitive.content.replace("\${TABLE_NAME}", tableName),
            )
            entity["indices"]!!.jsonArray.forEach { index ->
                statements += index.jsonObject["createSql"]!!
                    .jsonPrimitive.content
                    .replace("\${TABLE_NAME}", tableName)
            }
            statements
        }
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(databaseName)
                .callback(
                    object : SupportSQLiteOpenHelper.Callback(1) {
                        override fun onCreate(db: SupportSQLiteDatabase) {
                            createStatements.forEach(db::execSQL)
                            db.execSQL(
                                "INSERT INTO war_events (id, external_key, name, type, round, " +
                                    "clan_total_stars, clan_total_destruction, is_sample, " +
                                    "created_at, imported_at) VALUES " +
                                    "('evt-1', 'evt-1', '0260301', 'war', 0, 5, '75.0%', 0, " +
                                    "1700000000000, 1700000000000)",
                            )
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
            val database = helper.writableDatabase

            DatabaseMigrations.MIGRATION_1_2.migrate(database)

            // 既有 v1 数据必须原样保留。
            database.query("SELECT name, clan_total_stars FROM war_events WHERE id = 'evt-1'")
                .use { cursor ->
                    assertTrue("v1 战报在迁移后必须仍存在", cursor.moveToFirst())
                    assertEquals("0260301", cursor.getString(0))
                    assertEquals(5, cursor.getInt(1))
                }

            // 新表存在且可写（M3 3B 操作记录）。
            database.execSQL(
                "INSERT INTO member_operations (type, source_member_id, source_name, " +
                    "target_member_id, target_name, affected_war_records, created_at) VALUES " +
                    "('merge', 1, 'A', 2, 'B', 3, 1700000001000)",
            )
            database.query("SELECT COUNT(*) FROM member_operations").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(1, cursor.getInt(0))
            }

            // 迁移必须可重复执行（CREATE ... IF NOT EXISTS），不会因重跑而失败/丢数据。
            DatabaseMigrations.MIGRATION_1_2.migrate(database)
            database.query("SELECT COUNT(*) FROM member_operations").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(1, cursor.getInt(0))
            }
        } finally {
            helper.close()
            context.deleteDatabase(databaseName)
        }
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
}